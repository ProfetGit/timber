#!/usr/bin/env python3
"""Draft of a picture-first Timber description (not the live README). Builds the cards, strips and two page mock-ups
into out/. Art: Aseprite sprites from art.lua (texel size, x4 here).
Run: aseprite -b --script dev/readme-v2/art.lua && python3 dev/readme-v2/build.py"""
import re
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
MOD = HERE.parent.parent
WS = MOD.parent.parent
OUT = HERE / "out"
sys.path.insert(0, str(Path.home() / ".claude/skills/youtube-video/scripts"))
sys.dont_write_bytecode = True
from ytv import font as F  # noqa: E402

FPS, N = 15, 60
TRAILER = WS / "media/Showcase/videos/timber-video/out/Timber_Trailer_preview.mp4"
TAKES = WS / "media/Showcase/out"
UI = WS / "tools/ModTest/.work/Timber/26.3-fabric-ui-1920-1080/out/frames"
ART = HERE / "art"
SETTINGS = HERE / "settings-screen.png"
CARD, HERO, S = (712, 396), (1488, 712), 4
INK = "#1B1530"
NEAREST, SMOOTH = Image.NEAREST, Image.LANCZOS


def clip(src, spans, crop=1.0, size=CARD):
    """N frames from one or more (start, end) spans; crop keeps the top share of the picture (drops burnt-in captions)."""
    frames = []
    with tempfile.TemporaryDirectory() as t:
        for i, (a, b) in enumerate(spans):
            w, h = size
            vf = f"crop=iw*{crop}:ih*{crop}:(iw-ow)/2:0,fps={FPS},scale={w}:{h}:force_original_aspect_ratio=increase,crop={w}:{h}"
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(a), "-t", str(b - a), "-i", str(src), "-vf", vf,
                            f"{t}/{i}_%04d.png"], check=True)
        frames = [Image.open(p).convert("RGB") for p in sorted(Path(t).glob("*.png"))]
    return (frames + [frames[-1]] * N)[:N]


