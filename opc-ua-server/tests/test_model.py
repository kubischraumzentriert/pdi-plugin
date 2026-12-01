import unittest

from wii_adapter.model import Calibration, WiiSample


class ModelTest(unittest.TestCase):
    def test_calibration_is_applied_to_sample(self) -> None:
        sample = WiiSample.create(
            session_id="test",
            sequence=4,
            monotonic_ns=123,
            raw_x=12,
            raw_y=18,
            raw_z=30,
            calibration=Calibration(
                offset_x=2,
                offset_y=8,
                offset_z=10,
                scale_x=0.5,
                scale_y=2.0,
                scale_z=-1.0,
            ),
        )

        self.assertEqual(
            (sample.accel_x, sample.accel_y, sample.accel_z),
            (5.0, 20.0, -20.0),
        )


if __name__ == "__main__":
    unittest.main()
