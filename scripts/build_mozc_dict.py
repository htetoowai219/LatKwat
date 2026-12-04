#!/usr/bin/env python3
"""Compile Mozc TSV dictionaries (dictionary00.txt-09.txt) into a compact SQLite pack."""

from __future__ import annotations

import argparse
from collections import defaultdict
from datetime import datetime, timezone
import gzip
import hashlib
import json
from pathlib import Path
import sqlite3
import tempfile
from typing import Iterable, Sequence


DEFAULT_MAX_COST = 9500
DEFAULT_MAX_PER_READING = 12
DEFAULT_MAX_READING_LEN = 24
SCHEMA_VERSION = 1


def discover_input_files(
    input_dir: Path | None,
    inputs: Sequence[Path] | None,
) -> list[Path]:
    """Resolve and validate input Mozc TSV file paths in deterministic order."""
    files: list[Path] = []
    if input_dir is not None:
        if not input_dir.is_dir():
            raise FileNotFoundError(f"Input directory does not exist: {input_dir}")
        matched = sorted(p for p in input_dir.glob("dictionary*.txt") if p.is_file())
        files.extend(matched)
    if inputs:
        for path in inputs:
            if not path.is_file():
                raise FileNotFoundError(f"Input file does not exist: {path}")
            files.append(path)

    # Deduplicate preserving order
    unique: list[Path] = []
    seen: set[Path] = set()
    for path in files:
        resolved = path.resolve()
        if resolved not in seen:
            seen.add(resolved)
            unique.append(path)

    if not unique:
        raise ValueError("No Mozc dictionary TSV files found; provide --input-dir or --inputs.")
    return unique


def parse_mozc_lines(
    lines: Iterable[str],
    *,
    max_cost: int = DEFAULT_MAX_COST,
    max_reading_len: int = DEFAULT_MAX_READING_LEN,
    include_identity_kana: bool = False,
    best_costs: dict[tuple[str, str], int] | None = None,
) -> dict[tuple[str, str], int]:
    """Parse Mozc TSV rows and deduplicate (reading, surface) by minimum cost."""
    result = best_costs if best_costs is not None else {}
    for raw_line in lines:
        line = raw_line.rstrip("\r\n")
        if not line or line.lstrip().startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 5:
            continue

        reading = parts[0].strip()
        cost_raw = parts[3].strip()
        surface = parts[4].strip()
        if not reading or not surface:
            continue
        if max_reading_len > 0 and len(reading) > max_reading_len:
            continue
        if not include_identity_kana and surface == reading:
            continue

        try:
            cost = int(cost_raw)
        except ValueError:
            continue
        if max_cost > 0 and cost > max_cost:
            continue

        key = (reading, surface)
        prev = result.get(key)
        if prev is None or cost < prev:
            result[key] = cost

    return result


def prune_entries(
    best_costs: dict[tuple[str, str], int],
    *,
    max_per_reading: int = DEFAULT_MAX_PER_READING,
) -> list[tuple[str, int, str]]:
    """Group deduplicated entries by reading, cap per-reading count, and sort for clustered insert."""
    by_reading: dict[str, list[tuple[int, str]]] = defaultdict(list)
    for (reading, surface), cost in best_costs.items():
        by_reading[reading].append((cost, surface))

    rows: list[tuple[str, int, str]] = []
    for reading in sorted(by_reading):
        candidates = sorted(by_reading[reading], key=lambda item: (item[0], item[1]))
        if max_per_reading > 0:
            candidates = candidates[:max_per_reading]
        for cost, surface in candidates:
            rows.append((reading, cost, surface))
    return rows


def sha256_file(path: Path) -> str:
    """Compute lowercase hexadecimal SHA-256 digest for a file."""
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        while True:
            chunk = handle.read(65536)
            if not chunk:
                break
            digest.update(chunk)
    return digest.hexdigest()


def write_sqlite_dictionary(
    db_path: Path,
    rows: Sequence[tuple[str, int, str]],
    *,
    max_cost: int,
    max_per_reading: int,
    built_at_utc: str | None = None,
) -> None:
    """Create the compact WITHOUT ROWID SQLite dictionary database."""
    if db_path.exists():
        db_path.unlink()
    db_path.parent.mkdir(parents=True, exist_ok=True)

    timestamp = built_at_utc or datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    meta_rows = [
        ("schema_version", str(SCHEMA_VERSION)),
        ("source", "mozc"),
        ("entry_count", str(len(rows))),
        ("max_cost", str(max_cost)),
        ("max_per_reading", str(max_per_reading)),
        ("built_at_utc", timestamp),
    ]

    conn = sqlite3.connect(str(db_path))
    try:
        conn.execute("PRAGMA page_size = 4096;")
        conn.execute("PRAGMA journal_mode = DELETE;")
        conn.execute("PRAGMA synchronous = OFF;")
        conn.execute(
            """
            CREATE TABLE entries (
                reading TEXT NOT NULL,
                cost INTEGER NOT NULL,
                surface TEXT NOT NULL,
                PRIMARY KEY (reading, cost, surface)
            ) WITHOUT ROWID;
            """.strip()
        )
        conn.execute(
            """
            CREATE TABLE dict_meta (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            ) WITHOUT ROWID;
            """.strip()
        )
        conn.executemany(
            "INSERT INTO entries (reading, cost, surface) VALUES (?, ?, ?);",
            rows,
        )
        conn.executemany(
            "INSERT INTO dict_meta (key, value) VALUES (?, ?);",
            meta_rows,
        )
        conn.commit()
        conn.execute("VACUUM;")
    finally:
        conn.close()


