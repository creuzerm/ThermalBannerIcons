#!/usr/bin/env python3
"""
Builds app/src/main/assets/icons_index.db.gz from Iconify collection metadata
across 8 open-source icon libraries for Thermal Banner Icons.
"""
from __future__ import annotations

import gzip
import json
import shutil
import sqlite3
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

LIBRARIES = [
    {
        "library_id": "game-icons",
        "iconify_prefix": "game-icons",
        "display_name": "Game-icons.net",
        "upstream_repo": "https://github.com/game-icons/icons",
        "license_spdx": "CC-BY-3.0",
        "requires_attribution": 1,
        "attribution_template": "Icons by Game-icons.net contributors (CC BY 3.0)",
        "base_fetch_url": "https://api.iconify.design/game-icons/",
        "default_thermal_hint": "SOLID",
    },
    {
        "library_id": "mdi",
        "iconify_prefix": "mdi",
        "display_name": "Pictogrammers / MDI",
        "upstream_repo": "https://github.com/Templarian/MaterialDesign",
        "license_spdx": "Apache-2.0",
        "requires_attribution": 0,
        "attribution_template": "Material Design Icons (Apache 2.0)",
        "base_fetch_url": "https://api.iconify.design/mdi/",
        "default_thermal_hint": "SOLID",
    },
    {
        "library_id": "tabler",
        "iconify_prefix": "tabler",
        "display_name": "Tabler Icons",
        "upstream_repo": "https://github.com/tabler/tabler-icons",
        "license_spdx": "MIT",
        "requires_attribution": 0,
        "attribution_template": "Tabler Icons (MIT)",
        "base_fetch_url": "https://api.iconify.design/tabler/",
        "default_thermal_hint": "OUTLINE",
    },
    {
        "library_id": "noto",
        "iconify_prefix": "noto",
        "display_name": "Noto Emoji",
        "upstream_repo": "https://github.com/googlefonts/noto-emoji",
        "license_spdx": "Apache-2.0",
        "requires_attribution": 0,
        "attribution_template": "Google Noto Emoji (Apache 2.0)",
        "base_fetch_url": "https://api.iconify.design/noto/",
        "default_thermal_hint": "SOLID",
    },
    {
        "library_id": "ph",
        "iconify_prefix": "ph",
        "display_name": "Phosphor Icons",
        "upstream_repo": "https://github.com/phosphor-icons/core",
        "license_spdx": "MIT",
        "requires_attribution": 0,
        "attribution_template": "Phosphor Icons (MIT)",
        "base_fetch_url": "https://api.iconify.design/ph/",
        "default_thermal_hint": "SOLID",
    },
    {
        "library_id": "lucide",
        "iconify_prefix": "lucide",
        "display_name": "Lucide",
        "upstream_repo": "https://github.com/lucide-icons/lucide",
        "license_spdx": "ISC",
        "requires_attribution": 0,
        "attribution_template": "Lucide Icons (ISC)",
        "base_fetch_url": "https://api.iconify.design/lucide/",
        "default_thermal_hint": "OUTLINE",
    },
    {
        "library_id": "fa6-solid",
        "iconify_prefix": "fa6-solid",
        "display_name": "Font Awesome 6 Solid",
        "upstream_repo": "https://github.com/FortAwesome/Font-Awesome",
        "license_spdx": "CC-BY-4.0",
        "requires_attribution": 1,
        "attribution_template": "Font Awesome Free (CC BY 4.0)",
        "base_fetch_url": "https://api.iconify.design/fa6-solid/",
        "default_thermal_hint": "SOLID",
    },
    {
        "library_id": "fa6-regular",
        "iconify_prefix": "fa6-regular",
        "display_name": "Font Awesome 6 Regular",
        "upstream_repo": "https://github.com/FortAwesome/Font-Awesome",
        "license_spdx": "CC-BY-4.0",
        "requires_attribution": 1,
        "attribution_template": "Font Awesome Free (CC BY 4.0)",
        "base_fetch_url": "https://api.iconify.design/fa6-regular/",
        "default_thermal_hint": "OUTLINE",
    },
    {
        "library_id": "openmoji",
        "iconify_prefix": "openmoji",
        "display_name": "OpenMoji",
        "upstream_repo": "https://github.com/hfg-gmuend/openmoji",
        "license_spdx": "CC-BY-SA-4.0",
        "requires_attribution": 1,
        "attribution_template": "OpenMoji (CC BY-SA 4.0)",
        "base_fetch_url": "https://api.iconify.design/openmoji/",
        "default_thermal_hint": "OUTLINE",
    },
]

