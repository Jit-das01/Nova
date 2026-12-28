import unittest

import core


class CoreTest(unittest.TestCase):
    def test_wake_word(self):
        self.assertEqual(core.after_wake_word("Hey Nova, open Safari."), "open Safari.")
        self.assertIsNone(core.after_wake_word("open Safari"))

    def test_parse(self):
        self.assertEqual(core.parse("Open Safari."), ("open", "safari"))
        self.assertEqual(core.parse("volume down"), ("volume", "- 15"))
        self.assertEqual(core.parse("What is Python?"), ("chat", "What is Python?"))


if __name__ == "__main__":
    unittest.main()
