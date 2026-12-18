"""Exercise the actual Android archive SELECT with a small SQLite fixture."""
import sqlite3
import unittest
from pathlib import Path


class ArchiveQueryTest(unittest.TestCase):
    def setUp(self):
        src = Path(__file__).resolve().parents[1] / "app/src/main/java/com/locutus5382/heimdall/recording/SessionArchive.kt"
        recent = src.read_text().split("suspend fun recent(", 1)[1]
        self.query = recent.split('"""', 2)[1].replace("$count", "?")
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.executescript("""
            CREATE TABLE sessions(id INTEGER PRIMARY KEY, started_at_ms, ended_at_ms,
                sample_count, end_reason, sample_interval_ms, status);
            CREATE TABLE duko_session_contexts(session_id INTEGER PRIMARY KEY, game, emulator, performance_mode, graphics_driver, tuning_tool);
            CREATE TABLE frame_buckets(session_id INTEGER);
            INSERT INTO frame_buckets VALUES(2);
            INSERT INTO sessions VALUES
                (1,0,500,2,'COMPLETED',500,'COMPLETED'),
                (2,1,1600,3,'INTERRUPTED',500,'COMPLETED'),
                (3,1,NULL,0,NULL,1000,'ACTIVE'),
                (4,1,NULL,0,NULL,1000,'COMPLETED');
            INSERT INTO duko_session_contexts VALUES(2, 'Test', 'Peanuts Native', 'Standard', 'Mesa Turnip', 'PULSE');
        """)

    def test_tagged_and_untagged_history(self):
        rows = self.db.execute(self.query, (20,)).fetchall()
        self.assertEqual([r[0] for r in rows], [2, 1])
        self.assertEqual(rows[0][4:], ("INTERRUPTED", 500, "Test", "Peanuts Native", "Standard", 1, "Mesa Turnip", "PULSE"))
        self.assertEqual(rows[1][6:], (None, None, None, 0, None, None))

    def test_newest_completed_first_and_limit_applied(self):
        self.assertEqual([r[0] for r in self.db.execute(self.query, (1,))], [2])
