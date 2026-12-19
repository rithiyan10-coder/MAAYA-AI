"""Supabase cloud conversation + long-term memory sync.

Uses the public publishable key and per-install anonymous Auth sessions.
RLS on the existing MAAYA tables restricts every row to auth.uid().
"""
from __future__ import annotations

import json
import os
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


DEFAULT_SUPABASE_URL = "https://bhpadcnhafutosaiwyuv.supabase.co"
DEFAULT_PUBLISHABLE_KEY = "sb_publishable_Nr-Ota_-Ie-jt_7vnP20Qw_cf8s6dlw"


class CloudSyncError(RuntimeError):
    pass


class SupabaseCloudMemory:
    def __init__(self, storage_dir: str, project_url: str | None = None,
                 publishable_key: str | None = None, timeout: int = 15):
        os.makedirs(storage_dir, exist_ok=True)
        self.session_path = os.path.join(storage_dir, "supabase_session.json")
        self.state_path = os.path.join(storage_dir, "supabase_state.json")
        self.base_url = (project_url or os.environ.get("MAAYA_SUPABASE_URL")
                         or DEFAULT_SUPABASE_URL).rstrip("/")
        self.api_key = publishable_key or os.environ.get(
            "MAAYA_SUPABASE_PUBLISHABLE_KEY", DEFAULT_PUBLISHABLE_KEY
        )
        self.timeout = timeout
        self._session = self._read_json(self.session_path)
        self._state = self._read_json(self.state_path)
        self.user_id = (self._session or {}).get("user", {}).get("id")
        self._validated = False
        self.conversation_id = self._state.get("conversation_id")

    @staticmethod
    def _read_json(path):
        try:
            with open(path, "r", encoding="utf-8") as handle:
                return json.load(handle)
        except (OSError, ValueError, TypeError):
            return {}

    @staticmethod
    def _write_private_json(path, data):
        temp = path + ".tmp"
        with open(temp, "w", encoding="utf-8") as handle:
            json.dump(data, handle)
        try:
            os.chmod(temp, 0o600)
        except OSError:
            pass
        os.replace(temp, path)
        try:
            os.chmod(path, 0o600)
        except OSError:
            pass

    def _save_session(self):
        self._write_private_json(self.session_path, self._session)
        self.user_id = (self._session or {}).get("user", {}).get("id")

    def _save_state(self):
        self._write_private_json(self.state_path, self._state)

    def _raw_request(self, path, method="GET", body=None, token=None,
                     query=None, prefer=None):
        url = self.base_url + path
        if query:
            url += "?" + urlencode(query)
        headers = {
            "apikey": self.api_key,
            "Accept": "application/json",
        }
        if token:
            headers["Authorization"] = "Bearer " + token
        if body is not None:
            headers["Content-Type"] = "application/json; charset=utf-8"
        if prefer:
            headers["Prefer"] = prefer
        data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
        request = Request(url, data=data, headers=headers, method=method)
        try:
            with urlopen(request, timeout=self.timeout) as response:
                raw = response.read()
                if not raw:
                    return None
                return json.loads(raw.decode("utf-8"))
        except HTTPError as exc:
            detail = exc.read().decode("utf-8", errors="replace")[:500]
            raise CloudSyncError(f"Supabase HTTP {exc.code}: {detail}") from exc
        except (URLError, TimeoutError, OSError) as exc:
            raise CloudSyncError("Supabase is unreachable. Local memory remains available.") from exc
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            raise CloudSyncError("Supabase returned an invalid response.") from exc

    def ensure_session(self):
        if self._validated and self.user_id:
            return self.user_id
        if self._session.get("access_token") and self._session.get("refresh_token"):
            try:
                # Validate token with a tiny authenticated read before using it.
                self._raw_request("/auth/v1/user", token=self._session["access_token"])
                self.user_id = self._session.get("user", {}).get("id")
                if self.user_id:
                    self._validated = True
                    return self.user_id
            except CloudSyncError as exc:
                if "HTTP 401" not in str(exc) and "HTTP 403" not in str(exc):
                    raise
                refreshed = self._raw_request(
                    "/auth/v1/token", method="POST",
                    body={"refresh_token": self._session["refresh_token"]},
                    query={"grant_type": "refresh_token"},
                )
                if refreshed and refreshed.get("access_token"):
                    self._session = refreshed
                    self._save_session()
                    self._validated = True
                    return self.user_id

        # Anonymous Auth creates a real authenticated user; RLS still scopes rows
        # to auth.uid(). It is per-install until the user links a permanent identity.
        session = self._raw_request(
            "/auth/v1/signup", method="POST", body={"data": {}}
        )
        if not isinstance(session, dict) or not session.get("access_token"):
            raise CloudSyncError("Supabase did not create an anonymous session.")
        self._session = session
        self._save_session()
        self._validated = True
        if not self.user_id:
            raise CloudSyncError("Supabase session has no user ID.")
        return self.user_id

    def _rest(self, table, method="GET", body=None, query=None, prefer=None):
        self.ensure_session()
        try:
            return self._raw_request(
                "/rest/v1/" + table, method=method, body=body,
                token=self._session["access_token"], query=query, prefer=prefer,
            )
        except CloudSyncError as exc:
            if "HTTP 401" not in str(exc):
                raise
            # Access token expired during a long-running app session. Revalidate,
            # refresh the session if needed, then retry this one request once.
            self._validated = False
            self.ensure_session()
            return self._raw_request(
                "/rest/v1/" + table, method=method, body=body,
                token=self._session["access_token"], query=query, prefer=prefer,
            )

    def ensure_conversation(self):
        self.ensure_session()
        if self.conversation_id:
            return self.conversation_id
        rows = self._rest(
            "maaya_conversations", method="POST",
            body={"owner_id": self.user_id, "title": "MAAYA MARK.2"},
            prefer="return=representation",
        )
        if not rows or not rows[0].get("id"):
            raise CloudSyncError("Could not create a MAAYA cloud conversation.")
        self.conversation_id = rows[0]["id"]
        self._state["conversation_id"] = self.conversation_id
        self._save_state()
        return self.conversation_id

    def save_message(self, role: str, content: str):
        if role == "model":
            role = "assistant"
        if role not in ("user", "assistant", "system") or not content.strip():
            return
        conversation_id = self.ensure_conversation()
        self._rest(
            "maaya_messages", method="POST",
            body={
                "owner_id": self.user_id,
                "conversation_id": conversation_id,
                "role": role,
                "content": content.strip()[:12000],
            },
            prefer="return=minimal",
        )

    def recent_messages(self, limit: int = 12):
        self.ensure_conversation()
        rows = self._rest(
            "maaya_messages",
            query={
                "select": "role,content",
                "conversation_id": "eq." + self.conversation_id,
                "order": "created_at.desc",
                "limit": str(max(1, min(int(limit), 30))),
            },
        ) or []
        rows.reverse()
        return [
            {"role": "model" if row["role"] == "assistant" else row["role"],
             "text": row["content"]}
            for row in rows
        ]

    def save_memory(self, content: str, memory_type: str = "fact",
                    importance: int = 3, tags: list[str] | None = None,
                    source: str = "user_shared"):
        content = content.strip()
        if not content:
            raise ValueError("Memory content cannot be empty.")
        allowed = {"preference", "profile", "goal", "project", "relationship",
                   "event", "fact", "other"}
        if memory_type not in allowed:
            memory_type = "other"
        return self._rest(
            "maaya_memories", method="POST",
            body={
                "owner_id": self.ensure_session(),
                "memory_type": memory_type,
                "content": content[:4000],
                "importance": max(1, min(int(importance), 5)),
                "source": source if source in ("user_confirmed", "user_shared",
                                               "assistant_suggested") else "user_shared",
                "tags": (tags or [])[:20],
            },
            prefer="return=representation",
        )

    def list_memories(self, limit: int = 30):
        return self._rest(
            "maaya_memories",
            query={"select": "id,memory_type,content,importance,tags,is_pinned,updated_at",
                   "order": "importance.desc,updated_at.desc",
                   "limit": str(max(1, min(int(limit), 100)))},
        ) or []

    def delete_memory(self, memory_id: str):
        self._rest("maaya_memories", method="DELETE",
                   query={"id": "eq." + memory_id}, prefer="return=minimal")
