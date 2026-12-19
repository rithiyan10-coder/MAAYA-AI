"""MAAYA MARK.2 — Python/Kivy Android application foundation.

Run on desktop: python main.py
Android packaging: buildozer android debug
"""
from __future__ import annotations

import json
import os
import sqlite3
import threading
from datetime import datetime
from urllib.request import Request, urlopen
from urllib.error import URLError, HTTPError

from kivy.app import App
from kivy.clock import Clock
from kivy.animation import Animation
from kivy.core.window import Window
from kivy.graphics import Color, Ellipse, Line, RoundedRectangle
from kivy.metrics import dp
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.textinput import TextInput
from kivy.uix.widget import Widget

API_URL = os.environ.get(
    "MAAYA_API_URL",
    "https://maaya-ai-api.maaya-ai.workers.dev/chat",
)
DB_PATH = os.path.join(os.path.dirname(__file__), "maaya_memory.sqlite3")

BG = (1.0, 0.91, 0.95, 1)
INK = (0.36, 0.16, 0.27, 1)
PINK = (0.96, 0.38, 0.65, 1)


class Memory:
    """Small local conversation store. Never stores API credentials."""

    def __init__(self, path: str = DB_PATH):
        self.path = path
        with sqlite3.connect(self.path) as db:
            db.execute(
                """CREATE TABLE IF NOT EXISTS messages (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    role TEXT NOT NULL,
                    content TEXT NOT NULL,
                    created_at TEXT NOT NULL
                )"""
            )

    def add(self, role: str, content: str) -> None:
        with sqlite3.connect(self.path) as db:
            db.execute(
                "INSERT INTO messages(role, content, created_at) VALUES(?,?,?)",
                (role, content, datetime.utcnow().isoformat()),
            )

    def recent(self, limit: int = 12) -> list[dict]:
        with sqlite3.connect(self.path) as db:
            rows = db.execute(
                "SELECT role, content FROM messages ORDER BY id DESC LIMIT ?",
                (limit,),
            ).fetchall()
        rows.reverse()
        # Keep the backend's existing role/text message contract.
        return [{"role": role, "text": content} for role, content in rows]


class Orb(Widget):
    """Single animated pink orb; no dashboard cards or navigation."""

    def __init__(self, **kwargs):
        super().__init__(**kwargs)
        self.phase = 0
        with self.canvas:
            self.halo_color = Color(1, 0.45, 0.70, 0.16)
            self.halo = Ellipse()
            self.ring_color = Color(1, 1, 1, 0.72)
            self.ring = Line(ellipse=(0, 0, 1, 1), width=1.2)
            self.orb_color = Color(0.92, 0.36, 0.65, 1)
            self.body = Ellipse()
            self.highlight_color = Color(1, 0.92, 0.97, 0.75)
            self.highlight = Ellipse()
        self.bind(pos=self.redraw, size=self.redraw)
        Clock.schedule_interval(self.pulse, 1 / 30)

    def redraw(self, *_):
        diameter = min(self.width * 0.62, self.height * 0.68, dp(270))
        x = self.center_x - diameter / 2
        y = self.center_y - diameter / 2
        self.halo.pos = (x - dp(24), y - dp(24))
        self.halo.size = (diameter + dp(48), diameter + dp(48))
        self.ring.ellipse = (x - dp(13), y - dp(13), diameter + dp(26), diameter + dp(26))
        self.body.pos = (x, y)
        self.body.size = (diameter, diameter)
        self.highlight.pos = (x + diameter * .19, y + diameter * .64)
        self.highlight.size = (diameter * .19, diameter * .09)

    def pulse(self, _dt):
        self.phase += 0.055
        alpha = 0.12 + (0.08 * (1 + __import__("math").sin(self.phase)))
        self.halo_color.a = alpha


