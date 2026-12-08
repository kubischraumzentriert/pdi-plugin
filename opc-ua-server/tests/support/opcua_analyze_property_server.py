"""Short-lived controlled OPC UA hierarchy for the Analyze inventory regression."""

from __future__ import annotations

import argparse
import asyncio
import signal
from pathlib import Path

from asyncua import Server, ua

NAMESPACE_URI = "urn:pdi:opcua:analyze-property-test"


async def serve(endpoint: str, ready_file: Path) -> None:
    server = Server()
    await server.init()
    server.set_endpoint(endpoint)
    server.set_server_name("PDI Analyze Property Test Server")
    namespace = await server.register_namespace(NAMESPACE_URI)

    root = await server.nodes.objects.add_object(ua.NodeId("Root", namespace), "Root")
    sensor = await root.add_variable(
        ua.NodeId("Sensor", namespace), "Sensor", ua.Variant(42, ua.VariantType.Int32)
    )
    await sensor.add_property(
        ua.NodeId("Scale", namespace), "Scale", ua.Variant(0.5, ua.VariantType.Double)
    )

    stopping = asyncio.Event()
    loop = asyncio.get_running_loop()
    for signum in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(signum, stopping.set)

    async with server:
        ready_file.write_text("ready\n", encoding="utf-8")
        print(f"READY {endpoint}", flush=True)
        await stopping.wait()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--endpoint", required=True)
    parser.add_argument("--ready-file", required=True, type=Path)
    args = parser.parse_args()
    asyncio.run(serve(args.endpoint, args.ready_file))


if __name__ == "__main__":
    main()
