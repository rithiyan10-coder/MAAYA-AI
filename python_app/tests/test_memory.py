import os
import tempfile
import unittest
from maaya_core.memory import ConversationMemory


class MemoryTests(unittest.TestCase):
    def test_persists_and_returns_oldest_to_newest(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "memory.sqlite3")
            memory = ConversationMemory(path)
            memory.add("user", "Vanakkam")
            memory.add("model", "Vanakkam! Eppadi irukkeenga?")
            self.assertEqual(
                memory.recent(),
                [
                    {"role": "user", "text": "Vanakkam"},
                    {"role": "model", "text": "Vanakkam! Eppadi irukkeenga?"},
                ],
            )
            reopened = ConversationMemory(path)
            self.assertEqual(len(reopened.recent()), 2)

    def test_ignores_empty_messages(self):
        with tempfile.TemporaryDirectory() as folder:
            memory = ConversationMemory(os.path.join(folder, "memory.sqlite3"))
            memory.add("user", "   ")
            self.assertEqual(memory.recent(), [])


if __name__ == "__main__":
    unittest.main()
