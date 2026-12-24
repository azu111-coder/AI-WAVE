#!/usr/bin/env python3
"""Find, license-check, download and optionally upload a small music test pack from Wikimedia Commons."""
import argparse, csv, html, json, mimetypes, os, re, sys, time, urllib.error, urllib.parse, urllib.request
from pathlib import Path

API = "https://commons.wikimedia.org/w/api.php"
PROJECT_URL = "https://czapaetcunoiqjeoiobl.supabase.co"
BUCKET = "music"
MAX_TRACKS = 50
MAX_TOTAL = 300 * 1024 * 1024
MAX_FILE = 25 * 1024 * 1024
ALLOWED_EXT = {".ogg", ".mp3", ".flac", ".wav", ".m4a"}
# Exact allow-list: exclude NC and ND licenses. CC BY / BY-SA permit redistribution,
# and CC0/Public Domain are also acceptable. Attribution is retained in the manifest.
ALLOWED_LICENSES = {
    "CC BY 4.0", "CC BY-SA 4.0", "CC0 1.0", "Public domain",
    "CC BY 3.0", "CC BY-SA 3.0", "CC0"
}
QUERIES = [
    "ambient music",
    "electronic music",
    "instrumental music",
    "rock music",
    "jazz music",
    "classical music",
    "experimental music",
    "synth music",
]
UA = "iWayMusicTestPack/1.0 (licensed music test upload; contact via Wikimedia Commons)"

def http(url, data=None, headers=None, method=None, retries=8):
    req = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    for n in range(retries):
        try:
            with urllib.request.urlopen(req, timeout=90) as r:
                return r.status, r.read()
        except urllib.error.HTTPError as e:
            body = e.read()
            if e.code not in (429, 500, 502, 503, 504) or n == retries - 1:
                raise RuntimeError(f"HTTP {e.code}: {body[:300].decode('utf-8','replace')}")
            retry_after = e.headers.get("Retry-After")
            delay = min(90, int(retry_after)) if retry_after and retry_after.isdigit() else min(90, 5 * (2 ** n))
            print(f"Temporary HTTP {e.code}; retrying in {delay}s ({n+1}/{retries-1})...", flush=True)
            time.sleep(delay)
            continue
        except (urllib.error.URLError, TimeoutError) as e:
            if n == retries - 1: raise RuntimeError(f"Network error: {e}")
            delay = min(90, 5 * (2 ** n))
            print(f"Temporary network error; retrying in {delay}s...", flush=True)
            time.sleep(delay)
            continue
    raise RuntimeError("Request retries exhausted")

def api(params):
    q = urllib.parse.urlencode({"format":"json", "formatversion":2, **params})
    _, raw = http(API + "?" + q, headers={"User-Agent":UA})
    return json.loads(raw)

def plain(value):
    if not value: return ""
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]*>", "", str(value)))).strip()

def discover():
    found = {}
    for query in QUERIES:
        data = api({
            "action":"query", "generator":"search", "gsrsearch":query,
            "gsrnamespace":6, "gsrlimit":50,
            "prop":"imageinfo|categories", "iiprop":"url|size|extmetadata",
            "cllimit":50
        })
        pages = data.get("query", {}).get("pages", [])
        for page in pages:
            title = page.get("title","")
            ext = Path(title).suffix.lower()
            if ext not in ALLOWED_EXT or title in found: continue
            cats = [c.get("title","") for c in page.get("categories",[])]
            if any("License review needed" in c for c in cats): continue
            infos = page.get("imageinfo") or []
            if not infos: continue
            info = infos[0]
            size = int(info.get("size",0))
            if size <= 100_000 or size > MAX_FILE: continue
            meta = info.get("extmetadata",{})
            license_name = plain((meta.get("LicenseShortName") or {}).get("value"))
            if license_name not in ALLOWED_LICENSES: continue
            file_url = info.get("url")
            if not file_url or not file_url.startswith("https://"): continue
            artist = plain((meta.get("Artist") or {}).get("value")) or "Unknown author"
            desc = plain((meta.get("ImageDescription") or {}).get("value"))
            title_text = title.split(":",1)[-1]
            title_text = re.sub(r"\.(ogg|mp3|flac|wav|m4a)$","",title_text,flags=re.I)
            page_url = "https://commons.wikimedia.org/wiki/" + urllib.parse.quote(title.replace(" ","_"), safe=":_()'!,.-")
            found[title] = {
                "filename": re.sub(r"[^A-Za-z0-9._-]+","_",title_text).strip("_") + ext,
                "title": title_text, "artist": artist, "license": license_name,
                "source_url": page_url, "download_url": file_url, "size": size,
                "description": desc
            }
            if len(found) >= MAX_TRACKS: return list(found.values())
        time.sleep(0.25)
    return list(found.values())

