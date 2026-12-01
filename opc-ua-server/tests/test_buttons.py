import unittest

from wii_adapter.model import BUTTON_BITS, button_pressed


class ButtonTest(unittest.TestCase):
    def test_individual_buttons(self) -> None:
        buttons = (1 << BUTTON_BITS["a"]) | (1 << BUTTON_BITS["plus"])
        self.assertTrue(button_pressed(buttons, "a"))
        self.assertTrue(button_pressed(buttons, "plus"))
        self.assertFalse(button_pressed(buttons, "b"))

    def test_all_button_bits_are_unique(self) -> None:
        self.assertEqual(len(BUTTON_BITS), len(set(BUTTON_BITS.values())))


if __name__ == "__main__":
    unittest.main()
