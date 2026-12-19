"""MAAYA MARK.2 — minimal orb interface with live AI and voice."""
from __future__ import annotations

from math import sin, pi
from threading import Thread

from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.graphics import Color, Ellipse, Line, Rectangle
from kivy.metrics import dp
from kivy.properties import NumericProperty, BooleanProperty
from kivy.uix.floatlayout import FloatLayout
from kivy.uix.label import Label
from kivy.uix.button import Button

from maaya_core.ai_engine import AIEngine, AIEngineError
from maaya_core.memory import ConversationMemory
from maaya_core.cloud_memory import SupabaseCloudMemory, CloudSyncError
from maaya_core.voice import AndroidVoice


BG = (1.0, 0.955, 0.972, 1.0)
INK = (0.39, 0.23, 0.30, 1.0)
PINK = (0.91, 0.40, 0.62, 1.0)


class HolographicOrb(FloatLayout):
    phase = NumericProperty(0.0)
    listening = BooleanProperty(False)

    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        with self.canvas:
            self.halo_color = Color(1.0, 0.42, 0.66, 0.13)
            self.halo = Ellipse()
            self.outer_color = Color(0.91, 0.39, 0.62, 0.42)
            self.outer_ring = Line(circle=(0, 0, 1), width=dp(1.0))
            self.orbit_color = Color(0.97, 0.55, 0.71, 0.58)
            self.orbit_a = Line(ellipse=(0, 0, 1, 1, 12, 166), width=dp(1.15))
            self.orbit_b = Line(ellipse=(0, 0, 1, 1, 194, 348), width=dp(1.0))
            self.body_color = Color(1.0, 0.72, 0.82, 0.94)
            self.body = Ellipse()
            self.inner_color = Color(1.0, 0.86, 0.91, 0.98)
            self.inner = Ellipse()
            self.core_color = Color(1.0, 0.97, 0.985, 1.0)
            self.core = Ellipse()
            self.glint_color = Color(1, 1, 1, 0.78)
            self.glint = Ellipse()
        self.bind(pos=self.redraw, size=self.redraw)
        self.bind(phase=self.redraw, listening=self.update_state)
        Clock.schedule_interval(self.tick, 1 / 30)

    def tick(self, dt):
        self.phase = (self.phase + dt * 0.85) % (2 * pi)

    def update_state(self, *_):
        if self.listening:
            self.halo_color.rgba = (1.0, 0.30, 0.58, 0.23)
            self.orbit_color.rgba = (1.0, 0.36, 0.63, 0.78)
        else:
            self.halo_color.rgba = (1.0, 0.42, 0.66, 0.13)
            self.orbit_color.rgba = (0.97, 0.55, 0.71, 0.58)

    def redraw(self, *_):
        if self.width <= 0 or self.height <= 0:
            return
        cx, cy = self.center
        radius = min(self.width, self.height) * 0.255
        r = radius * (1.0 + 0.018 * sin(self.phase * 2.0))
        self.halo.pos = (cx - r * 1.48, cy - r * 1.48)
        self.halo.size = (r * 2.96, r * 2.96)
        self.outer_ring.circle = (cx, cy, r * 1.42)
        self.orbit_a.ellipse = (cx-r*1.48, cy-r*.58, r*2.96, r*1.16,
                                10+5*sin(self.phase), 166+5*sin(self.phase))
        self.orbit_b.ellipse = (cx-r*1.40, cy-r*.54, r*2.80, r*1.08,
                                194+4*sin(self.phase), 348+4*sin(self.phase))
        self.body.pos, self.body.size = (cx-r, cy-r), (r*2, r*2)
        self.inner.pos, self.inner.size = (cx-r*.79, cy-r*.79), (r*1.58, r*1.58)
        self.core.pos, self.core.size = (cx-r*.57, cy-r*.57), (r*1.14, r*1.14)
        self.glint.pos, self.glint.size = (cx-r*.34, cy+r*.28), (r*.34, r*.15)


