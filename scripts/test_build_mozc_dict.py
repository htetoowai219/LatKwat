#!/usr/bin/env python3
"""Unit tests for scripts/build_mozc_dict.py."""

from __future__ import annotations

import gzip
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
import unittest

import sys

SCRIPTS_DIR = Path(__file__).resolve().parent
if str(SCRIPTS_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPTS_DIR))

import build_mozc_dict as builder  # noqa: E402


class BuildMozcDictTest(unittest.TestCase):

    def test_parses_deduplicates_filters_and_emits_compact_sqlite(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            input_dir = root / "mozc"
            output_dir = root / "out"
            input_dir.mkdir()

            # Fixture Mozc TSV files (reading, lid, rid, cost, surface)
            (input_dir / "dictionary00.txt").write_text(
                "\n".join(
                    [
                        "# comment line",
                        "",
                        "にほんご\t1\t1\t3200\t日本語",
                        "にほんご\t1\t1\t2800\t日本語",  # duplicate lower cost
                        "にほんご\t1\t1\t4100\tニホンゴ",
                        "にほんご\t1\t1\t1000\tにほんご",  # identity kana (filtered by default)
                        "にほん\t1\t1\t2500\t日本",
                        "にほん\t1\t1\t5000\t二本",
                        "にほん\t1\t1\t9900\t稀語",  # pruned by default max-cost=9500
                        "malformed_line_only_two\tcol",
                        "badcost\t1\t1\tnot_an_int\t無効",
                    ]
                ),
                encoding="utf-8",
            )
            (input_dir / "dictionary01.txt").write_text(
                "\n".join(
                    [
                        "きょう\t1\t1\t2100\t今日",
                        "きょう\t1\t1\t3100\t京",
                        "きょう\t1\t1\t4100\t強",
                        "きょう\t1\t1\t5100\t教",
                        "あいうえおかきくけこさしすせそたちつてとなにぬねのは\t1\t1\t1200\t長すぎ",
                    ]
                ),
                encoding="utf-8",
            )

            exit_code = builder.main(
                [
                    "--input-dir",
                    str(input_dir),
                    "--output-dir",
                    str(output_dir),
                    "--max-cost",
                    "9500",
                    "--max-per-reading",
                    "3",
                    "--max-reading-len",
                    "24",
                    "--keep-db",
                ]
            )
            self.assertEqual(exit_code, 0)

            db_path = output_dir / "ja_kanji.db"
            gz_path = output_dir / "ja_kanji_v1.db.gz"
            manifest_path = output_dir / "ja_kanji_v1.manifest.json"
            self.assertTrue(db_path.is_file())
            self.assertTrue(gz_path.is_file())
            self.assertTrue(manifest_path.is_file())

            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            self.assertEqual(manifest["version"], 1)
            self.assertEqual(manifest["schemaVersion"], 1)
            self.assertEqual(manifest["fileName"], "ja_kanji_v1.db.gz")
            self.assertEqual(manifest["entryCount"], 7)

            db_bytes = db_path.read_bytes()
            gz_bytes = gz_path.read_bytes()
            self.assertEqual(manifest["uncompressedBytes"], len(db_bytes))
            self.assertEqual(manifest["compressedBytes"], len(gz_bytes))
            self.assertEqual(manifest["dbSha256"], hashlib.sha256(db_bytes).hexdigest())
            self.assertEqual(manifest["gzSha256"], hashlib.sha256(gz_bytes).hexdigest())
            self.assertEqual(gzip.decompress(gz_bytes), db_bytes)

            conn = sqlite3.connect(str(db_path))
            try:
                # Verify WITHOUT ROWID schema
                ddl = conn.execute(
                    "SELECT sql FROM sqlite_master WHERE type='table' AND name='entries';"
                ).fetchone()[0]
                self.assertIn("WITHOUT ROWID", ddl.upper())

                nihongo_rows = conn.execute(
                    "SELECT surface, cost FROM entries WHERE reading = ? ORDER BY cost ASC;",
                    ("にほんご",),
                ).fetchall()
                self.assertEqual(nihongo_rows, [("日本語", 2800), ("ニホンゴ", 4100)])

                nihon_rows = conn.execute(
                    "SELECT surface FROM entries WHERE reading = ? ORDER BY cost ASC;",
                    ("にほん",),
                ).fetchall()
                self.assertEqual(nihon_rows, [("日本",), ("二本",)])

                kyo_rows = conn.execute(
                    "SELECT surface FROM entries WHERE reading = ? ORDER BY cost ASC;",
                    ("きょう",),
                ).fetchall()
                self.assertEqual(kyo_rows, [("今日",), ("京",), ("強",)])

                meta = dict(conn.execute("SELECT key, value FROM dict_meta;").fetchall())
                self.assertEqual(meta["schema_version"], "1")
                self.assertEqual(meta["source"], "mozc")
                self.assertEqual(meta["entry_count"], "7")
                self.assertEqual(meta["max_cost"], "9500")
                self.assertEqual(meta["max_per_reading"], "3")
                self.assertTrue(meta["built_at_utc"].endswith("Z"))
            finally:
                conn.close()

    def test_include_identity_kana_and_no_keep_db(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            tsv = root / "custom.txt"
            out = root / "out"
            tsv.write_text("さくら\t1\t1\t2000\tさくら\nさくら\t1\t1\t1800\t桜\n", encoding="utf-8")

            builder.main(
                [
                    "--inputs",
                    str(tsv),
                    "--output-dir",
                    str(out),
                    "--include-identity-kana",
                    "--max-cost",
                    "0",
                    "--max-per-reading",
                    "0",
                    "--version",
                    "2",
                ]
            )

            self.assertFalse((out / "ja_kanji.db").exists())
            gz_path = out / "ja_kanji_v2.db.gz"
            manifest = json.loads((out / "ja_kanji_v2.manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(manifest["version"], 2)
            self.assertEqual(manifest["entryCount"], 2)

            extracted = out / "extracted.db"
            extracted.write_bytes(gzip.decompress(gz_path.read_bytes()))
            conn = sqlite3.connect(str(extracted))
            try:
                rows = conn.execute(
                    "SELECT surface FROM entries WHERE reading = 'さくら' ORDER BY cost ASC;"
                ).fetchall()
                self.assertEqual(rows, [("桜",), ("さくら",)])
            finally:
                conn.close()


if __name__ == "__main__":
    unittest.main()
