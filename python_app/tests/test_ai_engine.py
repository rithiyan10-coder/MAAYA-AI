import json
import unittest
from unittest.mock import patch
from maaya_core.ai_engine import AIEngine, AIEngineError


class FakeResponse:
    def __init__(self, payload):
        self.payload = payload
    def __enter__(self):
        return self
    def __exit__(self, *args):
        return False
    def read(self):
        return json.dumps(self.payload).encode("utf-8")


class AIEngineTests(unittest.TestCase):
    @patch("maaya_core.ai_engine.urlopen")
    def test_sends_worker_contract_and_reads_reply(self, mocked):
        mocked.return_value = FakeResponse({"reply": "Vanakkam!"})
        engine = AIEngine("https://example.test/chat")
        reply = engine.ask("Hi", [{"role": "user", "text": "Hello"}])
        self.assertEqual(reply, "Vanakkam!")
        request = mocked.call_args.args[0]
        body = json.loads(request.data.decode("utf-8"))
        self.assertEqual(body["message"], "Hi")
        self.assertEqual(body["history"][0]["text"], "Hello")

    def test_rejects_blank_prompt(self):
        with self.assertRaises(AIEngineError):
            AIEngine().ask(" ", [])


if __name__ == "__main__":
    unittest.main()
