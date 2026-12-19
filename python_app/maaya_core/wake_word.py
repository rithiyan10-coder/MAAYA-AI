"""Explicit opt-in gate for future wake-word support.

No microphone is opened here. A real always-on detector requires a bundled,
licensed offline model and a native Android foreground microphone service.
"""
class WakeWordUnavailable(RuntimeError):
    pass


class WakeWordManager:
    def __init__(self, enabled: bool = False, detector=None):
        self.enabled = bool(enabled)
        self.detector = detector
        self.running = False

    @property
    def available(self):
        return self.detector is not None

    def start(self):
        if not self.enabled:
            raise WakeWordUnavailable("Wake word is off. Enable it explicitly in settings.")
        if self.detector is None:
            raise WakeWordUnavailable(
                "No offline wake-word model or Android foreground microphone service is installed."
            )
        self.detector.start()
        self.running = True

    def stop(self):
        if self.detector is not None and self.running:
            self.detector.stop()
        self.running = False
