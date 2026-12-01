import unittest

from wii_adapter.calibrate import calibration_pair


class CalibrationTest(unittest.TestCase):
    def test_symmetric_pair(self) -> None:
        offset, scale = calibration_pair(200, -100, 9.80665)
        self.assertAlmostEqual(offset, 50.0)
        self.assertAlmostEqual(scale, 19.6133 / 300)

    def test_reversed_axis_keeps_sign(self) -> None:
        offset, scale = calibration_pair(-100, 200, 1.0)
        self.assertAlmostEqual(offset, 50.0)
        self.assertLess(scale, 0)


if __name__ == "__main__":
    unittest.main()
