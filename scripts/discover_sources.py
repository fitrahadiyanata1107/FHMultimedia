#!/usr/bin/env python3
"""
Weekly source health-check & open-source candidate discovery for FH Multimedia.
Uses Python standard library only (zero pip installs required).
Updates `sources_registry.json` with:
  1. Live HTTP status checks for integrated base URLs & mirrors.
  2. Open-source GitHub candidate repositories matching app categories (Komik, Anime/Video, Novel, IPTV).
Never modifies Kotlin source code directly.
"""

from __future__ import annotations

import datetime as dt
import json
import os
import re
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUTPUT_PATH = ROOT / "sources_registry.json"
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

INTEGRATED_ENDPOINTS = [
    # Komik (11)
    {"id": "komiku", "category": "comic", "name": "Komiku ID", "url": "https://komiku.org/"},
    {"id": "shinigami", "category": "comic", "name": "Shinigami ID", "url": "https://api.shinigami.io/v1/manga/list?type=project&page=1&page_size=1"},
    {"id": "weebcentral", "category": "comic", "name": "WeebCentral EN", "url": "https://weebcentral.com/"},
    {"id": "mangapill", "category": "comic", "name": "MangaPill EN", "url": "https://mangapill.com/"},
    {"id": "kitsu", "category": "comic", "name": "Kitsu", "url": "https://kitsu.io/api/edge/manga?page[limit]=1"},
    # Video / Anime / Drama / Movies
    {"id": "sankavollerei", "category": "video", "name": "SankaVollerei Hub", "url": "https://www.sankavollerei.web.id/anime/home"},
    {"id": "otakudesu", "category": "video", "name": "OtakuDesu", "url": "https://otakudesu.show/"},
    {"id": "samehadaku", "category": "video", "name": "Samehadaku", "url": "https://v1.samehadaku.si/"},
    {"id": "animeindo", "category": "video", "name": "AnimeIndo", "url": "https://anime-indo.lol/"},
    {"id": "animexin", "category": "video", "name": "AnimeXin", "url": "https://animexin.dev/"},
    {"id": "anoboy", "category": "video", "name": "AnoBoy", "url": "https://anoboy.art/"},
    {"id": "kuronime", "category": "video", "name": "Kuronime", "url": "https://kuronime.sbs/"},
    {"id": "oploverz", "category": "video", "name": "Oploverz", "url": "https://oploverz.mov/"},
    {"id": "nimegami", "category": "video", "name": "Nimegami", "url": "https://nimegami.id/"},
    {"id": "lk21", "category": "video", "name": "LK21", "url": "https://tv14.lk21official.cc/", "mirrors": ["https://lk21.film/"]},
    {"id": "nontondrama", "category": "video", "name": "NontonDrama", "url": "https://tv1.nontondrama.vip/"},
    {"id": "drakorid", "category": "video", "name": "DrakorID", "url": "https://drakorid.bar/"},
    {"id": "cutad", "category": "video", "name": "CUTAD", "url": "https://www.cutad.web.id/"},
    {"id": "dcplay", "category": "video", "name": "NontonDramaChina (DCPlay)", "url": "https://www.nontondramachina.me/"},
    {"id": "webdracin", "category": "video", "name": "WebDracin", "url": "https://webdracin.com/"},
    {"id": "dramabox", "category": "video", "name": "DramaBox DB", "url": "https://www.dramaboxdb.com/in"},
    # Novel
    {"id": "novelringan", "category": "novel", "name": "NovelRingan", "url": "https://novelringan.com/"},
    # IPTV (public open-source playlists)
    {"id": "iptv_id", "category": "iptv", "name": "IPTV Indonesia", "url": "https://iptv-org.github.io/iptv/countries/id.m3u"},
    {"id": "iptv_news", "category": "iptv", "name": "IPTV News", "url": "https://iptv-org.github.io/iptv/categories/news.m3u"},
    {"id": "iptv_movies", "category": "iptv", "name": "IPTV Movies", "url": "https://iptv-org.github.io/iptv/categories/movies.m3u"},
    {"id": "iptv_music", "category": "iptv", "name": "IPTV Music", "url": "https://iptv-org.github.io/iptv/categories/music.m3u"},
]

