#!/usr/bin/env python3
"""Upload a vetted local music pack to the public Supabase Storage bucket.

Required manifest columns: filename,title,artist,license,source_url
Audio files are uploaded to the bucket root; the manifest is stored under metadata/.
"""
import argparse
import csv
import mimetypes
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

PROJECT_URL = "https://czapaetcunoiqjeoiobl.supabase.co"
BUCKET = "music"
MAX_TRACKS = 50
MAX_TOTAL_BYTES = 300 * 1024 * 1024
MAX_FILE_BYTES = 25 * 1024 * 1024
ALLOWED = {".mp3", ".m4a", ".flac", ".ogg", ".wav"}
REQUIRED_COLUMNS = {"filename", "title", "artist", "license", "source_url"}

def request(url, data=None, headers=None, method=None, retries=3):
    req = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(req, timeout=90) as response:
                return response.status, response.read()
        except urllib.error.HTTPError as exc:
            body = exc.read()
            if exc.code in (409, 400) and b"already exists" in body.lower():
                return exc.code, body
            if exc.code not in (429, 500, 502, 503, 504) or attempt == retries - 1:
                raise RuntimeError(f"HTTP {exc.code}: {body[:500].decode('utf-8', 'replace')}")
        except (urllib.error.URLError, TimeoutError) as exc:
            if attempt == retries - 1:
                raise RuntimeError(f"Network error: {exc}")
        time.sleep(2 ** attempt)
    raise RuntimeError("Request failed after retries")

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--directory", default="music-test-pack")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    root = Path(args.directory)
    if not root.is_dir():
        raise RuntimeError(f"Folder not found: {root}")

    manifest_path = root / "manifest.csv"
    if not manifest_path.is_file():
        raise RuntimeError("manifest.csv is required to preserve title, artist and license/source attribution")

    with manifest_path.open("r", encoding="utf-8-sig", newline="") as handle:
        reader = csv.DictReader(handle)
        columns = set(reader.fieldnames or [])
        if not REQUIRED_COLUMNS.issubset(columns):
            raise RuntimeError("manifest.csv must contain: " + ", ".join(sorted(REQUIRED_COLUMNS)))
        rows = list(reader)

    tracks = sorted(p for p in root.iterdir() if p.is_file() and p.suffix.lower() in ALLOWED)
    if not tracks:
        raise RuntimeError("No supported audio files found")
    if len(tracks) > MAX_TRACKS:
        raise RuntimeError(f"Limit is {MAX_TRACKS} tracks per run; found {len(tracks)}")
    if len(rows) != len(tracks):
        raise RuntimeError(f"Manifest has {len(rows)} rows but folder has {len(tracks)} audio files")

    by_name = {}
    for row in rows:
        filename = (row.get("filename") or "").strip()
        if not filename or filename in by_name:
            raise RuntimeError("Manifest contains an empty or duplicate filename")
        if not all((row.get(k) or "").strip() for k in ("title", "artist", "license", "source_url")):
            raise RuntimeError(f"Missing attribution fields for {filename}")
        by_name[filename] = row

    total = sum(p.stat().st_size for p in tracks)
    if total > MAX_TOTAL_BYTES:
        raise RuntimeError(f"Pack is {total / 1024 / 1024:.1f} MiB; safety cap is 300 MiB")
    for path in tracks:
        if path.name not in by_name:
            raise RuntimeError(f"No manifest row for {path.name}")
        if path.stat().st_size <= 0 or path.stat().st_size > MAX_FILE_BYTES:
            raise RuntimeError(f"Invalid size for {path.name}; maximum is 25 MiB per track")

    print(f"Validated {len(tracks)} tracks; total {total / 1024 / 1024:.1f} MiB.")
    for path in tracks:
        row = by_name[path.name]
        print(f"- {path.name} | {row['artist']} — {row['title']} | {path.stat().st_size / 1024 / 1024:.2f} MiB | {row['license']}")
    if args.dry_run:
        print("DRY RUN: no files uploaded.")
        return

    key = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "")
    if not key:
        raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY secret is missing")

    common_headers = {
        "apikey": key,
        "Authorization": f"Bearer {key}",
    }
    uploaded = 0
    skipped = 0
    for path in tracks:
        encoded = urllib.parse.quote(path.name, safe="")
        url = f"{PROJECT_URL}/storage/v1/object/{BUCKET}/{encoded}"
        content_type = mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        headers = dict(common_headers)
        headers["Content-Type"] = content_type
        headers["x-upsert"] = "false"
        status, _ = request(url, data=path.read_bytes(), headers=headers, method="POST")
        if status in (400, 409):
            print(f"Already exists, skipped: {path.name}")
            skipped += 1
        else:
            print(f"Uploaded: {path.name}")
            uploaded += 1

    metadata_url = f"{PROJECT_URL}/storage/v1/object/{BUCKET}/metadata/manifest.csv"
    metadata_headers = dict(common_headers)
    metadata_headers["Content-Type"] = "text/csv; charset=utf-8"
    metadata_headers["x-upsert"] = "true"
    status, _ = request(metadata_url, data=manifest_path.read_bytes(), headers=metadata_headers, method="POST")
    print(f"Manifest stored (HTTP {status}).")
    print(f"Finished: {uploaded} uploaded, {skipped} already present.")

if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        sys.exit(1)
