"""Small loopback OPC UA source with three independently controlled test tags."""

from __future__ import annotations

import argparse
import asyncio
import tomllib
from pathlib import Path
from urllib.parse import urlparse


CONFIG = Path(__file__).resolve().parents[2] / "config.model-server-test.toml"
TAG_TYPES = {
    "F1035_BKT_TRSP_NR": str,
    "C1040_K01_MAT_KG": float,
    "C1040_SHOT_P1_FILL_MM": float,
}


def load_config(path: Path) -> tuple[str, str, str, dict[str, object]]:
    with path.open("rb") as stream:
        raw = tomllib.load(stream)
    opcua = raw["opcua"]
    endpoint = str(opcua["endpoint"])
    if urlparse(endpoint).hostname not in {"127.0.0.1", "localhost", "::1"}:
        raise ValueError("The model-server test source must bind to a loopback address.")
    tags = dict(raw["tags"])
    if set(tags) != set(TAG_TYPES):
        raise ValueError("The test source must define exactly the three documented tags.")
    return endpoint, str(opcua["namespace"]), str(opcua["server_name"]), tags


def parse_value(tag: str, raw_value: str) -> object:
    if tag not in TAG_TYPES:
        raise ValueError(f"Unknown tag '{tag}'. Choose one of: {', '.join(TAG_TYPES)}.")
    try:
        return TAG_TYPES[tag](raw_value)
    except ValueError as error:
        expected = "text" if TAG_TYPES[tag] is str else "a number"
        raise ValueError(f"Value for {tag} must be {expected}.") from error


async def run(config_path: Path) -> None:
    from asyncua import Server, ua

    endpoint, namespace_uri, server_name, initial_values = load_config(config_path)
    server = Server()
    await server.init()
    server.set_endpoint(endpoint)
    server.set_server_name(server_name)
    namespace_index = await server.register_namespace(namespace_uri)
    folder = await server.nodes.objects.add_object(
        ua.NodeId("ModelServerTestSource", namespace_index), "ModelServerTestSource"
    )
    nodes = {}
    for tag, initial_value in initial_values.items():
        node = await folder.add_variable(ua.NodeId(tag, namespace_index), tag, initial_value)
        await node.set_writable()
        nodes[tag] = node

    print(f"Testquelle bereit: {endpoint}")
    print("Flacher Ordner Objects/ModelServerTestSource mit drei Tags; Steuerung: set TAG WERT | show | quit")
    async with server:
        while True:
            try:
                command = await asyncio.to_thread(input, "model-source> ")
            except EOFError:
                return
            words = command.strip().split(maxsplit=2)
            if not words:
                continue
            verb = words[0].lower()
            if verb in {"quit", "exit"}:
                return
            if verb == "show":
                for tag, node in nodes.items():
                    print(f"{tag}={await node.read_value()}")
                continue
            if verb == "set" and len(words) == 3:
                tag = words[1]
                value = parse_value(tag, words[2])
                await nodes[tag].write_value(value)
                print(f"gesetzt: {tag}={value}")
                continue
            print("Befehle: set TAG WERT | show | quit")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--config", type=Path, default=CONFIG)
    args = parser.parse_args()
    asyncio.run(run(args.config))


if __name__ == "__main__":
    main()