def main():
    p = argparse.ArgumentParser()
    p.add_argument("--dry-run", action="store_true")
    args = p.parse_args()
    tracks = discover()
    if len(tracks) < 10:
        raise RuntimeError(f"Only {len(tracks)} suitable tracks found. Stopping rather than uploading an undersized/unvetted pack.")
    tracks = tracks[:MAX_TRACKS]
    total = sum(t["size"] for t in tracks)
    if total > MAX_TOTAL:
        tracks.sort(key=lambda t:t["size"])
        chosen=[]; used=0
        for t in tracks:
            if used+t["size"] <= MAX_TOTAL:
                chosen.append(t); used += t["size"]
            if len(chosen)==MAX_TRACKS: break
        tracks, total = chosen, used
    print(f"Found {len(tracks)} Commons tracks with approved licenses; {total/1024/1024:.1f} MiB total.")
    for t in tracks:
        print(f"- {t['artist']} — {t['title']} | {t['license']} | {t['size']/1024/1024:.2f} MiB")
    if args.dry_run:
        print("DRY RUN: no downloads or uploads.")
        return

    root = Path("music-test-pack")
    root.mkdir(exist_ok=True)
    manifest = []
    downloaded=[]
    for i,t in enumerate(tracks,1):
        filename = t["filename"]
        path = root / filename
        if path.exists(): filename = f"{i:02d}_{filename}"; path = root / filename
        time.sleep(3)
        _, raw = http(t["download_url"], headers={"User-Agent":UA})
        if len(raw) != t["size"] or len(raw) > MAX_FILE:
            raise RuntimeError(f"Downloaded size mismatch/limit for {t['title']}")
        path.write_bytes(raw)
        t["filename"] = filename
        manifest.append({k:t[k] for k in ("filename","title","artist","license","source_url")})
        downloaded.append((path,t))
        print(f"Downloaded {i}/{len(tracks)}: {filename}")

    with (root/"manifest.csv").open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=["filename","title","artist","license","source_url"])
        writer.writeheader(); writer.writerows(manifest)

    key=os.environ.get("SUPABASE_SERVICE_ROLE_KEY","")
    if not key: raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY secret is missing")
    headers={"apikey":key,"Authorization":f"Bearer {key}","x-upsert":"false"}
    uploaded=0
    for path,t in downloaded:
        url=f"{PROJECT_URL}/storage/v1/object/{BUCKET}/"+urllib.parse.quote(path.name,safe="")
        h=dict(headers); h["Content-Type"]=mimetypes.guess_type(path.name)[0] or "application/octet-stream"
        try:
            status,_=http(url,data=path.read_bytes(),headers=h,method="POST")
            uploaded+=1
            print(f"Uploaded: {path.name}")
        except RuntimeError as e:
            if "HTTP 409" in str(e) or "already exists" in str(e).lower():
                print(f"Already exists, skipped: {path.name}")
            else: raise
    murl=f"{PROJECT_URL}/storage/v1/object/{BUCKET}/metadata/manifest.csv"
    mh=dict(headers); mh["Content-Type"]="text/csv; charset=utf-8"; mh["x-upsert"]="true"
    http(murl,data=(root/"manifest.csv").read_bytes(),headers=mh,method="POST")
    print(f"Done. Uploaded or verified {len(downloaded)} tracks; new uploads: {uploaded}. Attribution manifest stored.")

if __name__=="__main__":
    try: main()
    except Exception as e:
        print(f"ERROR: {e}",file=sys.stderr); sys.exit(1)
