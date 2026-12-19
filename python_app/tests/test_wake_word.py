import unittest
from maaya_core.wake_word import WakeWordManager, WakeWordUnavailable


class WakeWordTests(unittest.TestCase):
    def test_disabled_by_default(self):
        manager = WakeWordManager()
        self.assertFalse(manager.running)
        with self.assertRaises(WakeWordUnavailable):
            manager.start()

    def test_no_model_never_opens_microphone(self):
        manager = WakeWordManager(enabled=True, detector=None)
        with self.assertRaises(WakeWordUnavailable):
            manager.start()
        self.assertFalse(manager.running)


if __name__ == "__main__":
    unittest.main()
