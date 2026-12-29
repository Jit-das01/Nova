import unittest

import basics


class BasicsTest(unittest.TestCase):
    def test_calculator(self):
        self.assertEqual(basics.handle("What is 25 times 4?"), "The answer is 100")
        self.assertEqual(basics.handle("calculate 20% of 1,500"), "The answer is 300")
        self.assertEqual(basics.handle("what's 7 divided by 0"), "I cannot divide by zero")

    def test_not_maths(self):
        for text in ("what is Python", "open Safari", "__import__('os')", "9**9**9"):
            self.assertIsNone(basics.handle(text), text)


if __name__ == "__main__":
    unittest.main()
