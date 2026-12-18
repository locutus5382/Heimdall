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
            (2000, "SURFACE_LAYER", "a.b", "fixture", 60, 120, 2000, 5000, 2500),
            (4000, "CLUSTERTUNE", "a.b", "ct", 30, None, None, 5000, 4500)])
        db.execute("DELETE FROM sessions")
        self.assertEqual(db.execute("SELECT COUNT(*) FROM frame_buckets").fetchone(), (0,))

    def test_collection_removal_is_atomic_and_completed_only(self):
        source = (SOURCE / "RunCollection.kt").read_text()
        condition = re.search(r'val condition = "([^"]+)"', source)[1]
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.execute("PRAGMA foreign_keys=ON")
        db.execute("CREATE TABLE sessions(id INTEGER PRIMARY KEY,started_at_ms INTEGER,status TEXT,ended_at_ms INTEGER)")
        db.execute("CREATE TABLE samples(session_id INTEGER REFERENCES sessions(id))")
        db.execute(statement("HeimdallDatabase.kt","CREATE TABLE IF NOT EXISTS frame_buckets"))
        db.executemany("INSERT INTO sessions VALUES (?,?,?,?)", [
            (1,100,"COMPLETED",500),(2,200,"RECORDING",None),(3,300,"COMPLETED",None)])
        db.execute("INSERT INTO samples VALUES(1)")
        db.execute("INSERT INTO frame_buckets VALUES(1,10,'CLUSTERTUNE','a.b','ct',60,NULL,NULL)")
        db.commit()

        def delete(rows):
            with db:
                for keys in rows:
                    if not db.execute("SELECT id FROM sessions WHERE " + condition, keys).fetchone():
                        raise ValueError("unavailable")
                    db.execute("DELETE FROM samples WHERE session_id=?",keys[:1])
                    db.execute("DELETE FROM sessions WHERE " + condition,keys)
        for invalid in [(2,200),(3,300),(999,100),(1,999)]:
            with self.assertRaises(ValueError):
                delete([(1,100),invalid])
            self.assertEqual(db.execute("SELECT COUNT(*) FROM samples").fetchone(),(1,))
            self.assertEqual(db.execute("SELECT COUNT(*) FROM frame_buckets").fetchone(),(1,))
        delete([(1,100)])
        self.assertEqual(db.execute("SELECT COUNT(*) FROM frame_buckets").fetchone(),(0,))
        self.assertEqual(db.execute("SELECT id FROM sessions ORDER BY id").fetchall(),[(2,),(3,)])

    def test_run_filters_do_not_duplicate_runs_or_show_open_rows(self):
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.execute("CREATE TABLE sessions(id INTEGER PRIMARY KEY,started_at_ms,ended_at_ms,sample_count,end_reason,sample_interval_ms,status)")
        db.execute("CREATE TABLE duko_session_contexts(session_id PRIMARY KEY,game,emulator,performance_mode,graphics_driver,tuning_tool)")
        db.execute("INSERT INTO duko_session_contexts VALUES(1,'Test','Eden','Quiet','TurnipZ','Stock')")
        db.executemany("INSERT INTO sessions VALUES(?,10,10000,10,'COMPLETED',1000,?)",[(1,"COMPLETED"),(2,"COMPLETED"),(3,"RECORDING")])
        db.execute(statement("HeimdallDatabase.kt","CREATE TABLE IF NOT EXISTS frame_buckets"))
        db.executemany("INSERT INTO frame_buckets VALUES(1,?,'CLUSTERTUNE','a.b','ct',60,NULL,NULL)",[(2000,),(4000,)])
        query = statement("SessionArchive.kt","SELECT s.id, s.started_at_ms").replace("$count","100")
        rows = db.execute(query).fetchall()
        self.assertEqual([(r[0],r[8],r[9]) for r in rows],[(2,None,0),(1,"Quiet",1)])
