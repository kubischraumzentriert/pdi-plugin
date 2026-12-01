from __future__ import annotations

import argparse
import statistics
import time


POSITIONS = (
    ("x_pos", "X-Achse nach oben"),
    ("x_neg", "X-Achse nach unten"),
    ("y_pos", "Y-Achse nach oben"),
    ("y_neg", "Y-Achse nach unten"),
    ("z_pos", "Z-Achse nach oben"),
    ("z_neg", "Z-Achse nach unten"),
)


def find_accelerometer(device_path: str | None, name_contains: str):
    from evdev import InputDevice, ecodes, list_devices

    if device_path:
        return InputDevice(device_path)
    for path in list_devices():
        device = InputDevice(path)
        if (
            name_contains.lower() in device.name.lower()
            and ecodes.EV_ABS in device.capabilities()
        ):
            return device
    raise RuntimeError(f"Kein Eingabegerät mit Namen '{name_contains}' gefunden")


def collect_medians(device, duration: float) -> tuple[float, float, float]:
    from evdev import ecodes

    axis_codes = {
        ecodes.ABS_RX: 0,
        ecodes.ABS_RY: 1,
        ecodes.ABS_RZ: 2,
        ecodes.ABS_X: 0,
        ecodes.ABS_Y: 1,
        ecodes.ABS_Z: 2,
    }
    current = [0, 0, 0]
    samples: list[list[int]] = [[], [], []]
    deadline = time.monotonic() + duration

    # Medians suppress short motion spikes while the controller is being positioned.
    while time.monotonic() < deadline:
        for event in device.read_loop():
            if event.type == ecodes.EV_ABS and event.code in axis_codes:
                current[axis_codes[event.code]] = event.value
            elif event.type == ecodes.EV_SYN and event.code == ecodes.SYN_REPORT:
                for index, value in enumerate(current):
                    samples[index].append(value)
                if time.monotonic() >= deadline:
                    break

    if any(not values for values in samples):
        raise RuntimeError("Keine vollständigen Beschleunigungsdaten empfangen")
    return tuple(statistics.median(values) for values in samples)


def calibration_pair(
    positive: float, negative: float, target: float
) -> tuple[float, float]:
    if positive == negative:
        raise ValueError("Positive und negative Referenzwerte sind identisch")
    # Midpoint removes the sensor offset; the span maps -1 g to +1 g.
    offset = (positive + negative) / 2.0
    scale = (2.0 * target) / (positive - negative)
    return offset, scale


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Sechs-Lagen-Kalibrierung der Wii Remote"
    )
    parser.add_argument("--device", help="Optional: /dev/input/eventN")
    parser.add_argument(
        "--name",
        default="Nintendo Wii Remote Accelerometer",
        help="Teil des Gerätenamens für die automatische Suche",
    )
    parser.add_argument(
        "--seconds",
        type=float,
        default=3.0,
        help="Messdauer pro Lage",
    )
    parser.add_argument(
        "--unit",
        choices=("g", "mps2"),
        default="mps2",
        help="Zieleinheit: g oder m/s²",
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    target = 1.0 if args.unit == "g" else 9.80665
    device = find_accelerometer(args.device, args.name)
    readings: dict[str, tuple[float, float, float]] = {}

    print(f"Gerät: {device.path} - {device.name}")
    print("Remote in jeder Lage ruhig auf eine ebene Fläche legen.")
    for key, description in POSITIONS:
        input(f"\n{description}. Danach Enter drücken ... ")
        print(f"Messe {args.seconds:.1f} Sekunden ...")
        readings[key] = collect_medians(device, args.seconds)
        print("Median X/Y/Z:", readings[key])

    offsets = []
    scales = []
    for index, axis in enumerate(("x", "y", "z")):
        offset, scale = calibration_pair(
            readings[f"{axis}_pos"][index],
            readings[f"{axis}_neg"][index],
            target,
        )
        offsets.append(offset)
        scales.append(scale)

    unit = "g" if args.unit == "g" else "m/s²"
    print(f"\nKalibrierung für {unit}:")
    print("[calibration]")
    for axis, value in zip(("x", "y", "z"), offsets):
        print(f"offset_{axis} = {value:.8f}")
    for axis, value in zip(("x", "y", "z"), scales):
        print(f"scale_{axis} = {value:.8f}")
