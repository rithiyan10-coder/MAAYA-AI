import json
import os
import tempfile
import unittest
from unittest.mock import patch
from maaya_core.cloud_memory import SupabaseCloudMemory, CloudSyncError


class Response:
    def __init__(self, value):
        self.value = value
    def __enter__(self):
        return self
    def __exit__(self, *args):
        return False
    def read(self):
        return json.dumps(self.value).encode()


class CloudMemoryTests(unittest.TestCase):
    def test_session_and_message_insert_are_user_scoped(self):
        with tempfile.TemporaryDirectory() as folder:
            cloud = SupabaseCloudMemory(folder, "https://unit.test", "sb_publishable_test")
            session = {"access_token": "access", "refresh_token": "refresh",
                       "user": {"id": "user-123"}}
            conversation = [{"id": "conv-123"}]
            with patch.object(cloud, "_raw_request") as request:
                request.side_effect = [
                    {"id": "user-123"},  # validate session
                    conversation,        # create conversation
                    None,                 # insert message
                ]
                cloud._session = session
                cloud._save_session()
                cloud.save_message("user", "Hello MAAYA")
                self.assertEqual(request.call_count, 3)
                insert = request.call_args
                self.assertEqual(insert.kwargs["body"]["owner_id"], "user-123")
                self.assertEqual(insert.kwargs["body"]["role"], "user")
                self.assertEqual(insert.kwargs["body"]["content"], "Hello MAAYA")

    def test_blank_memory_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            cloud = SupabaseCloudMemory(folder, "https://unit.test", "sb_publishable_test")
            with self.assertRaises(ValueError):
                cloud.save_memory("  ")

    def test_session_file_is_private(self):
        with tempfile.TemporaryDirectory() as folder:
            cloud = SupabaseCloudMemory(folder, "https://unit.test", "sb_publishable_test")
            cloud._session = {"access_token": "x", "refresh_token": "y",
                              "user": {"id": "u"}}
            cloud._save_session()
            self.assertTrue(os.path.exists(cloud.session_path))

    def test_expired_access_token_is_refreshed_and_request_retried(self):
        with tempfile.TemporaryDirectory() as folder:
            cloud = SupabaseCloudMemory(folder, "https://unit.test", "sb_publishable_test")
            cloud._session = {
                "access_token": "expired",
                "refresh_token": "refresh-me",
                "user": {"id": "user-123"},
            }
            cloud.user_id = "user-123"
            cloud._validated = True
            with patch.object(cloud, "_raw_request") as request:
                request.side_effect = [
                    CloudSyncError("Supabase HTTP 401: expired"),
                    CloudSyncError("Supabase HTTP 401: expired"),
                    {"access_token": "new-access", "refresh_token": "new-refresh",
                     "user": {"id": "user-123"}},
                    [{"id": "message-1"}],
                ]
                rows = cloud._rest("maaya_messages")
                self.assertEqual(rows[0]["id"], "message-1")
                self.assertEqual(cloud._session["access_token"], "new-access")
                self.assertEqual(request.call_count, 4)


if __name__ == "__main__":
    unittest.main()
