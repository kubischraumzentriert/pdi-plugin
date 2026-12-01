from __future__ import annotations

import argparse
import asyncio
import logging
from contextlib import suppress

from .config import AppConfig, load_config
from .model import WiiSample
from .sinks import OpcUaSink, PostgresSink
from .sources import create_source

LOGGER = logging.getLogger(__name__)


async def publish(
    config: AppConfig,
    opcua_queue: asyncio.Queue[WiiSample] | None,
    postgres_queue: asyncio.Queue[WiiSample] | None,
) -> None:
    while True:
        source = create_source(config)
        try:
            async for sample in source.samples():
                if postgres_queue is not None:
                    # Database samples are buffered in order and may apply backpressure.
                    await postgres_queue.put(sample)
                if opcua_queue is not None:
                    # OPC UA represents the live state, so an obsolete queued sample
                    # is replaced instead of delaying the newest controller value.
                    if opcua_queue.full():
                        with suppress(asyncio.QueueEmpty):
                            opcua_queue.get_nowait()
                            opcua_queue.task_done()
                    opcua_queue.put_nowait(sample)
        except asyncio.CancelledError:
            raise
        except Exception:
            LOGGER.exception("Input source failed; retrying in 3 seconds")
        else:
            LOGGER.warning("Input source ended; retrying in 3 seconds")
        await asyncio.sleep(3)


async def run(config: AppConfig) -> None:
    tasks: list[asyncio.Task] = []
    opcua_queue = None
    postgres_queue = None

    if "opcua" in config.outputs:
        # One slot is sufficient because OPC UA clients only need the latest state.
        opcua_queue = asyncio.Queue(maxsize=1)
        tasks.append(
            asyncio.create_task(OpcUaSink(config).run(opcua_queue), name="opcua")
        )
    if "postgres" in config.outputs:
        # The larger queue absorbs short database outages without losing samples.
        postgres_queue = asyncio.Queue(maxsize=20_000)
        tasks.append(
            asyncio.create_task(
                PostgresSink(config).run(postgres_queue), name="postgres"
            )
        )

    tasks.append(
        asyncio.create_task(
            publish(config, opcua_queue, postgres_queue), name="source"
        )
    )
    done, pending = await asyncio.wait(
        tasks, return_when=asyncio.FIRST_EXCEPTION
    )
    # A failed component stops its peers so systemd can restart a consistent process.
    for task in pending:
        task.cancel()
    await asyncio.gather(*pending, return_exceptions=True)
    for task in done:
        task.result()


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Wii Remote data adapter")
    parser.add_argument(
        "--config", default="config.toml", help="Path to the TOML configuration"
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s %(levelname)s %(name)s: %(message)s",
    )
    logging.getLogger("asyncua").setLevel(logging.WARNING)
    try:
        asyncio.run(run(load_config(args.config)))
    except KeyboardInterrupt:
        LOGGER.info("Adapter stopped")
