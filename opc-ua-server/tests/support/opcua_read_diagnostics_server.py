"""Deterministic local OPC UA endpoint used by the PDI Read Pan regression."""

from __future__ import annotations

import argparse
import asyncio
import signal
from datetime import datetime, timezone
from pathlib import Path

from asyncua import Server, ua

NAMESPACE_URI = "urn:pdi:opcua:read-diagnostics-test"


def quality_value(value: int, status: int) -> ua.DataValue:
    now = datetime.now(timezone.utc)
    return ua.DataValue(
        Value=ua.Variant(value, ua.VariantType.Int32),
        StatusCode=ua.StatusCode(status),
        SourceTimestamp=now,
        ServerTimestamp=now,
    )


async def serve(endpoint: str, ready_file: Path | None) -> None:
    server = Server()
    await server.init()
    server.set_endpoint(endpoint)
    server.set_server_name("PDI Read Diagnostics Test Server")
    namespace = await server.register_namespace(NAMESPACE_URI)

    nodes = {
        "Good": await server.nodes.objects.add_variable(
            ua.NodeId("Good", namespace), "Good", ua.Variant(17, ua.VariantType.Int32)
        ),
        "Bad": await server.nodes.objects.add_variable(
            ua.NodeId("Bad", namespace), "Bad", ua.Variant(99, ua.VariantType.Int32)
        ),
        "Uncertain": await server.nodes.objects.add_variable(
            ua.NodeId("Uncertain", namespace), "Uncertain", ua.Variant(9, ua.VariantType.Int32)
        ),
        "Trigger": await server.nodes.objects.add_variable(
            ua.NodeId("Trigger", namespace), "Trigger", ua.Variant(0, ua.VariantType.Int32)
        ),
    }
    await nodes["Trigger"].set_writable()
    await nodes["Bad"].write_value(quality_value(99, ua.StatusCodes.BadOutOfRange))
    await nodes["Uncertain"].write_value(
        quality_value(9, ua.StatusCodes.UncertainLastUsableValue)
    )

    stopping = asyncio.Event()
    loop = asyncio.get_running_loop()
    for signum in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(signum, stopping.set)

    async with server:
        if ready_file:
            ready_file.write_text("ready\n", encoding="utf-8")
        print(f"READY {endpoint}", flush=True)
        sequence = 0
        while not stopping.is_set():
            sequence += 1
            await nodes["Trigger"].write_value(ua.Variant(sequence, ua.VariantType.Int32))
            try:
                await asyncio.wait_for(stopping.wait(), timeout=0.025)
            except TimeoutError:
                pass


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--endpoint", required=True)
    parser.add_argument("--ready-file", type=Path)
    args = parser.parse_args()
    asyncio.run(serve(args.endpoint, args.ready_file))


if __name__ == "__main__":
    main()
