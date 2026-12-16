"""Check the real review SQL using the text bindings used by Android rawQuery."""
from pathlib import Path
import re
import sqlite3
import unittest


class GameplayQueryTest(unittest.TestCase):
    def test_windows_and_source_isolation(self):
        directory = Path(__file__).resolve().parents[1] / "app/src/main/java/com/locutus5382/heimdall/recording"
        schema = (directory / "HeimdallDatabase.kt").read_text()
        reader = (directory / "GameplayReader.kt").read_text()
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        for sql in re.findall(r'"""(.*?)"""', schema, re.S):
            if re.search(r'CREATE TABLE (?:IF NOT EXISTS )?(?:sessions|samples|frame_buckets)\s*\(', sql):
                db.execute(sql)
        db.execute("CREATE INDEX samples_session_elapsed_idx ON samples(session_id,elapsed_ms,id)")
        db.executemany("INSERT INTO frame_buckets VALUES(1,?,'SURFACE_LAYER',?,'display',60,120,2000)",
                       [(2000, 'game'), (3000, 'game'), (5000, 'util'), (7000, 'game'), (9000, 'game')])
        db.execute("INSERT INTO samples(session_id,elapsed_ms,time_ms) VALUES(1,3000,0)")
        where, sources, spans, samples = re.findall(r'"""(.*?)"""', reader, re.S)
        args = ('1', '1000', '7000', 'SURFACE_LAYER', '1000')
        self.assertEqual(db.execute(sources.replace('$filter', where), args).fetchall(),
                         [('game', 'display'), ('util', 'display')])
        self.assertEqual(db.execute(spans.replace('$filter', where), args + ('game', 'display')).fetchall(),
                         [(3000, 2000, 120), (7000, 2000, 120)])
        self.assertEqual(len(db.execute(samples, args[:3]).fetchall()), 1)
