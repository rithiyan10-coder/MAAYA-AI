"""Cloudflare Worker client; no credentials are stored in the app."""
from __future__ import annotations
import json
import os
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


DEFAULT_API_URL = "https://maaya-ai-api.maaya-ai.workers.dev/chat"


class AIEngineError(RuntimeError):
    pass


class AIEngine:
    def __init__(self, api_url: str | None = None, timeout: int = 60):
        self.api_url = (api_url or os.environ.get("MAAYA_API_URL") or DEFAULT_API_URL).strip()
        self.timeout = timeout

    def ask(self, message: str, history: list[dict[str, str]]) -> str:
        prompt = message.strip()
        if not prompt:
            raise AIEngineError("Please say something first.")
        # Match the existing Kotlin Worker contract exactly: role=user/model, text=...
        payload = json.dumps(
            {"message": prompt, "history": history[-12:]},
            ensure_ascii=False,
        ).encode("utf-8")
        request = Request(
            self.api_url,
            data=payload,
            headers={"Content-Type": "application/json; charset=utf-8"},
            method="POST",
        )
        try:
            with urlopen(request, timeout=self.timeout) as response:
                raw = response.read().decode("utf-8")
                data = json.loads(raw)
        except HTTPError as exc:
            detail = exc.read().decode("utf-8", errors="replace")[:300]
            raise AIEngineError(f"AI server returned HTTP {exc.code}: {detail}") from exc
        except (URLError, TimeoutError, OSError) as exc:
            raise AIEngineError("Could not reach MAAYA AI. Check internet and Worker status.") from exc
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            raise AIEngineError("MAAYA received an invalid response from the AI server.") from exc

        reply = data.get("reply") if isinstance(data, dict) else None
        if not isinstance(reply, str) or not reply.strip():
            raise AIEngineError("The AI server returned an empty reply.")
        return reply.strip()
