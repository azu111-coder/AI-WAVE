#!/usr/bin/env python3
"""Find, verify, download and upload Creative Commons / public-domain audio from Internet Archive."""
import argparse, csv, html, json, mimetypes, os, re, sys, time, urllib.error, urllib.parse, urllib.request
from pathlib import Path

IA_SEARCH = "https://archive.org/advancedsearch.php"
IA_METADATA = "https://archive.org/metadata/"
PROJECT_URL = "https://czapaetcunoiqjeoiobl.supabase.co"
BUCKET = "music"
MAX_TRACKS = 50
MAX_TOTAL = 300 * 1024 * 1024
MAX_FILE = 25 * 1024 * 1024
ALLOWED_EXT = {".mp3", ".ogg", ".flac", ".wav", ".m4a"}
ALLOWED_LICENSES = {
    "http://creativecommons.org/licenses/by/4.0/",
    "https://creativecommons.org/licenses/by/4.0/",
    "http://creativecommons.org/licenses/by-sa/4.0/",
    "https://creativecommons.org/licenses/by-sa/4.0/",
    "http://creativecommons.org/licenses/by/3.0/",
    "https://creativecommons.org/licenses/by/3.0/",
    "http://creativecommons.org/licenses/by-sa/3.0/",
    "https://creativecommons.org/licenses/by-sa/3.0/",
    "http://creativecommons.org/publicdomain/zero/1.0/",
    "https://creativecommons.org/publicdomain/zero/1.0/",
}
UA = "iWayMusicTestPack/2.0 (licensed audio retrieval)"

def request(url, data=None, headers=None, method=None, retries=4):
    req = urllib.request.Request(url, data=data, headers={"User-Agent": UA, **(headers or {})}, method=method)
    for attempt in range(retries):
        try:
            with urllib.request.urlopen(req, timeout=120) as response:
                return response.status, response.read()
        except urllib.error.HTTPError as exc:
            body = exc.read(400)
            if exc.code not in (429, 500, 502, 503, 504) or attempt == retries - 1:
                raise RuntimeError(f"HTTP {exc.code} from {urllib.parse.urlparse(url).netloc}: {body[:180].decode('utf-8','replace')}")
            retry_after = exc.headers.get("Retry-After")
            delay = min(45, int(retry_after)) if retry_after and retry_after.isdigit() else 4 * (attempt + 1)
            print(f"Temporary HTTP {exc.code}; waiting {delay}s before retry {attempt+1}/{retries-1}", flush=True)
            time.sleep(delay)
        except (urllib.error.URLError, TimeoutError) as exc:
            if attempt == retries - 1:
                raise RuntimeError(f"Network error: {exc}")
            time.sleep(4 * (attempt + 1))
    raise RuntimeError("Request retries exhausted")

def clean(value):
    if isinstance(value, list):
        value = ", ".join(str(x) for x in value)
    return re.sub(r"\\s+", " ", html.unescape(re.sub(r"<[^>]*>", "", str(value or "")))).strip()

def search_items():
    # Search several pages. The search index's licenseurl field is often absent or stale,
    # so it is NOT used as a filter; the canonical item metadata is checked below.
    query = 'mediatype:audio AND (subject:music OR title:music)'
    docs = []
    for page in range(1, 5):
        params = urllib.parse.urlencode({
            "q": query, "fl[]": ["identifier", "title", "downloads"],
            "sort[]": "downloads desc", "rows": "250", "page": str(page), "output": "json"
        }, doseq=True)
        _, raw = request(IA_SEARCH + "?" + params)
        payload = json.loads(raw)
        batch = payload.get("response", {}).get("docs", [])
        docs.extend(batch)
        print(f"Internet Archive search page {page}: {len(batch)} candidates.", flush=True)
        if len(batch) < 250:
            break
    return docs