SCHEMA_SQL = """
CREATE TABLE libraries (
    library_id TEXT PRIMARY KEY,
    display_name TEXT NOT NULL,
    upstream_repo TEXT NOT NULL,
    license_spdx TEXT NOT NULL,
    requires_attribution INTEGER NOT NULL,
    attribution_template TEXT NOT NULL,
    base_fetch_url TEXT NOT NULL
);

CREATE TABLE icons (
    rowid INTEGER PRIMARY KEY,
    icon_id TEXT UNIQUE NOT NULL,
    library_id TEXT NOT NULL,
    name TEXT NOT NULL,
    display_name TEXT NOT NULL,
    category TEXT NOT NULL,
    tags TEXT NOT NULL,
    author TEXT,
    rel_path TEXT NOT NULL,
    default_thermal_hint TEXT NOT NULL
);

CREATE VIRTUAL TABLE icons_fts USING fts4(
    content="icons",
    display_name,
    category,
    tags,
    library_id,
    tokenize=unicode61
);

CREATE TABLE cached_icons (
    icon_id TEXT PRIMARY KEY,
    local_svg_path TEXT NOT NULL,
    fetched_at_ms INTEGER NOT NULL,
    last_used_at_ms INTEGER NOT NULL,
    pinned INTEGER NOT NULL DEFAULT 0,
    ai_reviewed INTEGER NOT NULL DEFAULT 0,
    ai_tags TEXT,
    ai_description TEXT,
    ai_recommended_style TEXT,
    ai_recommended_invert INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE index_meta (
    meta_key TEXT PRIMARY KEY,
    meta_value TEXT NOT NULL
);

CREATE INDEX idx_icons_library ON icons(library_id);
"""


def fetch_json(url: str) -> dict:
    for attempt in range(5):
        req = urllib.request.Request(url, headers={"User-Agent": "ThermalBannerIcons-IndexBuilder/1.0"})
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as exc:
            if exc.code == 429 and attempt < 4:
                wait_s = 2.0 * (attempt + 1)
                print(f"  Rate limited (429), retrying in {wait_s:.0f}s...")
                time.sleep(wait_s)
                continue
            raise
    raise RuntimeError(f"Failed to fetch {url}")


def humanize_slug(slug: str) -> str:
    return " ".join(part.capitalize() for part in slug.replace("_", "-").split("-") if part)


def should_include_icon(lib_id: str, name: str) -> bool:
    if lib_id == "ph":
        # Keep regular, -bold, and -fill variants for crisp thermal printing; skip thin/light/duotone clutter
        if name.endswith(("-thin", "-light", "-duotone")):
            return False
    return True


def build_index(out_gz_path: Path) -> None:
    out_gz_path.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmpdir:
        db_path = Path(tmpdir) / "icons_index.db"
        conn = sqlite3.connect(str(db_path))
        try:
            conn.executescript(SCHEMA_SQL)
            conn.execute("INSERT INTO index_meta(meta_key, meta_value) VALUES ('schema_version', '1')")

            total_inserted = 0
            for idx, lib in enumerate(LIBRARIES):
                lib_id = lib["library_id"]
                url = f"https://raw.githubusercontent.com/iconify/icon-sets/master/json/{lib['iconify_prefix']}.json"
                print(f"Fetching {lib_id} from {url} ...")
                data = fetch_json(url)
                info = data.get("info") or {}
                author_name = (info.get("author") or {}).get("name") or lib["display_name"]

                conn.execute(
                    """
                    INSERT INTO libraries(
                        library_id, display_name, upstream_repo, license_spdx,
                        requires_attribution, attribution_template, base_fetch_url
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        lib_id,
                        lib["display_name"],
                        lib["upstream_repo"],
                        lib["license_spdx"],
                        lib["requires_attribution"],
                        lib["attribution_template"],
                        lib["base_fetch_url"],
                    ),
                )

                seen_names: dict[str, str] = {}
                categories = data.get("categories") or {}
                for cat_name, names in categories.items():
                    for name in names:
                        if name not in seen_names and should_include_icon(lib_id, name):
                            seen_names[name] = cat_name

                for name in (data.get("icons") or {}).keys():
                    if name not in seen_names and should_include_icon(lib_id, name):
                        seen_names[name] = "General"

                rows = []
                for name, cat_name in seen_names.items():
                    icon_id = f"{lib_id}:{name}"
                    display = humanize_slug(name)
                    tags = " ".join(sorted(set(name.replace("_", "-").split("-") + cat_name.lower().split())))
                    rel_path = f"{name}.svg"
                    hint = "OUTLINE" if name.endswith("-outline") else lib["default_thermal_hint"]
                    rows.append(
                        (
                            icon_id,
                            lib_id,
                            name,
                            display,
                            cat_name,
                            tags,
                            author_name,
                            rel_path,
                            hint,
                        )
                    )

                conn.executemany(
                    """
                    INSERT OR IGNORE INTO icons(
                        icon_id, library_id, name, display_name, category,
                        tags, author, rel_path, default_thermal_hint
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    rows,
                )
                total_inserted += len(rows)
                print(f"  -> indexed {len(rows)} icons for {lib_id}")

            conn.execute("INSERT INTO icons_fts(icons_fts) VALUES('rebuild')")
            conn.commit()
            conn.execute("VACUUM")
            conn.commit()
            print(f"Total indexed icons: {total_inserted}")
        finally:
            conn.close()

        with open(db_path, "rb") as src, gzip.open(out_gz_path, "wb", compresslevel=9) as dst:
            shutil.copyfileobj(src, dst)
        size_kb = out_gz_path.stat().st_size / 1024.0
        print(f"Wrote {out_gz_path} ({size_kb:.1f} KB)")


if __name__ == "__main__":
    repo_root = Path(__file__).resolve().parent.parent
    build_index(repo_root / "app" / "src" / "main" / "assets" / "icons_index.db.z")