def preview(prefixes, size=CARD):
    """Stop motion from the in-game settings preview stills."""
    found = []
    for p in UI.glob("ui-pv-*"):
        m = re.match(r"ui-pv-(.*)-(\d+)$", p.name)
        if m and m.group(1) in prefixes:
            found.append((prefixes.index(m.group(1)), int(m.group(2)), p / "f000.png"))
    shots = [Image.open(f).convert("RGB").crop((1455, 178, 1781, 359)).resize(size, SMOOTH) for _, _, f in sorted(found)]
    hold = max(1, N // (len(shots) + 2))
    frames = [s for s in shots for _ in range(hold)]
    return (frames + [frames[-1]] * N)[:N]


def text(s, scale, bands=F.LEAF, ex=F.LEAF_EX):
    assert not F.missing(s), (s, F.missing(s))
    im = F.headline(s, bands, ex)
    return im.resize((im.width * scale, im.height * scale), NEAREST)


def centre(base, im, y, x0=0, w=None):
    base.paste(im, (x0 + ((w or base.width) - im.width) // 2, y), im)


def art(name):
    im = Image.open(ART / f"{name}.png").convert("RGBA")
    return im.resize((im.width * S, im.height * S), NEAREST)


def framed(name, frames, at=(24, 24)):
    """Footage behind a see-through pixel-art frame."""
    top = art(name)
    out = []
    for f in frames:
        c = Image.new("RGBA", top.size, (0, 0, 0, 0))
        c.paste(f, at)
        c.alpha_composite(top)
        out.append(c)
    return out


def grid(cards, cols=2, gap=16):
    w, h = cards[0][0].size
    rows = (len(cards) + cols - 1) // cols
    out = []
    for i in range(N):
        g = Image.new("RGBA", (cols * w + (cols - 1) * gap, rows * h + (rows - 1) * gap), (0, 0, 0, 0))
        for k, c in enumerate(cards):
            g.paste(c[i], ((k % cols) * (w + gap), (k // cols) * (h + gap)))
        out.append(g)
    return out


def still(path, frame=0):
    im = Image.open(path)
    im.seek(frame)
    return [im.convert("RGBA")]


def anim(path):
    im = Image.open(path)
    total, out = getattr(im, "n_frames", 1), []
    dur = []
    for i in range(total):
        im.seek(i)
        im.load()
        dur.append((im.info.get("duration", 40), im.convert("RGBA")))
    t, acc, j = 0.0, dur[0][0], 0
    length = sum(d for d, _ in dur)
    for i in range(N):
        t = (i * 1000 / FPS) % length
        a = 0
        for d, f in dur:
            a += d
            if a > t:
                out.append(f)
                break
    return out


# ---------------------------------------------------------------- page renderer (CurseForge-like, 820 px column)
PW, PAD, BG, FG, LINK = 820, 24, (27, 27, 30), (222, 222, 226), (242, 100, 54)


def ttf(bold=False, size=16):
    name = "Bold" if bold else "Regular"
    path = subprocess.run(["fc-match", "-f", "%{file}", f"Noto Sans:style={name}"], capture_output=True, text=True).stdout
    return ImageFont.truetype(path, size)


REG, BOLD, H2 = ttf(), ttf(True), ttf(True, 24)


def paragraph(md, bullet=False, head=False):
    md = re.sub(r"\[([^\]]+)\]\([^)]+\)", "\x01\\1\x01", md).replace("`", "")
    words, mode = [], {"b": head, "l": False}
    for tok in re.split(r"(\*\*|\x01|\s+)", md):
        if tok == "**":
            mode["b"] = not mode["b"]
        elif tok == "\x01":
            mode["l"] = not mode["l"]
        elif tok and not tok.isspace():
            words.append((tok, H2 if head else BOLD if mode["b"] else REG, LINK if mode["l"] else FG, True))
        elif tok and words:
            words[-1] = (*words[-1][:3], True)
    indent = 22 if bullet else 0
    lines, line, x = [], [], 0
    for w, f, c, _ in words:
        wl = f.getlength(w)
        if line and x + wl > PW - 2 * PAD - indent:
            lines.append(line)
            line, x = [], 0
        line.append((x, w, f, c))
        x += wl + f.getlength(" ")
    lines.append(line)
    lh = 34 if head else 25
    im = Image.new("RGBA", (PW, lh * len(lines) + (4 if bullet else 14)), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if bullet:
        d.ellipse((PAD + 4, 10, PAD + 9, 15), fill=FG)
    for i, ln in enumerate(lines):
        for x, w, f, c in ln:
            d.text((PAD + indent + x, i * lh), w, font=f, fill=c)
    return [im]


def block(frames, frac=1.0):
    w = int((PW - 2 * PAD) * frac)
    small_ = [f.resize((w, round(f.height * w / f.width)), SMOOTH).convert("RGBA") for f in frames]
    out = []
    for f in small_:
        c = Image.new("RGBA", (PW, f.height + 14), (0, 0, 0, 0))
        c.paste(f, ((PW - w) // 2, 0), f)
        out.append(c)
    return out


def page(blocks):
    h = sum(b[0].height for b in blocks) + 2 * PAD
    out = []
    for i in range(N):
        p = Image.new("RGB", (PW, h), BG)
        y = PAD
        for b in blocks:
            f = b[i % len(b)]
            p.paste(f, (0, y), f)
            y += f.height
        out.append(p)
    return out


def readme_blocks(md, moving):
    blocks, lines, i = [], md.splitlines(), 0
    load = anim if moving else still

    def local(url):
        m = re.search(r"ProfetGit/timber/main/(.+)$", url)
        if m:
            return MOD / m.group(1)
        m = re.search(r"ProfetGit/assets/main/(.+)$", url)
        return WS / "media/assets" / m.group(1) if m else None

    while i < len(lines):
        ln = lines[i].strip()
        urls = re.findall(r'(?:src="|!\[[^\]]*\]\()([^")]+)', ln)
        if ln.startswith("<a ") and "buttons" in ln:
            pass
        elif urls and "buttons" in urls[0]:
            pass
        elif urls and "promo/" in urls[0]:
            tiles = [load(local(u))[:] for u in re.findall(r"https://raw[^\")]+promo/[^\")]+", ln)]
            for t in tiles:
                blocks.append(("promo", t))
        elif urls and local(urls[0]):
            blocks.append(("img", block(load(local(urls[0])))))
        elif ln.startswith("## "):
            blocks.append(("txt", paragraph(ln[3:], head=True)))
        elif ln.startswith("- ") or re.match(r"\d\. ", ln):
            blocks.append(("txt", paragraph(re.sub(r"^(- |\d\. )", "", ln), bullet=True)))
        elif ln and not ln.startswith(("<", "|")):
            blocks.append(("txt", paragraph(ln)))
        i += 1
    out, promo = [], []
    for kind, b in blocks + [("end", None)]:
        if kind == "promo":
            promo.append(b)
            continue
        if promo:
            w = promo[0][0].width
            g = grid([(p * N)[:N] if len(p) < N else p for p in promo])
            out.append(block(g))
            promo = []
        if b:
            out.append(b)
    return out


def save(path, frames):
    if len(frames) > 1:
        frames[0].save(path, save_all=True, append_images=frames[1:], duration=1000 // FPS, loop=0, quality=70, method=4)
    else:
        frames[0].save(path, lossless=True)


def main():
    OUT.mkdir(exist_ok=True)
    banner = anim(MOD / "docs/banner.webp")
    hero = framed("frame_hero", clip(TAKES / "timber2_oak/timber2_oak.mp4", [(0.5, 4.5)], size=HERO))
    shots = {
        "any": clip(TRAILER, [(18.15, 19.1), (19.15, 20.1), (21.15, 22.1), (24.15, 25.1)], 0.74),
        "giants": clip(TAKES / "timber2_spruce/timber2_spruce.mp4", [(1.2, 5.2)]),
        "builds": clip(TRAILER, [(36.2, 38.1), (32.2, 34.2)], 0.74),
        "bonk": preview(["knock-dense", "knock"]),
        "chop": clip(TAKES / "timber21_oak/timber21_oak.mp4", [(0.6, 4.6)]),
        "poof": clip(TAKES / "timber227_poof/timber227_poof.mp4", [(3.2, 7.2)]),
        "stays": preview(["land", "land-all"]),
        "replant": preview(["replant"]),
    }
    # four moving clips on the whole page (director 2026-11-30: more lags the browser): hero, giants, chop, poof
    moving, still_at = ("giants", "chop", "poof"), {"any": 48, "builds": 0, "bonk": 20, "stays": -1, "replant": -1}
    cards = {n: framed(f"card_{n}", f if n in moving else [f[still_at[n]]]) for n, f in shots.items()}
    for n, c in cards.items():
        save(OUT / f"card-{n}.webp", c)
    cards = {n: (c * N)[:N] for n, c in cards.items()}
    settings = framed("frame_settings", [Image.open(SETTINGS).convert("RGB").crop((80, 70, 1840, 1007))
                                         .resize((1488, 792), SMOOTH)])
    save(OUT / "settings.webp", settings)
    save(OUT / "hero.webp", hero)
    divider = still(MOD / "docs/desc/divider.webp")
    tiles = [anim(WS / f"media/assets/promo/{n}.webp") for n in ("veinminer", "tidy-pockets", "having-a-blast",
                                                                   "far-out-zoom")]
    sign = lambda n: block([art(f"sign_{n}")])
    panel = lambda n: block([art(f"panel_{n}")])
    row = lambda *n: block(grid([cards[k] for k in n]))
    new = [
        block(banner),
        block([art("tags")]), block(hero),
        sign("how"), panel("how"),
        sign("features"), row("any", "giants", "builds", "bonk"),
        sign("extras"), paragraph("All off until you switch them on in the settings."),
        row("chop", "poof", "stays", "replant"),
        sign("safe"), panel("safe"),
        sign("settings"), block(settings),
        sign("install"), panel("install"),
        paragraph("Drop the jar in the **mods** folder. Fabric and Quilt also need Fabric API."),
        paragraph("Don't run it together with FallingTree or HT's TreeChop.  ·  [Enchanted Timber add-on](#)"),
        sign("more"), block(grid(tiles)),
        block(still(WS / "media/assets/kofi-banner.webp")), block(still(WS / "media/assets/bisecthosting-banner.webp")),
        paragraph("Free on any server. Modpacks: credit Profet and link here. No re-uploading or selling. [Full license](#)"),
        block(divider),
    ]
    old = readme_blocks((MOD / "README.md").read_text(), False)
    after, before = page(new), page(old)
    before[0].save(OUT / "page-before.png")
    after[N // 2].save(OUT / "page-after.png")
    # animated overview: the new page cut into two side-by-side columns
    cut, y = 0, PAD
    half = after[0].height / 2
    for b in new:
        if y + b[0].height / 2 > half:
            cut = y
            break
        y += b[0].height
    cols = []
    for p in after:
        a, b = p.crop((0, 0, PW, cut)), p.crop((0, cut, PW, p.height))
        c = Image.new("RGB", (PW * 2 + 12, max(a.height, b.height)), (90, 90, 96))
        c.paste(Image.new("RGB", (PW, c.height), BG), (0, 0))
        c.paste(Image.new("RGB", (PW, c.height), BG), (PW + 12, 0))
        c.paste(a, (0, 0))
        c.paste(b, (PW + 12, 0))
        cols.append(c)
    cols[0].save(OUT / "page-after-moving.webp", save_all=True, append_images=cols[1:], duration=1000 // FPS, loop=0,
                 quality=72, method=3)
    both = Image.new("RGB", (PW * 2 + 60, max(before[0].height, after[0].height) + 70), (95, 95, 102))
    for k, (name, im) in enumerate((("NOW", before[0]), ("NEW", after[N // 2]))):
        x = 20 + k * (PW + 20)
        centre(both, text(name, 4, F.WHITE, [INK, INK]), 8, x, PW)
        both.paste(Image.new("RGB", (PW, both.height - 70), BG), (x, 60))
        both.paste(im, (x, 60))
    both.save(OUT / "before-after.png")
    count = lambda md: len(re.sub(r"<[^>]+>|!\[[^\]]*\]\([^)]*\)|\]\([^)]*\)", " ", md).split())
    print("page heights", before[0].height, after[0].height)
    print("readme words", count((MOD / "README.md").read_text()))


if __name__ == "__main__":
    main()
