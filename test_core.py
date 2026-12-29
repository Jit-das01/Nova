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

    def test_clock_questions(self):
        for q in ("what's the date and time right now", "What time is it?", "what day is it today", "tell me the time"):
            self.assertEqual(core.parse(q)[0], "clock", q)
        self.assertEqual(core.parse("what is a date in SQL")[0], "chat")


if __name__ == "__main__":
    unittest.main()
