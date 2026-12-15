"""Exercise the actual Android frame SQL in a host SQLite database."""
from pathlib import Path
import re
import sqlite3
import unittest

SOURCE = Path(__file__).resolve().parents[1] / "app/src/main/java/com/locutus5382/heimdall/recording"


def statement(file, prefix):
    text = (SOURCE / file).read_text()
    return re.search(r'"""\s*(' + re.escape(prefix) + r'.*?)"""', text, re.S)[1]


class FrameStorageTest(unittest.TestCase):
    def test_round_trip(self):
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.execute("PRAGMA foreign_keys=ON")
        db.execute("CREATE TABLE sessions(id INTEGER PRIMARY KEY,started_elapsed_ms INTEGER,status TEXT,started_at_ms INTEGER,ended_at_ms INTEGER)")
        db.execute("INSERT INTO sessions VALUES (1,500,'RECORDING',9000,NULL)")
        ddl = statement("HeimdallDatabase.kt", "CREATE TABLE IF NOT EXISTS frame_buckets")
        db.execute(ddl)
        db.execute(ddl)
        insert = statement("FrameMonitor.kt", "INSERT INTO frame_buckets")
        history = statement("FrameMonitor.kt", "SELECT f.elapsed_ms")
        db.execute(insert, (2500, "SURFACE_LAYER", "a.b", "fixture", 60, 120, 2000, 1))
        db.execute(insert, (4500, "CLUSTERTUNE", "a.b", "ct", 30, None, None, 1))
        db.execute("UPDATE sessions SET status='COMPLETED', ended_at_ms=14000")
        db.execute(insert, (6500, "CLUSTERTUNE", "a.b", "ct", 90, None, None, 1))
        self.assertEqual(db.execute(history, (1,)).fetchall(), [
            (2000, "SURFACE_LAYER", "a.b", "fixture", 60, 120, 2000, 5000),
            (4000, "CLUSTERTUNE", "a.b", "ct", 30, None, None, 5000)])
        db.execute("DELETE FROM sessions")
        self.assertEqual(db.execute("SELECT COUNT(*) FROM frame_buckets").fetchone(), (0,))
