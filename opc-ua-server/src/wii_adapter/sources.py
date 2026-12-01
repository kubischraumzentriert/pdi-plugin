from __future__ import annotations

import asyncio
import math
import time
from collections.abc import AsyncIterator
from uuid import uuid4

from .config import AppConfig
from .model import BUTTON_BITS, WiiSample


class SimulatorSource:
    def __init__(self, config: AppConfig) -> None:
        self.config = config

    async def samples(self) -> AsyncIterator[WiiSample]:
        session_id = str(uuid4())
        interval = 1.0 / self.config.simulation_hz
        sequence = 0
        started = time.monotonic()
        while True:
            now = time.monotonic()
            phase = now - started
            x = round(100 * math.sin(phase * 2.0))
            y = round(80 * math.sin(phase * 1.3 + 0.7))
            z = round(100 + 20 * math.sin(phase * 0.7))
            yield WiiSample.create(
                session_id=session_id,
                sequence=sequence,
                monotonic_ns=time.monotonic_ns(),
                raw_x=x,
                raw_y=y,
                raw_z=z,
                calibration=self.config.calibration,
            )
            sequence += 1
            await asyncio.sleep(interval)


class EvdevSource:
    def __init__(self, config: AppConfig) -> None:
        self.config = config

    def _find_accelerometer(self):
        from evdev import InputDevice, ecodes, list_devices

        if self.config.device_path:
            return InputDevice(self.config.device_path)

        candidates = [InputDevice(path) for path in list_devices()]
        for device in candidates:
            capabilities = device.capabilities()
            if (
                self.config.device_name_contains.lower() in device.name.lower()
                and ecodes.EV_ABS in capabilities
            ):
                return device
        names = ", ".join(f"{d.path} ({d.name})" for d in candidates)
        raise RuntimeError(
            "Wii Remote accelerometer not found. "
            f"Available devices: {names or 'none'}"
        )

    def _find_buttons(self):
        from evdev import InputDevice, ecodes, list_devices

        if self.config.button_device_path:
            return InputDevice(self.config.button_device_path)

        candidates = [InputDevice(path) for path in list_devices()]
        for device in candidates:
            if (
                device.name == self.config.button_device_name
                and ecodes.EV_KEY in device.capabilities()
            ):
                return device
        names = ", ".join(f"{d.path} ({d.name})" for d in candidates)
        raise RuntimeError(
            "Wii Remote button device not found. "
            f"Available devices: {names or 'none'}"
        )

    async def samples(self) -> AsyncIterator[WiiSample]:
        from evdev import ecodes

        accelerometer = self._find_accelerometer()
        button_device = self._find_buttons()
        session_id = str(uuid4())
        sequence = 0
        axes = {"x": 0, "y": 0, "z": 0}
        buttons = 0
        axes_changed = False
        event_queue: asyncio.Queue[tuple[str, object | None]] = asyncio.Queue()

        axis_codes = {
            ecodes.ABS_RX: "x",
            ecodes.ABS_RY: "y",
            ecodes.ABS_RZ: "z",
            ecodes.ABS_X: "x",
            ecodes.ABS_Y: "y",
            ecodes.ABS_Z: "z",
        }

        button_codes = {
            ecodes.KEY_UP: BUTTON_BITS["up"],
            ecodes.KEY_DOWN: BUTTON_BITS["down"],
            ecodes.KEY_LEFT: BUTTON_BITS["left"],
            ecodes.KEY_RIGHT: BUTTON_BITS["right"],
            ecodes.BTN_A: BUTTON_BITS["a"],
            ecodes.BTN_B: BUTTON_BITS["b"],
            ecodes.BTN_1: BUTTON_BITS["one"],
            ecodes.BTN_2: BUTTON_BITS["two"],
            ecodes.KEY_NEXT: BUTTON_BITS["plus"],
            ecodes.KEY_PREVIOUS: BUTTON_BITS["minus"],
            ecodes.BTN_MODE: BUTTON_BITS["home"],
        }

        # Linux exposes acceleration and buttons as separate event devices.
        # Both readers feed one queue so their current states can be combined.
        async def read_events(source: str, device) -> None:
            try:
                async for event in device.async_read_loop():
                    await event_queue.put((source, event))
            finally:
                await event_queue.put((source, None))

        tasks = [
            asyncio.create_task(
                read_events("accelerometer", accelerometer),
                name="wiimote-accelerometer",
            ),
            asyncio.create_task(
                read_events("buttons", button_device),
                name="wiimote-buttons",
            ),
        ]
        try:
            while True:
                source, event = await event_queue.get()
                if event is None:
                    raise RuntimeError(f"Wii Remote {source} device closed")

                if source == "buttons":
                    if event.type == ecodes.EV_KEY and event.code in button_codes:
                        mask = 1 << button_codes[event.code]
                        # A single integer stores all pressed buttons as individual bits.
                        if event.value:
                            buttons |= mask
                        else:
                            buttons &= ~mask
                    continue

                if event.type == ecodes.EV_ABS and event.code in axis_codes:
                    axes[axis_codes[event.code]] = event.value
                    axes_changed = True
                    continue

                if (
                    event.type != ecodes.EV_SYN
                    or event.code != ecodes.SYN_REPORT
                    or not axes_changed
                ):
                    continue

                # SYN_REPORT marks a coherent Linux input frame. Publish only after
                # all axis changes belonging to that frame have been received.
                yield WiiSample.create(
                    session_id=session_id,
                    sequence=sequence,
                    monotonic_ns=time.monotonic_ns(),
                    raw_x=axes["x"],
                    raw_y=axes["y"],
                    raw_z=axes["z"],
                    calibration=self.config.calibration,
                    buttons=buttons,
                )
                sequence += 1
                axes_changed = False
        finally:
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
            accelerometer.close()
            button_device.close()


def create_source(config: AppConfig) -> SimulatorSource | EvdevSource:
    if config.source == "simulator":
        return SimulatorSource(config)
    if config.source == "evdev":
        return EvdevSource(config)
    raise ValueError(f"Unknown source type: {config.source}")
