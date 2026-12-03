from __future__ import annotations

import asyncio
import logging
from collections.abc import Sequence

from .config import AppConfig
from .model import WiiSample, button_pressed
from .opcua_security import configure_opcua_security

LOGGER = logging.getLogger(__name__)


class OpcUaSink:
    def __init__(self, config: AppConfig) -> None:
        self.config = config

    async def run(self, queue: asyncio.Queue[WiiSample]) -> None:
        from asyncua import Server, ua

        server = Server()
        await server.init()
        server.set_endpoint(self.config.opcua_endpoint)
        server.set_server_name("Wii Remote Adapter")
        await configure_opcua_security(server, self.config)
        namespace_index = await server.register_namespace(
            self.config.opcua_namespace
        )
        root = await server.nodes.objects.add_object(
            ua.NodeId("WiiRemote", namespace_index), "WiiRemote"
        )

        async def variable(name: str, initial):
            return await root.add_variable(
                ua.NodeId(name, namespace_index), name, initial
            )

        nodes = {
            "adapter_id": await variable("AdapterId", self.config.adapter_id),
            "session_id": await variable("SessionId", ""),
            "connected": await variable("Connected", False),
            "sequence": await variable("Sequence", ua.Variant(0, ua.VariantType.UInt64)),
            "captured_at": await variable("CapturedAt", ""),
            "raw_x": await variable("RawX", 0),
            "raw_y": await variable("RawY", 0),
            "raw_z": await variable("RawZ", 0),
            "accel_x": await variable("AccelX", 0.0),
            "accel_y": await variable("AccelY", 0.0),
            "accel_z": await variable("AccelZ", 0.0),
            "buttons": await variable("Buttons", ua.Variant(0, ua.VariantType.UInt64)),
            "button_up": await variable("ButtonUp", False),
            "button_down": await variable("ButtonDown", False),
            "button_left": await variable("ButtonLeft", False),
            "button_right": await variable("ButtonRight", False),
            "button_a": await variable("ButtonA", False),
            "button_b": await variable("ButtonB", False),
            "button_one": await variable("Button1", False),
            "button_two": await variable("Button2", False),
            "button_plus": await variable("ButtonPlus", False),
            "button_minus": await variable("ButtonMinus", False),
            "button_home": await variable("ButtonHome", False),
            "battery": await variable("BatteryPercent", -1.0),
            "write_test_int32": await variable(
                "WriteTestInt32", ua.Variant(0, ua.VariantType.Int32)
            ),
            "write_test_boolean": await variable(
                "WriteTestBoolean", ua.Variant(False, ua.VariantType.Boolean)
            ),
            "write_test_string": await variable(
                "WriteTestString", ua.Variant("", ua.VariantType.String)
            ),
        }
        for name in ("write_test_int32", "write_test_boolean", "write_test_string"):
            await nodes[name].set_writable()

        async with server:
            LOGGER.info("OPC UA server listening on %s", self.config.opcua_endpoint)
            while True:
                # All nodes are updated from the same immutable sample object.
                sample = await queue.get()
                await nodes["session_id"].write_value(sample.session_id)
                await nodes["connected"].write_value(True)
                await nodes["sequence"].write_value(
                    ua.Variant(sample.sequence, ua.VariantType.UInt64)
                )
                await nodes["captured_at"].write_value(
                    sample.captured_at.isoformat()
                )
                await nodes["raw_x"].write_value(sample.raw_x)
                await nodes["raw_y"].write_value(sample.raw_y)
                await nodes["raw_z"].write_value(sample.raw_z)
                await nodes["accel_x"].write_value(sample.accel_x)
                await nodes["accel_y"].write_value(sample.accel_y)
                await nodes["accel_z"].write_value(sample.accel_z)
                await nodes["buttons"].write_value(
                    ua.Variant(sample.buttons, ua.VariantType.UInt64)
                )
                for name in (
                    "up",
                    "down",
                    "left",
                    "right",
                    "a",
                    "b",
                    "one",
                    "two",
                    "plus",
                    "minus",
                    "home",
                ):
                    await nodes[f"button_{name}"].write_value(
                        button_pressed(sample.buttons, name)
                    )
                await nodes["battery"].write_value(
                    sample.battery_percent
                    if sample.battery_percent is not None
                    else -1.0
                )
                queue.task_done()


class PostgresSink:
    INSERT_SQL = """
        INSERT INTO public.wii_direct_sample (
            captured_at, adapter_id, session_id, sequence, monotonic_ns,
            raw_x, raw_y, raw_z, accel_x, accel_y, accel_z,
            buttons, battery_percent
        ) VALUES (
            %s, %s, %s, %s, %s,
            %s, %s, %s, %s, %s, %s,
            %s, %s
        )
        ON CONFLICT (adapter_id, session_id, sequence) DO NOTHING
    """

    def __init__(self, config: AppConfig) -> None:
        self.config = config

    def _row(self, sample: WiiSample) -> tuple:
        return (
            sample.captured_at,
            self.config.adapter_id,
            sample.session_id,
            sample.sequence,
            sample.monotonic_ns,
            sample.raw_x,
            sample.raw_y,
            sample.raw_z,
            sample.accel_x,
            sample.accel_y,
            sample.accel_z,
            sample.buttons,
            sample.battery_percent,
        )

    async def _write_batch(self, rows: Sequence[tuple]) -> None:
        import psycopg

        async with await psycopg.AsyncConnection.connect(
            self.config.postgres_dsn
        ) as connection:
            async with connection.cursor() as cursor:
                await cursor.executemany(self.INSERT_SQL, rows)

    async def run(self, queue: asyncio.Queue[WiiSample]) -> None:
        batch: list[WiiSample] = []
        while True:
            batch.append(await queue.get())
            # Flush when either the configured batch size or time limit is reached.
            deadline = (
                asyncio.get_running_loop().time()
                + self.config.postgres_flush_seconds
            )
            while len(batch) < self.config.postgres_batch_size:
                remaining = deadline - asyncio.get_running_loop().time()
                if remaining <= 0:
                    break
                try:
                    batch.append(
                        await asyncio.wait_for(queue.get(), timeout=remaining)
                    )
                except TimeoutError:
                    break

            delay = 1.0
            while True:
                try:
                    await self._write_batch([self._row(item) for item in batch])
                    for _ in batch:
                        queue.task_done()
                    batch.clear()
                    break
                except asyncio.CancelledError:
                    raise
                except Exception:
                    # Keep the batch in memory and retry with bounded exponential delay.
                    LOGGER.exception(
                        "PostgreSQL write failed; retrying in %.0f seconds",
                        delay,
                    )
                    await asyncio.sleep(delay)
                    delay = min(delay * 2, 30.0)
