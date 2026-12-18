"""Slices and extracts crisp 32x32 RGBA Minecraft textures from the Nano Banana sprite sheets,
leaving loader/Core dust and bucket textures untouched.

Usage:
    python scripts/extract_art_textures.py [--review <out.png>]
"""
from collections import deque
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "common/src/main/resources/assets/primamateria/textures"
ARTIFACTS = Path(r"C:\Users\casey\.gemini\antigravity\brain\d840e98f-4f4b-4031-ad62-8cea34011de0")

MATERIALS_IMG = ARTIFACTS / "prima_materials_sheet_v2_1797603678016.jpg"
HAMMERS_MESHES_IMG = ARTIFACTS / "prima_hammers_meshes_sheet_1797604220827.jpg"
SEEDS_IMG = ARTIFACTS / "prima_seeds_sheet_1797604206266.jpg"
EXTRA_ITEMS_IMG = ARTIFACTS / "prima_extra_items_sheet_1797603666930.jpg"


def find_spans(mask_1d, min_len=20):
    spans = []
    start = None
    for i, val in enumerate(mask_1d):
        if val and start is None:
            start = i
        elif not val and start is not None:
            if i - start >= min_len:
                spans.append((start, i))
            start = None
    if start is not None and len(mask_1d) - start >= min_len:
        spans.append((start, len(mask_1d)))
    return spans


def sample_grid(img, tw, th):
    w, h = img.size
    px = img.load()
    dst = Image.new("RGBA", (tw, th))
    dpx = dst.load()
    for ty in range(th):
        sy = min(h - 1, int((ty + 0.5) * h / th))
        for tx in range(tw):
            sx = min(w - 1, int((tx + 0.5) * w / tw))
            dpx[tx, ty] = px[sx, sy]
    return dst


def slice_materials(path):
    """Slices the 4x3 black-bordered material grid into 12 seamless 32x32 RGBA block textures."""
    names = [
        ["workshop_oak", "workshop_timber", "workshop_dark_wood", "workshop_iron"],
        ["workshop_brass", "workshop_stone", "workshop_brick", "workshop_clay"],
        ["workshop_amethyst", "workshop_ember", "workshop_copper", "stone_meal"],
    ]
    img = Image.open(path).convert("RGB")
    px = img.load()
    w, h = img.size
    row_has = [sum(1 for x in range(w) if max(px[x, y]) > 24) > w * 0.15 for y in range(h)]
    row_spans = find_spans(row_has, min_len=50)
    assert len(row_spans) == 3, f"Expected 3 material rows, found {row_spans}"
    out = {}
    for r, (y0, y1) in enumerate(row_spans):
        col_has = [sum(1 for y in range(y0, y1) if max(px[x, y]) > 24) > (y1 - y0) * 0.25 for x in range(w)]
        col_spans = find_spans(col_has, min_len=50)
        assert len(col_spans) == 4, f"Expected 4 columns in row {r}, found {col_spans}"
        for c, (x0, x1) in enumerate(col_spans):
            tile = img.crop((x0 + 3, y0 + 3, x1 - 3, y1 - 3)).convert("RGBA")
            out[f"block/{names[r][c]}"] = sample_grid(tile, 32, 32)
    return out


def is_magenta_strict(rgba, x=0, y=0, px=None):
    r, g, b, _ = rgba
    # Used only for amethyst_seed so lavender/violet facets stay intact
    return min(r, b) > 175 and g < 90 and abs(r - b) < 40 and (min(r, b) - g) > 95


def is_magenta_any(rgba, x=0, y=0, px=None):
    r, g, b, _ = rgba
    return r > 88 and b > 88 and (r - g) > 20 and (b - g) > 20