class MaayaApp(App):
    title = "MAAYA MARK.2"

    def build(self):
        Window.clearcolor = BG
        self.memory = Memory()
        self.busy = False

        root = BoxLayout(
            orientation="vertical",
            padding=(dp(24), dp(20)),
            spacing=dp(12),
        )

        brand = Label(
            text="[b]MAAYA[/b]\n[size=14]MARK.2[/size]",
            markup=True,
            color=INK,
            font_size=dp(30),
            size_hint_y=.17,
            halign="center",
            valign="middle",
        )
        brand.bind(size=lambda w, s: setattr(w, "text_size", s))
        root.add_widget(brand)

        self.orb = Orb(size_hint_y=.52)
        root.add_widget(self.orb)

        self.status = Label(
            text="Ready to talk",
            color=INK,
            font_size=dp(15),
            size_hint_y=.07,
        )
        root.add_widget(self.status)

        self.reply = Label(
            text="Vanakkam! I'm MAAYA.",
            color=INK,
            font_size=dp(15),
            size_hint_y=.12,
            halign="center",
            valign="middle",
        )
        self.reply.bind(size=lambda w, s: setattr(w, "text_size", (s[0], None)))
        root.add_widget(self.reply)

        self.entry = TextInput(
            hint_text="Message MAAYA…",
            multiline=False,
            size_hint_y=None,
            height=dp(50),
            padding=(dp(14), dp(14)),
            background_normal="",
            background_active="",
            background_color=(1, 1, 1, .92),
            foreground_color=INK,
            cursor_color=PINK,
        )
        self.entry.bind(on_text_validate=lambda *_: self.send_message())
        root.add_widget(self.entry)

        send = Button(
            text="SEND",
            size_hint=(None, None),
            size=(dp(112), dp(46)),
            pos_hint={"center_x": .5},
            background_normal="",
            background_color=PINK,
            color=(1, 1, 1, 1),
        )
        send.bind(on_release=lambda *_: self.send_message())
        root.add_widget(send)

        # Voice capture is deliberately not faked. Android SpeechRecognizer
        # integration is a separate native bridge task; the UI reports this.
        self.voice_button = Button(
            text="MIC — voice setup pending",
            size_hint_y=None,
            height=dp(42),
            background_normal="",
            background_color=(0.86, 0.57, 0.70, 1),
            color=(1, 1, 1, 1),
        )
        self.voice_button.bind(on_release=lambda *_: self.set_status(
            "Voice input needs Android SpeechRecognizer integration."
        ))
        root.add_widget(self.voice_button)

        return root

    def set_status(self, message: str):
        self.status.text = message

    def send_message(self):
        message = self.entry.text.strip()
        if not message or self.busy:
            return
        self.entry.text = ""
        self.memory.add("user", message)
        self.reply.text = message
        self.set_status("MAAYA is thinking…")
        self.busy = True
        threading.Thread(
            target=self.call_ai,
            args=(message,),
            daemon=True,
        ).start()

    def call_ai(self, message: str):
        try:
            payload = json.dumps({
                "message": message,
                "history": self.memory.recent(),
            }).encode("utf-8")
            request = Request(
                API_URL,
                data=payload,
                headers={"Content-Type": "application/json; charset=utf-8"},
                method="POST",
            )
            with urlopen(request, timeout=45) as response:
                data = json.loads(response.read().decode("utf-8"))
            answer = str(data.get("reply", "")).strip()
            if not answer:
                raise ValueError("Backend returned an empty reply")
            self.memory.add("model", answer)
            Clock.schedule_once(lambda _dt: self.show_reply(answer), 0)
        except (HTTPError, URLError, TimeoutError, ValueError, OSError) as exc:
            message = f"AI connection error: {exc}"
            Clock.schedule_once(lambda _dt: self.show_reply(message, error=True), 0)

    def show_reply(self, message: str, error: bool = False):
        self.reply.text = message
        self.set_status("Connection issue" if error else "Ready to talk")
        self.busy = False


if __name__ == "__main__":
    MaayaApp().run()