def compress_gzip_file(source: Path, dest: Path) -> None:
    """Compress source into a deterministic gzip payload."""
    dest.parent.mkdir(parents=True, exist_ok=True)
    with source.open("rb") as src_handle, dest.open("wb") as raw_dest:
        with gzip.GzipFile(
            fileobj=raw_dest,
            mode="wb",
            compresslevel=9,
            mtime=0,
        ) as gz_handle:
            while True:
                chunk = src_handle.read(65536)
                if not chunk:
                    break
                gz_handle.write(chunk)


def build_dictionary(
    *,
    input_files: Sequence[Path],
    output_dir: Path,
    max_cost: int = DEFAULT_MAX_COST,
    max_per_reading: int = DEFAULT_MAX_PER_READING,
    max_reading_len: int = DEFAULT_MAX_READING_LEN,
    include_identity_kana: bool = False,
    version: int = 1,
    keep_db: bool = False,
    built_at_utc: str | None = None,
) -> dict[str, object]:
    """Compile Mozc TSV inputs into gzipped SQLite + JSON release manifest."""
    if version < 1:
        raise ValueError(f"version must be >= 1, got {version}")

    best_costs: dict[tuple[str, str], int] = {}
    for file_path in input_files:
        with file_path.open("r", encoding="utf-8") as handle:
            parse_mozc_lines(
                handle,
                max_cost=max_cost,
                max_reading_len=max_reading_len,
                include_identity_kana=include_identity_kana,
                best_costs=best_costs,
            )

    rows = prune_entries(best_costs, max_per_reading=max_per_reading)

    output_dir.mkdir(parents=True, exist_ok=True)
    gz_file_name = f"ja_kanji_v{version}.db.gz"
    gz_path = output_dir / gz_file_name
    manifest_path = output_dir / f"ja_kanji_v{version}.manifest.json"
    kept_db_path = output_dir / "ja_kanji.db"

    def emit_from_db(db_path: Path) -> dict[str, object]:
        write_sqlite_dictionary(
            db_path,
            rows,
            max_cost=max_cost,
            max_per_reading=max_per_reading,
            built_at_utc=built_at_utc,
        )
        compress_gzip_file(db_path, gz_path)
        uncompressed_bytes = db_path.stat().st_size
        compressed_bytes = gz_path.stat().st_size
        db_sha256 = sha256_file(db_path)
        gz_sha256 = sha256_file(gz_path)
        manifest: dict[str, object] = {
            "version": version,
            "schemaVersion": SCHEMA_VERSION,
            "entryCount": len(rows),
            "uncompressedBytes": uncompressed_bytes,
            "compressedBytes": compressed_bytes,
            "dbSha256": db_sha256,
            "gzSha256": gz_sha256,
            "fileName": gz_file_name,
        }
        manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        return manifest

    if keep_db:
        return emit_from_db(kept_db_path)

    with tempfile.TemporaryDirectory(dir=output_dir) as tmp_dir:
        tmp_db = Path(tmp_dir) / "ja_kanji.db"
        return emit_from_db(tmp_db)


def parse_args(argv: Sequence[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Compile Mozc TSV dictionaries into a compact SQLite pack for LatKwat."
    )
    parser.add_argument(
        "--input-dir",
        type=Path,
        default=None,
        help="Directory containing Mozc dictionary00.txt-dictionary09.txt files.",
    )
    parser.add_argument(
        "--inputs",
        type=Path,
        nargs="+",
        default=None,
        help="Explicit Mozc TSV file paths to compile.",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        required=True,
        help="Directory to write ja_kanji_v<N>.db.gz and ja_kanji_v<N>.manifest.json.",
    )
    parser.add_argument(
        "--max-cost",
        type=int,
        default=DEFAULT_MAX_COST,
        help=f"Maximum Mozc cost to keep (0 disables cutoff; default: {DEFAULT_MAX_COST}).",
    )
    parser.add_argument(
        "--max-per-reading",
        type=int,
        default=DEFAULT_MAX_PER_READING,
        help=f"Max surfaces kept per reading (0 = unlimited; default: {DEFAULT_MAX_PER_READING}).",
    )
    parser.add_argument(
        "--max-reading-len",
        type=int,
        default=DEFAULT_MAX_READING_LEN,
        help=f"Max reading character length (0 = unlimited; default: {DEFAULT_MAX_READING_LEN}).",
    )
    parser.add_argument(
        "--include-identity-kana",
        action="store_true",
        help="Include entries where surface == reading (omitted by default).",
    )
    parser.add_argument(
        "--version",
        type=int,
        default=1,
        help="Release artifact version suffix (default: 1).",
    )
    parser.add_argument(
        "--keep-db",
        action="store_true",
        help="Also retain uncompressed ja_kanji.db in --output-dir.",
    )
    return parser.parse_args(argv)


def main(argv: Sequence[str] | None = None) -> int:
    args = parse_args(argv)
    input_files = discover_input_files(args.input_dir, args.inputs)
    manifest = build_dictionary(
        input_files=input_files,
        output_dir=args.output_dir,
        max_cost=args.max_cost,
        max_per_reading=args.max_per_reading,
        max_reading_len=args.max_reading_len,
        include_identity_kana=args.include_identity_kana,
        version=args.version,
        keep_db=args.keep_db,
    )
    print(
        f"Built {manifest['fileName']} ({manifest['entryCount']} entries, "
        f"{manifest['compressedBytes']} bytes gz, sha256={manifest['dbSha256']})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