def flood_bg_mask(cell, is_bg, multi_comp=False, strip_interior=False, preserve_violet=False):
    """Outside-in BFS flood fill from cell perimeter (plus optional interior clearing for open-weave meshes)."""
    w, h = cell.size
    px = cell.load()
    bg = [[False] * w for _ in range(h)]
    q = deque()
    for x in range(w):
        for y in (0, h - 1):
            if is_bg(px[x, y], x, y, px):
                bg[y][x] = True
                q.append((x, y))
    for y in range(1, h - 1):
        for x in (0, w - 1):
            if is_bg(px[x, y], x, y, px):
                bg[y][x] = True
                q.append((x, y))
    while q:
        x, y = q.popleft()
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if 0 <= nx < w and 0 <= ny < h and not bg[ny][nx]:
                if is_bg(px[nx, ny], nx, ny, px):
                    bg[ny][nx] = True
                    q.append((nx, ny))

    if strip_interior:
        for y in range(h):
            for x in range(w):
                if not bg[y][x] and is_bg(px[x, y], x, y, px):
                    bg[y][x] = True

    visited = [[False] * w for _ in range(h)]
    kept = []
    best_comp = []
    for sy in range(h):
        for sx in range(w):
            if bg[sy][sx] or visited[sy][sx]:
                continue
            comp = []
            cq = deque([(sx, sy)])
            visited[sy][sx] = True
            while cq:
                x, y = cq.popleft()
                comp.append((x, y))
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and not bg[ny][nx] and not visited[ny][nx]:
                        visited[ny][nx] = True
                        cq.append((nx, ny))
            if len(comp) > len(best_comp):
                best_comp = comp
            if len(comp) >= max(12, (w * h) // 400):
                kept.extend(comp)
    if not multi_comp or not kept:
        kept = best_comp

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    opx = out.load()
    for x, y in kept:
        r, g, b, _ = px[x, y]
        if is_bg((r, g, b, 255)):
            continue
        if preserve_violet:
            if r > b + 5 and min(r, b) > 120 and g < 90:
                continue
        elif r > 88 and b > 88 and (r - g) > 20 and (b - g) > 20:
            continue
        opx[x, y] = (r, g, b, 255)
    return out


def fit_32(rgba_img, margin=2):
    bbox = rgba_img.getbbox()
    if not bbox:
        raise ValueError("Extracted sprite is empty")
    cropped = rgba_img.crop(bbox)
    cw, ch = cropped.size
    side = max(cw, ch)
    sq = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    sq.paste(cropped, ((side - cw) // 2, (side - ch) // 2), cropped)
    target = 32 - margin * 2
    inner = sample_grid(sq, target, target)
    out = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    out.paste(inner, (margin, margin), inner)
    px = out.load()
    for x in range(32):
        assert px[x, 0][3] == 0 and px[x, 31][3] == 0, "Top/bottom border non-empty"
    for y in range(32):
        assert px[0, y][3] == 0 and px[31, y][3] == 0, "Left/right border non-empty"
    return out


def slice_magenta_grid(path, cols, rows, entries):
    img = Image.open(path).convert("RGBA")
    w, h = img.size
    cw, ch = w / float(cols), h / float(rows)
    out = {}
    block_meshes = build_block_meshes()
    for idx, spec in enumerate(entries):
        if spec is None:
            continue
        name, kind = spec
        row, col = divmod(idx, cols)
        cell = img.crop((int(col * cw), int(row * ch), int((col + 1) * cw), int((row + 1) * ch)))
        is_amethyst = (name == "item/amethyst_seed")
        cleaned = flood_bg_mask(
            cell,
            is_magenta_strict if is_amethyst else is_magenta_any,
            multi_comp=(kind in ("multi", "mesh")),
            strip_interior=(kind == "mesh"),
            preserve_violet=is_amethyst,
        )
        if kind == "tile":
            bbox = cleaned.getbbox()
            tile = cleaned.crop((bbox[0] + 2, bbox[1] + 2, bbox[2] - 2, bbox[3] - 2))
            out[name] = sample_grid(tile, 32, 32)
        else:
            sprite = fit_32(cleaned, margin=2)
            if name == "item/rock_chip":
                spx = sprite.load()
                for y in range(32):
                    for x in range(32):
                        r, g, b, a = spx[x, y]
                        if not a:
                            continue
                        if (r - g) > 12 and (b - g) > 12:
                            spx[x, y] = (0, 0, 0, 0)
                        else:
                            v = (r + 2 * g + b) // 4
                            spx[x, y] = (v, v, v, a)
            if kind == "mesh":
                tier = name.split("/")[1].replace("_mesh", "")
                weave_px = block_meshes[f"block/mesh_{tier}"].load()
                spx = sprite.load()
                for y in range(7, 25):
                    for x in range(7, 25):
                        spx[x, y] = weave_px[x, y]
                if tier == "netherite":
                    # Neutralize any faint purple bounce tint left on the dark netherite frame highlights
                    for y in range(32):
                        for x in range(32):
                            if 7 <= x <= 24 and 7 <= y <= 24:
                                continue
                            r, g, b, a = spx[x, y]
                            if a and r > 52 and b > 52 and g < 65 and (r - g) > 12:
                                tone = (r + g + b) // 3
                                spx[x, y] = (tone, tone, min(255, tone + 6), a)
            out[name] = sprite
    return out


def tint_crystal(diamond_img, lut_fn):
    px = diamond_img.load()
    out = Image.new("RGBA", (32, 32))
    opx = out.load()
    for y in range(32):
        for x in range(32):
            r, g, b, _ = px[x, y]
            lum = (0.25 * r + 0.55 * g + 0.20 * b) / 255.0
            opx[x, y] = lut_fn(max(0.0, min(1.0, lum)))
    return out


def palette_lerp(stops, t):
    idx = t * (len(stops) - 1)
    i = min(len(stops) - 2, int(idx))
    f = idx - i
    a, b = stops[i], stops[i + 1]
    return tuple(int(a[k] + (b[k] - a[k]) * f) for k in range(3)) + (255,)


def build_block_meshes():
    """Crisp 32x32 open-weave mesh block textures (transparent holes) matching the item meshes."""
    tiers = {
        "cloth":     ((65, 48, 28, 255), (156, 130, 84, 255), (218, 196, 144, 255), 5),
        "copper":    ((68, 28, 18, 255), (176, 86, 54, 255),  (235, 144, 108, 255), 4),
        "iron":      ((48, 52, 60, 255), (144, 152, 166, 255), (222, 228, 236, 255), 4),
        "diamond":   ((14, 72, 74, 255), (38, 196, 200, 255), (158, 250, 248, 255), 4),
        "netherite": ((22, 18, 24, 255), (72, 64, 74, 255),   (196, 152, 64, 255),  4),
    }
    out = {}
    for kind, (dark, mid, hi, pitch) in tiers.items():
        img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        px = img.load()
        for y in range(32):
            for x in range(32):
                if kind in ("diamond", "netherite"):
                    a = (x + y) % 8 < 2
                    b = (x - y) % 8 < 2
                    if a and b:
                        px[x, y] = hi
                    elif a:
                        px[x, y] = mid
                    elif b:
                        px[x, y] = dark
                else:
                    on_v = x % pitch == 0
                    on_h = y % pitch == 0
                    if on_v and on_h:
                        px[x, y] = hi if ((x // pitch) + (y // pitch)) % 2 == 0 else dark
                    elif on_h or on_v:
                        px[x, y] = mid
        out[f"block/mesh_{kind}"] = img
    return out


def make_review_sheet(all_tex, target):
    # Also include Core-generated dusts from disk for visual inspection
    display = dict(all_tex)
    for d in ("copper_dust", "iron_dust", "gold_dust", "salt_dust"):
        dp = TEX / "item" / f"{d}.png"
        if dp.exists():
            display[f"item/{d}"] = Image.open(dp).convert("RGBA")

    items = [k for k in sorted(display) if k.startswith("item/")]
    blocks = [k for k in sorted(display) if k.startswith("block/")]
    rows = [
        ("Workshop Block Materials", blocks[:12]),
        ("Crystals, Meshes & Crushed Blocks", blocks[12:]),
        ("Hammers & Meshes", [k for k in items if k.endswith(("_hammer", "_mesh"))]),
        ("Core Dusts, Fiber & Chips", [k for k in items if k.endswith(("_dust", "fiber", "chip"))]),
        ("Crystal Seeds & Raw Vessels (Buckets use Loader/Core Defaults)", [k for k in items if k.endswith("_seed") or "raw_" in k]),
    ]
    scale = 3
    tile = 32 * scale
    cw, ch = tile + 28, tile + 34
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * cw + 32, len(rows) * (ch + 28) + 52), (34, 37, 46, 255))
    draw = ImageDraw.Draw(sheet)
    try:
        title_font = ImageFont.truetype("arial.ttf", 18)
        sec_font = ImageFont.truetype("arial.ttf", 14)
        lbl_font = ImageFont.truetype("arial.ttf", 12)
    except OSError:
        title_font = sec_font = lbl_font = ImageFont.load_default()
    draw.text((16, 12), "Prima Materia — Unclipped Nano Banana 32x32 + Core Dust Textures", fill=(238, 240, 246, 255), font=title_font)

    y_cur = 46
    for sec_title, keys in rows:
        draw.text((16, y_cur), sec_title, fill=(224, 186, 108, 255), font=sec_font)
        y_cur += 22
        for c, k in enumerate(keys):
            x0 = 16 + c * cw
            draw.rounded_rectangle([x0, y_cur, x0 + tile + 12, y_cur + tile + 12], radius=6, fill=(58, 62, 74, 255), outline=(80, 86, 102, 255))
            img = display[k]
            if img.size != (tile, tile):
                img = img.resize((tile, tile), Image.Resampling.NEAREST)
            sheet.paste(img, (x0 + 6, y_cur + 6), img)
            label = k.split("/", 1)[1].replace("_", " ").title()
            tw = draw.textlength(label, font=lbl_font)
            draw.text((x0 + (tile + 12 - tw) / 2, y_cur + tile + 15), label, fill=(216, 220, 230, 255), font=lbl_font)
        y_cur += ch + 6
    target.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(target)
    print(f"Saved review sheet: {target}")


def main():
    all_tex = {}
    all_tex.update(slice_materials(MATERIALS_IMG))
    all_tex.update(slice_magenta_grid(HAMMERS_MESHES_IMG, 4, 3, [
        ("item/wooden_hammer", "single"),
        ("item/stone_hammer", "single"),
        ("item/copper_hammer", "single"),
        ("item/iron_hammer", "single"),
        ("item/diamond_hammer", "single"),
        ("item/netherite_hammer", "single"),
        ("item/cloth_mesh", "mesh"),
        ("item/copper_mesh", "mesh"),
        ("item/iron_mesh", "mesh"),
        ("item/diamond_mesh", "mesh"),
        ("item/netherite_mesh", "mesh"),
        ("item/plant_fiber", "single"),
    ]))
    all_tex.update(slice_magenta_grid(SEEDS_IMG, 3, 2, [
        ("item/quartz_seed", "single"),
        ("item/amethyst_seed", "single"),
        ("item/lapis_seed", "single"),
        ("item/diamond_seed", "single"),
        ("item/emerald_seed", "single"),
        ("item/raw_crucible", "single"),
    ]))
    all_tex.update(slice_magenta_grid(EXTRA_ITEMS_IMG, 4, 3, [
        None,
        None,
        ("item/rock_chip", "multi"),
        ("item/raw_casting_tray", "single"),
        ("item/raw_clay_barrel", "single"),
        None,  # buckets handled by Barely Core / loader defaults
        None,
        None,
        None,
        ("block/scoria", "tile"),
        ("block/pale_sand", "tile"),
        ("block/crystal_diamond", "tile"),
    ]))
    all_tex.update(build_block_meshes())

    diamond = all_tex["block/crystal_diamond"]
    all_tex["block/crystal_quartz"] = tint_crystal(diamond, lambda t: palette_lerp([(92, 82, 76), (176, 162, 150), (235, 228, 220), (255, 255, 255)], t))
    all_tex["block/crystal_lapis"] = tint_crystal(diamond, lambda t: palette_lerp([(14, 30, 86), (34, 78, 178), (92, 142, 236), (190, 222, 255)], t))
    all_tex["block/crystal_emerald"] = tint_crystal(diamond, lambda t: palette_lerp([(8, 62, 22), (22, 144, 58), (76, 228, 118), (218, 255, 228)], t))
    all_tex["block/crystal_amethyst"] = all_tex["block/workshop_amethyst"]

    for rel, img in all_tex.items():
        if rel.startswith("item/") and rel != "item/amethyst_seed":
            px = img.load()
            for y in range(img.height):
                for x in range(img.width):
                    r, g, b, a = px[x, y]
                    assert not (a > 0 and r > 105 and b > 105 and (r - g) > 22 and (b - g) > 22), (
                        f"Residual magenta in {rel} at ({x},{y}): {(r,g,b,a)}"
                    )
        p = TEX / f"{rel}.png"
        p.parent.mkdir(parents=True, exist_ok=True)
        img.save(p)
    print(f"Extracted {len(all_tex)} 32x32 PNG textures into {TEX}")

    if "--review" in sys.argv:
        out_path = Path(sys.argv[sys.argv.index("--review") + 1])
        make_review_sheet(all_tex, out_path)


if __name__ == "__main__":
    main()