def discover():
    found = []
    seen = set()
    for doc in search_items():
        identifier = doc.get("identifier")
        if not identifier or identifier in seen:
            continue
        seen.add(identifier)
        _, raw = request(IA_METADATA + urllib.parse.quote(identifier, safe=""))
        item = json.loads(raw)
        meta = item.get("metadata", {})
        item_license = str(meta.get("licenseurl", "")).strip().lower()
        if item_license not in ALLOWED_LICENSES:
            continue
        creator = clean(meta.get("creator")) or "Unknown author"
        title = clean(meta.get("title")) or identifier
        # Reject obvious commercial recordings, covers, soundtracks and vinyl rips
        # even if an archive record carries a permissive license field.
        suspicious = ("ed sheeran", "xxxtentacion", "toby fox", "deltarune",
                      "urusei yatsura", "vinyl rip", "soundtrack",
                      "motion picture", "music box", "look at me", "cover")
        identity = (creator + " " + title).lower()
        if any(term in identity for term in suspicious):
            continue
        files = item.get("files", [])
        audio_files = []
        for entry in files:
            name = entry.get("name", "")
            ext = Path(name).suffix.lower()
            if ext not in ALLOWED_EXT or entry.get("source") != "original":
                continue
            if entry.get("private") == "true":
                continue
            try:
                size = int(entry.get("size", 0))
            except (TypeError, ValueError):
                continue
            if size < 100_000 or size > MAX_FILE:
                continue
            audio_files.append((0 if ext == ".mp3" else 1, size, name, ext))
        if not audio_files:
            continue
        audio_files.sort()
        _, size, original_name, ext = audio_files[0]
        safe_title = re.sub(r"[^A-Za-z0-9._-]+", "_", title).strip("_.")[:90] or identifier
        safe_creator = re.sub(r"[^A-Za-z0-9._-]+", "_", creator).strip("_.")[:40]
        filename = f"{safe_creator}_{safe_title}{ext}" if safe_creator else f"{safe_title}{ext}"
        filename = filename[:150]
        found.append({
            "identifier": identifier, "filename": filename, "archive_name": original_name,
            "title": title, "artist": creator, "license": item_license,
            "source_url": f"https://archive.org/details/{identifier}",
            "download_url": "https://archive.org/download/" + urllib.parse.quote(identifier, safe="") + "/" + urllib.parse.quote(original_name, safe="/"),
            "size": size
        })
        if len(found) >= MAX_TRACKS:
            break
        time.sleep(0.2)
    if sum(t["size"] for t in found) > MAX_TOTAL:
        chosen, used = [], 0
        for track in sorted(found, key=lambda x: x["size"]):
            if used + track["size"] <= MAX_TOTAL:
                chosen.append(track); used += track["size"]
            if len(chosen) == MAX_TRACKS:
                break
        found = chosen
    return found

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    tracks = discover()
    if len(tracks) < 10:
        raise RuntimeError(f"Only {len(tracks)} verified, downloadable tracks found; stopping safely.")
    total = sum(t["size"] for t in tracks)
    print(f"Verified {len(tracks)} tracks with approved licenses; {total/1024/1024:.1f} MiB total.", flush=True)
    for track in tracks:
        print(f"- {track['artist']} — {track['title']} | {track['license'].split('/')[-3]} | {track['size']/1024/1024:.2f} MiB")
    if args.dry_run:
        print("DRY RUN: no downloads or uploads.")
        return

    root = Path("music-test-pack")
    root.mkdir(exist_ok=True)
    manifest_rows, downloaded = [], []
    for index, track in enumerate(tracks, 1):
        path = root / track["filename"]
        if path.exists():
            path = root / f"{index:02d}_{track['filename']}"
        time.sleep(1.5)
        _, raw = request(track["download_url"])
        if len(raw) != track["size"] or len(raw) > MAX_FILE:
            raise RuntimeError(f"File size check failed for {track['title']}: expected {track['size']}, got {len(raw)}")
        path.write_bytes(raw)
        track["filename"] = path.name
        manifest_rows.append({k: track[k] for k in ("filename", "title", "artist", "license", "source_url")})
        downloaded.append((path, track))
        print(f"Downloaded {index}/{len(tracks)}: {path.name}", flush=True)

    manifest_path = root / "manifest.csv"
    with manifest_path.open("w", encoding="utf-8", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=["filename", "title", "artist", "license", "source_url"])
        writer.writeheader(); writer.writerows(manifest_rows)

    key = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "")
    if not key:
        raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY secret is missing")
    base_headers = {"apikey": key, "Authorization": f"Bearer {key}", "x-upsert": "false"}
    uploaded = 0
    for path, track in downloaded:
        url = f"{PROJECT_URL}/storage/v1/object/{BUCKET}/" + urllib.parse.quote(path.name, safe="")
        headers = dict(base_headers)
        headers["Content-Type"] = mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        try:
            request(url, data=path.read_bytes(), headers=headers, method="POST")
            uploaded += 1
            print(f"Uploaded: {path.name}", flush=True)
        except RuntimeError as exc:
            if "HTTP 409" in str(exc) or "already exists" in str(exc).lower():
                print(f"Already exists, skipped: {path.name}", flush=True)
            else:
                raise
    manifest_url = f"{PROJECT_URL}/storage/v1/object/{BUCKET}/metadata/manifest.csv"
    manifest_headers = dict(base_headers)
    manifest_headers["Content-Type"] = "text/csv; charset=utf-8"
    manifest_headers["x-upsert"] = "true"
    request(manifest_url, data=manifest_path.read_bytes(), headers=manifest_headers, method="POST")
    print(f"UPLOAD_COMPLETE: {len(downloaded)} verified tracks processed; {uploaded} newly uploaded. Manifest saved.", flush=True)

if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        print(f"ERROR: {error}", file=sys.stderr)
        sys.exit(1)
