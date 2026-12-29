import tempfile
import unittest
from pathlib import Path
from unittest import mock

import phone


class PhoneTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        patches = [mock.patch.object(phone, "CONFIG", Path(folder.name) / "c.json"),
                   mock.patch.object(phone, "ok", return_value=True)]
        self.ok = [p.start() for p in patches][1]
        self.addCleanup(mock.patch.stopall)
        phone.pending = None
        phone.handle("save contact Ma as +91 00000 00000")

    def test_message_needs_yes(self):
        self.assertIn("Say Nova yes", phone.handle("message Ma saying I am late."))
        self.ok.assert_not_called()
        self.assertEqual(phone.handle("Yes."), "Passed to Messages")
        self.assertEqual(self.ok.call_args[0][0][-2:], ["+910000000000", "I am late"])

    def test_no_cancels(self):
        phone.handle("call Ma")
        self.assertEqual(phone.handle("no"), "Cancelled")
        self.assertIsNone(phone.handle("yes"))
        self.ok.assert_not_called()

    def test_unknown_contact_and_other_commands(self):
        self.assertIn("don't have", phone.handle("call Bob"))
        self.assertIsNone(phone.handle("open Safari"))


if __name__ == "__main__":
    unittest.main()
