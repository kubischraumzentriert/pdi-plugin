from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone

BUTTON_BITS = {
    "up": 0,
    "down": 1,
    "left": 2,
    "right": 3,
    "a": 4,
    "b": 5,
    "one": 6,
    "two": 7,
    "plus": 8,
    "minus": 9,
    "home": 10,
}


def button_pressed(buttons: int, name: str) -> bool:
    # Shift the requested bit into place and test it against the complete mask.
    return bool(buttons & (1 << BUTTON_BITS[name]))


@dataclass(frozen=True, slots=True)
class Calibration:
    offset_x: float = 0.0
    offset_y: float = 0.0
    offset_z: float = 0.0
    scale_x: float = 1.0
    scale_y: float = 1.0
    scale_z: float = 1.0

    def apply(self, x: int, y: int, z: int) -> tuple[float, float, float]:
        # First remove the zero-point error, then convert raw counts to g or m/s2.
        return (
            (x - self.offset_x) * self.scale_x,
            (y - self.offset_y) * self.scale_y,
            (z - self.offset_z) * self.scale_z,
        )


@dataclass(frozen=True, slots=True)
class WiiSample:
    session_id: str
    sequence: int
    captured_at: datetime
    monotonic_ns: int
    raw_x: int
    raw_y: int
    raw_z: int
    accel_x: float
    accel_y: float
    accel_z: float
    buttons: int = 0
    battery_percent: float | None = None

    @classmethod
    def create(
        cls,
        *,
        session_id: str,
        sequence: int,
        monotonic_ns: int,
        raw_x: int,
        raw_y: int,
        raw_z: int,
        calibration: Calibration,
        buttons: int = 0,
        battery_percent: float | None = None,
    ) -> "WiiSample":
        accel_x, accel_y, accel_z = calibration.apply(raw_x, raw_y, raw_z)
        return cls(
            session_id=session_id,
            sequence=sequence,
            captured_at=datetime.now(timezone.utc),
            monotonic_ns=monotonic_ns,
            raw_x=raw_x,
            raw_y=raw_y,
            raw_z=raw_z,
            accel_x=accel_x,
            accel_y=accel_y,
            accel_z=accel_z,
            buttons=buttons,
            battery_percent=battery_percent,
        )
