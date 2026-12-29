import unittest
from unittest import mock

from fastapi.testclient import TestClient

import app
import phone


class RemoteTest(unittest.TestCase):
    def post(self, host, headers=None):
        client = TestClient(app.app, base_url=f"https://{host}")
        return client.post("/api/command", json={"text": "time"}, headers=headers or {}).status_code

    def test_key_rules(self):
        with mock.patch.object(phone, "remote_key", return_value="secret"), mock.patch.object(app, "speak"):
            self.assertEqual(self.post("127.0.0.1"), 200)
            self.assertEqual(self.post("mac.tail1.ts.net"), 401)
            self.assertEqual(self.post("mac.tail1.ts.net", {"X-Nova-Key": "wrong"}), 401)
            self.assertEqual(self.post("mac.tail1.ts.net", {"X-Nova-Key": "secret"}), 200)
            self.assertEqual(self.post("127.0.0.1", {"X-Forwarded-For": "100.1.1.1"}), 401)
            self.assertEqual(self.post("evil.com"), 400)


if __name__ == "__main__":
    unittest.main()
