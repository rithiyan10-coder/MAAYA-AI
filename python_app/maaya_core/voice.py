"""Android speech recognition and Tamil text-to-speech adapters.

Desktop runs safely without Android APIs; on Android, python-for-android's
PyJNIus bridges to Android SpeechRecognizer and TextToSpeech.
"""
from __future__ import annotations


class AndroidVoice:
    def __init__(self, on_text, on_state, on_error):
        self.on_text = on_text
        self.on_state = on_state
        self.on_error = on_error
        self.recognizer = None
        self.listener = None
        self.tts = None
        self.tts_listener = None
        self._ready = False
        self._init_android()

    def _init_android(self):
        try:
            from jnius import autoclass, PythonJavaClass, java_method
            PythonActivity = autoclass("org.kivy.android.PythonActivity")
            mActivity = PythonActivity.mActivity

            SpeechRecognizer = autoclass("android.speech.SpeechRecognizer")
            RecognizerIntent = autoclass("android.speech.RecognizerIntent")
            Intent = autoclass("android.content.Intent")
            Locale = autoclass("java.util.Locale")
            TextToSpeech = autoclass("android.speech.tts.TextToSpeech")
            Bundle = autoclass("android.os.Bundle")

            owner = self

            class RecognitionListener(PythonJavaClass):
                __javainterfaces__ = ["android/speech/RecognitionListener"]
                __javacontext__ = "app"

                @java_method("(Landroid/os/Bundle;)V")
                def onReadyForSpeech(self, params):
                    owner.on_state("LISTENING")

                @java_method("()V")
                def onBeginningOfSpeech(self):
                    owner.on_state("LISTENING")

                @java_method("(F)V")
                def onRmsChanged(self, rmsdB):
                    pass

                @java_method("([B)V")
                def onBufferReceived(self, buffer):
                    pass

                @java_method("()V")
                def onEndOfSpeech(self):
                    owner.on_state("THINKING")

                @java_method("(I)V")
                def onError(self, error):
                    owner.on_error("Speech recognition error. Try again.")

                @java_method("(Landroid/os/Bundle;)V")
                def onResults(self, results):
                    values = results.getStringArrayList(
                        RecognizerIntent.EXTRA_RESULTS
                    )
                    if values and values.size() > 0:
                        owner.on_text(str(values.get(0)))
                    else:
                        owner.on_error("I couldn't hear that clearly.")

                @java_method("(Landroid/os/Bundle;)V")
                def onPartialResults(self, partial):
                    pass

                @java_method("(ILandroid/os/Bundle;)V")
                def onEvent(self, eventType, params):
                    pass

            class TTSListener(PythonJavaClass):
                __javainterfaces__ = ["android/speech/tts/TextToSpeech$OnInitListener"]
                __javacontext__ = "app"

                @java_method("(I)V")
                def onInit(self, status):
                    try:
                        if status == TextToSpeech.SUCCESS:
                            result = owner.tts.setLanguage(Locale("ta", "IN"))
                            if result == TextToSpeech.LANG_MISSING_DATA or result == TextToSpeech.LANG_NOT_SUPPORTED:
                                owner.tts.setLanguage(Locale.US)
                            owner._ready = True
                    except Exception:
                        owner._ready = False

            self.listener = RecognitionListener()
            self.recognizer = SpeechRecognizer.createSpeechRecognizer(mActivity)
            self.recognizer.setRecognitionListener(self.listener)
            self.tts_listener = TTSListener()
            self.tts = TextToSpeech(mActivity, self.tts_listener)
            self._recognizer_intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            self._recognizer_intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            self._recognizer_intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
            self._recognizer_intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN")
            self._recognizer_intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to MAAYA")
            self._android_ready = True
        except Exception:
            self._android_ready = False

    def listen(self):
        if not self._android_ready:
            self.on_error("Voice input is available in the Android build.")
            return
        try:
            self.on_state("LISTENING")
            self.recognizer.startListening(self._recognizer_intent)
        except Exception:
            self.on_error("Couldn't start the microphone. Check microphone permission.")

    def speak(self, text: str):
        if not self._android_ready or not self._ready or self.tts is None:
            self.on_state("TAP TO SPEAK")
            return
        try:
            self.on_state("SPEAKING")
            self.tts.speak(text, 0, None, "maaya-reply")
        except Exception:
            self.on_state("TAP TO SPEAK")

    def close(self):
        try:
            if self.recognizer is not None:
                self.recognizer.destroy()
            if self.tts is not None:
                self.tts.stop()
                self.tts.shutdown()
        except Exception:
            pass
