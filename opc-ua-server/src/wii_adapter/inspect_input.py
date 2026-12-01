from __future__ import annotations

import asyncio


async def inspect() -> None:
    from evdev import InputDevice, categorize, list_devices

    devices = [InputDevice(path) for path in list_devices()]
    if not devices:
        print("No /dev/input/event* devices are visible.")
        return

    for index, device in enumerate(devices):
        print(f"[{index}] {device.path}: {device.name}")
    selected = int(input("Device number: "))
    device = devices[selected]
    print(f"Reading {device.path}. Press Ctrl+C to stop.")
    async for event in device.async_read_loop():
        print(categorize(event))


def main() -> None:
    try:
        asyncio.run(inspect())
    except KeyboardInterrupt:
        pass
