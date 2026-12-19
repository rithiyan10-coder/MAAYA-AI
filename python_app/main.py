"""MAAYA MARK.2 — Phase 2 minimal holographic orb UI.

The microphone control is a visual prototype only. Real speech capture and
assistant interaction are implemented in later integration phases.
"""
from __future__ import annotations

from math import sin, pi
from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.graphics import Color, Ellipse, Line, Rectangle
from kivy.metrics import dp
from kivy.properties import NumericProperty, BooleanProperty
from kivy.uix.floatlayout import FloatLayout
from kivy.uix.label import Label
from kivy.uix.button import Button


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
        pulse = 1.0 + 0.018 * sin(self.phase * 2.0)
        r = radius * pulse

        self.halo.pos = (cx - r * 1.48, cy - r * 1.48)
        self.halo.size = (r * 2.96, r * 2.96)
        self.outer_ring.circle = (cx, cy, r * 1.42)
        self.orbit_a.ellipse = (
            cx - r * 1.48, cy - r * 0.58, r * 2.96, r * 1.16,
            10 + 5 * sin(self.phase), 166 + 5 * sin(self.phase)
        )
        self.orbit_b.ellipse = (
            cx - r * 1.40, cy - r * 0.54, r * 2.80, r * 1.08,
            194 + 4 * sin(self.phase), 348 + 4 * sin(self.phase)
        )
        self.body.pos = (cx - r, cy - r)
        self.body.size = (r * 2, r * 2)
        self.inner.pos = (cx - r * 0.79, cy - r * 0.79)
        self.inner.size = (r * 1.58, r * 1.58)
        self.core.pos = (cx - r * 0.57, cy - r * 0.57)
        self.core.size = (r * 1.14, r * 1.14)
        self.glint.pos = (cx - r * 0.34, cy + r * 0.28)
        self.glint.size = (r * 0.34, r * 0.15)


class MaayaScreen(FloatLayout):
    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        with self.canvas.before:
            Color(*BG)
            self.background = Rectangle(pos=self.pos, size=self.size)
        self.bind(pos=self.update_background, size=self.update_background)

        self.brand = Label(
            text="[b]MAAYA[/b] [color=#D96C91]MARK.2[/color]",
            markup=True,
            color=INK,
            font_size=dp(21),
            size_hint=(1, None),
            height=dp(48),
            pos_hint={"center_x": 0.5, "top": 0.965},
        )
        self.add_widget(self.brand)

        self.orb = HolographicOrb(
            size_hint=(0.94, 0.62),
            pos_hint={"center_x": 0.5, "center_y": 0.535},
        )
        self.add_widget(self.orb)

        self.status = Label(
            text="TAP TO SPEAK",
            color=(0.67, 0.40, 0.51, 1),
            font_size=dp(11),
            size_hint=(1, None),
            height=dp(28),
            pos_hint={"center_x": 0.5, "center_y": 0.205},
        )
        self.add_widget(self.status)

        self.mic = Button(
            text="MIC",
            font_size=dp(15),
            color=(1, 1, 1, 1),
            background_normal="",
            background_down="",
            background_color=PINK,
            size_hint=(None, None),
            size=(dp(66), dp(66)),
            pos_hint={"center_x": 0.5, "center_y": 0.095},
        )
        self.mic.bind(on_release=self.toggle_mic)
        self.add_widget(self.mic)

    def update_background(self, *_):
        self.background.pos = self.pos
        self.background.size = self.size

    def toggle_mic(self, *_):
        self.orb.listening = not self.orb.listening
        if self.orb.listening:
            self.status.text = "LISTENING"
            self.mic.background_color = (0.78, 0.29, 0.49, 1)
        else:
            self.status.text = "TAP TO SPEAK"
            self.mic.background_color = PINK


class MaayaApp(App):
    title = "MAAYA MARK.2"

    def build(self):
        Window.clearcolor = BG
        return MaayaScreen()


if __name__ == "__main__":
    MaayaApp().run()
