#!/usr/bin/env python3
"""Build out/ (the folder you host). Usage: python3 publish.py [apk] [--fingerprint HEX]"""
import argparse, hashlib, json, re, shutil, subprocess
from pathlib import Path

PKG = "eu.kanade.tachiyomi.animeextension.en.archiveorg"
p = argparse.ArgumentParser()
p.add_argument("apk", nargs="?", default="build/outputs/apk/release/archiveorg-release.apk")
p.add_argument("--fingerprint")
a = p.parse_args()

cfg = dict(l.split("=", 1) for l in Path("repo.properties").read_text().splitlines()
           if "=" in l and not l.startswith("#"))
base = cfg["REPO_BASE_URL"].strip().rstrip("/")

fp = a.fingerprint
if not fp:
    out = subprocess.check_output(["apksigner", "verify", "--print-certs", a.apk], text=True)
    fp = re.search(r"SHA-256 digest: ([0-9a-f]{64})", out).group(1)

gradle = Path("build.gradle.kts").read_text()
code = int(re.search(r"versionCode = (\d+)", gradle).group(1))
version = re.search(r'versionName = "([^"]+)"', gradle).group(1)

def source(name, base_url):
    digest = hashlib.md5(f"{name.lower()}/en/1".encode()).digest()[:8]
    sid = int.from_bytes(digest, "big") & (2**63 - 1)
    return {"name": name, "lang": "en", "id": str(sid), "baseUrl": base_url}

apk_name = f"aniyomi-en.archiveorg-v{version}.apk"

Path("out/apk").mkdir(parents=True, exist_ok=True)
shutil.copy(a.apk, f"out/apk/{apk_name}")
index = [{"name": "Aniyomi: Internet Archive", "pkg": PKG, "apk": apk_name, "lang": "en",
          "code": code, "version": version, "nsfw": 0, "torrent": 1,
          "sources": [source("Internet Archive", "https://archive.org"),
                      source("Blender Open Movies", "https://webtorrent.io")]}]
Path("out/index.min.json").write_text(json.dumps(index, separators=(",", ":")))
Path("out/repo.json").write_text(json.dumps({"meta": {
    "name": cfg["REPO_NAME"].strip(), "website": base, "signingKeyFingerprint": fp}}, indent=2))
print("Wrote out/ for", base)