class MaayaScreen(FloatLayout):
    def __init__(self, app, **kwargs):
        super().__init__(**kwargs)
        self.app = app
        with self.canvas.before:
            Color(*BG)
            self.background = Rectangle(pos=self.pos, size=self.size)
        self.bind(pos=self.update_background, size=self.update_background)

        self.brand = Label(
            text="[b]MAAYA[/b] [color=#D96C91]MARK.2[/color]", markup=True,
            color=INK, font_size=dp(21), size_hint=(1, None), height=dp(48),
            pos_hint={"center_x": .5, "top": .965},
        )
        self.add_widget(self.brand)
        self.orb = HolographicOrb(
            size_hint=(.94, .62), pos_hint={"center_x": .5, "center_y": .535},
        )
        self.add_widget(self.orb)
        self.status = Label(
            text="TAP TO SPEAK", color=(.67, .40, .51, 1),
            font_size=dp(11), size_hint=(1, None), height=dp(28),
            pos_hint={"center_x": .5, "center_y": .205},
        )
        self.add_widget(self.status)
        self.mic = Button(
            text="MIC", font_size=dp(15), color=(1, 1, 1, 1),
            background_normal="", background_down="", background_color=PINK,
            size_hint=(None, None), size=(dp(66), dp(66)),
            pos_hint={"center_x": .5, "center_y": .095},
        )
        self.mic.bind(on_release=self.on_mic)
        self.add_widget(self.mic)

    def update_background(self, *_):
        self.background.pos, self.background.size = self.pos, self.size

    def set_status(self, message):
        self.status.text = message.upper()
        self.orb.listening = message.upper() in ("LISTENING", "THINKING", "SPEAKING")
        self.mic.background_color = (0.78, .29, .49, 1) if self.orb.listening else PINK

    def on_mic(self, *_):
        self.app.start_voice_input()


class MaayaApp(App):
    title = "MAAYA MARK.2"

    def build(self):
        Window.clearcolor = BG
        self.memory = ConversationMemory(self.user_data_dir + "/maaya_memory.sqlite3")
        self.cloud_memory = SupabaseCloudMemory(self.user_data_dir)
        self.ai = AIEngine()
        self.screen = MaayaScreen(self)
        self.voice = AndroidVoice(
            on_text=lambda text: Clock.schedule_once(lambda _dt: self.handle_prompt(text), 0),
            on_state=lambda state: Clock.schedule_once(lambda _dt: self.screen.set_status(state), 0),
            on_error=lambda message: Clock.schedule_once(lambda _dt: self.show_error(message), 0),
        )
        return self.screen

    def start_voice_input(self):
        try:
            from android.permissions import Permission, check_permission, request_permissions
            if not check_permission(Permission.RECORD_AUDIO):
                self.screen.set_status("MIC PERMISSION")
                request_permissions([Permission.RECORD_AUDIO], self._permission_result)
                return
        except ImportError:
            # Desktop preview has no Android microphone bridge.
            self.show_error("Voice input works in the Android build.")
            return
        self.voice.listen()

    def _permission_result(self, permissions, grants):
        if grants and all(grants):
            self.voice.listen()
        else:
            self.show_error("Microphone permission is required to speak to MAAYA.")

    def show_error(self, message):
        self.screen.set_status("TAP TO SPEAK")
        print("MAAYA:", message)

    def handle_prompt(self, prompt):
        prompt = (prompt or "").strip()
        if not prompt:
            self.screen.set_status("TAP TO SPEAK")
            return
        self.memory.add("user", prompt)
        self.screen.set_status("THINKING")

        def work():
            try:
                history = self.memory.recent(12)
                try:
                    self.cloud_memory.save_message("user", prompt)
                    cloud_history = self.cloud_memory.recent_messages(12)
                    if cloud_history:
                        history = cloud_history
                except CloudSyncError as cloud_error:
                    print("MAAYA cloud memory offline; using local memory:", cloud_error)
                reply = self.ai.ask(prompt, history)
                self.memory.add("model", reply)
                try:
                    self.cloud_memory.save_message("assistant", reply)
                except CloudSyncError as cloud_error:
                    print("MAAYA cloud reply sync failed; local copy retained:", cloud_error)
                Clock.schedule_once(lambda _dt: self.voice.speak(reply), 0)
            except AIEngineError as exc:
                Clock.schedule_once(lambda _dt: self.show_error(str(exc)), 0)
            except Exception as exc:
                Clock.schedule_once(lambda _dt: self.show_error("Unexpected assistant error: " + str(exc)), 0)

        Thread(target=work, daemon=True).start()

    def on_pause(self):
        return True

    def on_stop(self):
        if hasattr(self, "voice"):
            self.voice.close()


if __name__ == "__main__":
    MaayaApp().run()