GITHUB_QUERIES = [
    ("anime-id", "anime indonesia extension OR provider OR api archived:false"),
    ("comic-id", "manga indonesia api OR extension archived:false"),
    ("drama-id", "drakor OR dracin indonesia api archived:false"),
    ("iptv", "iptv indonesia m3u archived:false"),
]


def check_url(url: str, timeout: int = 8) -> dict:
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read(32768).decode("utf-8", errors="ignore")
            is_cf_challenge = bool(re.search(r"cf-turnstile|Just a moment\.\.\.", body, re.I))
            return {
                "url": url,
                "status": resp.status,
                "live": resp.status == 200 and not is_cf_challenge and len(body) > 50,
                "challenge": is_cf_challenge,
                "sampleBytes": len(body),
            }
    except urllib.error.HTTPError as err:
        return {"url": url, "status": err.code, "live": False, "challenge": False, "error": str(err.reason)}
    except Exception as err:  # noqa: BLE001
        return {"url": url, "status": 0, "live": False, "challenge": False, "error": str(err)}


def search_github_candidates(token: str | None) -> list[dict]:
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "FHMultimedia-SourceDiscovery/1.0",
    }
    if token:
        headers["Authorization"] = f"Bearer {token}"

    seen: set[str] = set()
    candidates: list[dict] = []
    for tag, query in GITHUB_QUERIES:
        qs = urllib.parse.urlencode({"q": query, "sort": "updated", "order": "desc", "per_page": 5})
        url = f"https://api.github.com/search/repositories?{qs}"
        req = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                data = json.loads(resp.read().decode("utf-8", errors="ignore"))
                for item in data.get("items", []):
                    full_name = item.get("full_name", "")
                    if not full_name or full_name in seen:
                        continue
                    lic = (item.get("license") or {}).get("spdx_id")
                    if not lic or lic == "NOASSERTION":
                        continue
                    seen.add(full_name)
                    candidates.append(
                        {
                            "categoryTag": tag,
                            "repo": full_name,
                            "url": item.get("html_url", ""),
                            "license": lic,
                            "stars": item.get("stargazers_count", 0),
                            "updatedAt": item.get("pushed_at", ""),
                            "description": (item.get("description") or "")[:180],
                        }
                    )
        except Exception as err:  # noqa: BLE001
            print(f"[warn] GitHub search failed for {tag}: {err}")
    candidates.sort(key=lambda x: x["stars"], reverse=True)
    return candidates


def main() -> None:
    token = os.environ.get("GITHUB_TOKEN") or None
    checked = []
    for entry in INTEGRATED_ENDPOINTS:
        primary = check_url(entry["url"])
        mirrors_status = [check_url(m) for m in entry.get("mirrors", [])]
        checked.append(
            {
                "id": entry["id"],
                "category": entry["category"],
                "name": entry["name"],
                "primary": primary,
                "mirrors": mirrors_status,
            }
        )

    candidates = search_github_candidates(token)
    payload = {
        "schemaVersion": 1,
        "generatedAtUtc": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "summary": {
            "totalChecked": len(checked),
            "liveCount": sum(1 for c in checked if c["primary"]["live"]),
            "openSourceCandidates": len(candidates),
        },
        "integrated": checked,
        "candidates": candidates,
    }
    OUTPUT_PATH.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(
        f"Wrote {OUTPUT_PATH}: {payload['summary']['liveCount']}/{payload['summary']['totalChecked']} live, "
        f"{payload['summary']['openSourceCandidates']} open-source candidates."
    )


if __name__ == "__main__":
    main()
