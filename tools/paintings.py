#!/usr/bin/env python3
"""Finds and downloads public domain watercolours. See docs/paintings.md.

  tools/paintings.py search snow              lists candidates from both museums, without any images
  tools/paintings.py fetch met-12299 aic-16797   downloads originals into paintings-originals/

It asks slowly and one at a time, and stops when a museum refuses: a few hundred quick requests got us blocked before.
"""
import json
import pathlib
import subprocess
import sys
import time
import urllib.parse

ROOT = pathlib.Path(__file__).resolve().parent.parent
ORIGINALS = ROOT / "paintings-originals"
INDEX = ROOT / "src/main/resources/paintings/index.txt"
MET = "https://collectionapi.metmuseum.org/public/collection"
AIC = "https://api.artic.edu/api/v1/artworks"
MAX_BYTES = 20_000_000
MET_CANDIDATES = 25


def get(url, kind):
    time.sleep(1)
    file = ORIGINALS / ".download"
    result = subprocess.run(
        ["curl", "-sL", "--proto", "=https", "-m", "60", "--max-filesize", str(MAX_BYTES),
         "-A", "art-experiment/1.0", "-H", "AIC-User-Agent: art-experiment",
         "-o", str(file), "-w", "%{http_code} %{content_type}", url], capture_output=True, text=True)
    if not result.stdout.startswith("200 " + kind):
        sys.exit(f"Refused or failed ({result.stdout.strip()}): {url}\nWait a few minutes; don't work around it.")
    data = file.read_bytes()
    file.unlink()
    return data


def get_json(url):
    return json.loads(get(url, "application/json"))


def met(number):
    x = get_json(f"{MET}/v1/objects/{number}")
    return {"name": f"met-{number}", "title": x["title"], "artist": x["artistDisplayName"], "year": x["objectDate"],
            "free": x["isPublicDomain"], "image": urllib.parse.quote(x["primaryImage"], safe=":/%"),
            "about": x["medium"], "record": f"https://www.metmuseum.org/art/collection/search/{number}"}


AIC_FIELDS = "id,title,artist_title,date_display,is_public_domain,image_id,medium_display"


def aic(x):
    # 843 pixels is the width their documentation asks for; larger ones were refused.
    image = f"https://www.artic.edu/iiif/2/{x['image_id']}/full/843,/0/default.jpg" if x["image_id"] else ""
    return {"name": f"aic-{x['id']}", "title": x["title"], "artist": x["artist_title"], "year": x["date_display"],
            "free": x["is_public_domain"], "image": image, "about": x["medium_display"],
            "record": f"https://www.artic.edu/artworks/{x['id']}"}


def show(x):
    print(" | ".join(str(x[k] or "?").replace("\n", " ")[:90]
                     for k in ("name", "artist", "title", "year", "about", "record")), flush=True)


def search(word):
    known = INDEX.read_text(encoding="utf-8")
    query = urllib.parse.urlencode({
        "query[bool][must][0][term][is_public_domain]": "true",
        "query[bool][must][1][match][classification_titles]": "watercolor",
        "query[bool][must][2][match][title]": word, "fields": AIC_FIELDS, "limit": 40})
    for x in get_json(f"{AIC}/search?{query}")["data"]:
        if x["image_id"] and f"aic-{x['id']} " not in known:
            show(aic(x))
    query = urllib.parse.urlencode({"medium": "Watercolors", "hasImages": "true", "q": word, "limit": MET_CANDIDATES})
    for number in get_json(f"{MET}/v1.1/search?{query}")["objectIDs"] or []:
        if f"met-{number} " not in known:
            x = met(number)
            if x["free"] and x["image"]:
                show(x)


def fetch(names):
    for name in names:
        museum, number = name.split("-")
        x = met(int(number)) if museum == "met" else aic(
            get_json(f"{AIC}/{int(number)}?fields={AIC_FIELDS}")["data"])
        if not x["free"] or not x["image"]:
            print(f"Skipped {name}: not marked public domain, or no image")
            continue
        (ORIGINALS / f"{name}.jpg").write_bytes(get(x["image"], "image/jpeg"))
        show(x)


if __name__ == "__main__":
    if len(sys.argv) < 3 or sys.argv[1] not in ("search", "fetch"):
        sys.exit(__doc__)
    ORIGINALS.mkdir(exist_ok=True)
    search(" ".join(sys.argv[2:])) if sys.argv[1] == "search" else fetch(sys.argv[2:])
