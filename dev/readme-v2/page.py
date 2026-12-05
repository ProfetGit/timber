#!/usr/bin/env python3
"""The picture-first Timber page (a draft: nothing live): one big clip, three full-width scenes, then plain facts.
  aseprite -b --script dev/readme-v2/page.lua
  python3 -B dev/readme-v2/page.py check | clips [quality] | preview | export"""
import shutil
import subprocess
import sys
import tempfile
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from PIL import Image, ImageFilter

import build as B

sys.path.insert(0, str(B.WS / "tools/Description-Kit/dev"))
import make_assets as M  # noqa: E402

OUT, ART, FPS = B.HERE / "out-page", B.HERE / "page", 60
TAKES = B.WS / "media/Showcase/out"
WIN, AT = (760, 428), (4, 4)
# name: take, start s, end s, crop (w, h, x, y) of the 1920x1080 take
CLIPS = {
    "hero": ("tp_hero", 0.75, 4.15, (1706, 960, 60, 0)),
    "giant": ("tp_giant", 1.1, 4.2, (1706, 960, 40, 60)),
    "chop": ("tp_chop", 0.9, 5.8, (1600, 901, 240, 150)),
    "house": ("tp_house", 0.45, 5.6, (1420, 800, 420, 200)),
}
HOLD = (18, 12)


def art(name):
    im = Image.open(ART / f"{name}.png").convert("RGBA")
    return im.resize((im.width * 2, im.height * 2), B.NEAREST)


def footage(name, every=1):
    take, a, b, (w, h, x, y) = CLIPS[name]
    with tempfile.TemporaryDirectory() as t:
        vf = f"crop={w}:{h}:{x}:{y},scale={WIN[0]}:{WIN[1]}:flags=lanczos"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", str(a), "-t", str(b - a), "-i",
                        str(TAKES / take / f"{take}.mp4"), "-vf", vf, f"{t}/%04d.png"], check=True)
        return [Image.open(p).convert("RGB") for p in sorted(Path(t).glob("*.png"))[::every]]


def framed(name, f, top):
    c = Image.new("RGBA", top.size, (0, 0, 0, 0))
    c.paste(f, AT)
    c.alpha_composite(top)
    return c


def encode(job):
    name, quality = job
    shots = footage(name)
    # a plain cut at the loop's seam, resting on both ends (a dissolve showed a ghost tree with a boxed patch)
    shots = [shots[0]] * HOLD[0] + shots + [shots[-1]] * HOLD[1]
    n = len(shots)
    top = art(name)
    frames = [framed(name, f, top) for f in shots]
    path = OUT / f"{name}.webp"
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=([17, 17, 16] * n)[:n], loop=0,
                   quality=quality, method=6)
    return name, n, path.stat().st_size


def clips(quality):
    total = 0
    with ProcessPoolExecutor(len(CLIPS)) as pool:
        for name, n, size in pool.map(encode, [(c, quality) for c in CLIPS]):
            total += size
            print(name, n, "frames", round(size / 1e6, 2), "MB", flush=True)
    top = art("settings")
    shot = Image.open(B.SETTINGS).convert("RGB").crop((80, 70, 1840, 1007)).resize((760, 404), B.SMOOTH)
    framed("settings", shot, top).save(OUT / "settings.webp", lossless=True)
    print("total clips", round(total / 1e6, 2), "MB")


def check():
    rows = []
    for name in CLIPS:
        shots = footage(name)
        rows.append([framed(name, shots[round(k * (len(shots) - 1) / 4)], art(name)) for k in range(5)])
    w, h = rows[0][0].size
    sheet = Image.new("RGB", (w * 5, h * len(rows)), B.BG)
    for r, row in enumerate(rows):
        for k, im in enumerate(row):
            sheet.paste(im, (k * w, r * h), im)
    sheet.resize((sheet.width // 2, sheet.height // 2), B.SMOOTH).save(OUT / "check.png")


def timeline(path):
    """An animation's frames resampled to 60 fps."""
    im = Image.open(path)
    out, due, t = [], 0.0, 0.0
    for i in range(getattr(im, "n_frames", 1)):
        im.seek(i)
        im.load()
        due += im.info.get("duration", 1000 / FPS)
        f = im.convert("RGBA")
        while t < due - 0.5:
            out.append(f)
            t += 1000 / FPS
    return out


def full(path):
    """The frame of an animation with the most drawn on it, for the page's still copies of other mods' art."""
    frames = timeline(path)
    return max(frames[::6], key=lambda f: f.convert("L").filter(ImageFilter.FIND_EDGES).resize((1, 1), Image.BOX).getpixel((0, 0)))


def blocks():
    M.SPR = B.HERE / "titles"

    def head(n):
        published = B.MOD / f"docs/desc/title-{n}.webp"
        if published.exists():
            return B.block(B.still(published))
        return B.block([M.up(M.compose_title("timber", M.PACKS["timber"], n)[0])])

    clip = lambda n: B.block(timeline(OUT / f"{n}.webp"))
    pic = lambda n: B.block([art(n)])
    gap = lambda h: [Image.new("RGBA", (B.PW, h), (0, 0, 0, 0))]
    tiles = [[full(B.WS / f"media/assets/promo/{n}.webp")] * B.N for n in ("veinminer", "tidy-pockets",
                                                                          "having-a-blast", "far-out-zoom")]
    small = lambda p: B.block([full(B.WS / f"media/assets/{p}.webp")], 0.7)
    return [
        B.block(timeline(B.MOD / "docs/banner.webp")), pic("tags"), clip("hero"),
        gap(14), head("features"), clip("giant"), clip("chop"), clip("house"), pic("also"),
        gap(14), head("server-friendly"), pic("facts"),
        gap(14), head("settings"), B.block(B.still(OUT / "settings.webp")),
        B.paragraph("**Install:** put the jar in the **mods** folder. Fabric and Quilt also need Fabric API."),
        B.paragraph("Don't run it with FallingTree or HT's TreeChop."),
        B.paragraph("[Full guide](#)  ·  [Enchanted Timber add-on](#)"),
        gap(14), head("more-from-profet"), B.block(B.grid(tiles)[:1], 0.72),
        small("kofi-banner"), small("bisecthosting-banner"),
        B.paragraph("The BisectHosting link is an affiliate link: 25% off your first month, and I get a small commission."),
        B.paragraph("Free on any server. Modpacks: credit Profet and link here. No re-uploading or selling. "
                    "[Full license](#)"),
    ]


def render(bl, i, y0=0, height=None):
    total = sum(b[0].height for b in bl) + 2 * B.PAD
    p = Image.new("RGB", (B.PW, height or total), B.BG)
    y = B.PAD - y0
    for b in bl:
        h = b[0].height
        if y + h > 0 and y < p.height:
            f = b[i % len(b)]
            p.paste(f, (0, y), f)
        y += h
    return p


def preview():
    bl = blocks()
    total = sum(b[0].height for b in bl) + 2 * B.PAD
    view = 900
    new = render(bl, 20)
    new.save(OUT / "page.png")
    old = B.page(B.readme_blocks((B.MOD / "README.md").read_text(), False))[0]
    both = Image.new("RGB", (B.PW * 2 + 60, max(old.height, new.height) + 70), (95, 95, 102))
    for k, (name, im) in enumerate((("NOW", old), ("NEW", new))):
        x = 20 + k * (B.PW + 20)
        B.centre(both, B.text(name, 4, B.F.WHITE, [B.INK, B.INK]), 8, x, B.PW)
        both.paste(Image.new("RGB", (B.PW, both.height - 70), B.BG), (x, 60))
        both.paste(im, (x, 60))
    both.save(OUT / "before-after.png")
    # a reader's scroll: rest on each screenful while its clips play, glide to the next
    stops, rest, glide = [], 270, 75
    y = 0
    while y < total - view:
        stops.append(y)
        y += 620
    stops.append(total - view)
    path = []
    for k, s in enumerate(stops):
        path += [s] * rest
        if k + 1 < len(stops):
            for j in range(1, glide + 1):
                u = j / glide
                path.append(round(s + (stops[k + 1] - s) * u * u * (3 - 2 * u)))
    enc = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s",
                            f"{B.PW}x{view}", "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-crf", "20", "-pix_fmt",
                            "yuv420p", str(OUT / "scroll.mp4")], stdin=subprocess.PIPE)
    for i, y in enumerate(path):
        enc.stdin.write(render(bl, i, y, view).tobytes())
    enc.stdin.close()
    assert enc.wait() == 0
    print("page heights: now", old.height, "new", new.height, "| scroll", round(len(path) / FPS, 1), "s")


def export():
    """The pictures the live page loads: Timber's into docs/ (pushed with the mod), the other mods' stills into assets."""
    dst, assets = B.MOD / "docs/page", B.WS / "media/assets"
    dst.mkdir(exist_ok=True)
    for n in ("tags", "also", "facts"):
        art(n).save(dst / f"{n}.webp", lossless=True)
    for n in (*CLIPS, "settings"):
        shutil.copyfile(OUT / f"{n}.webp", dst / f"{n}.webp")
    M.SPR = B.HERE / "titles"
    M.up(M.compose_title("timber", M.PACKS["timber"], "server-friendly")[0]).save(
        B.MOD / "docs/desc/title-server-friendly.webp", lossless=True)
    for n in ("promo/veinminer", "promo/tidy-pockets", "promo/having-a-blast", "promo/far-out-zoom", "kofi-banner",
              "bisecthosting-banner"):
        full(assets / f"{n}.webp").save(assets / f"{n}-still.webp", lossless=True)
    for f in sorted([*dst.glob("*.webp"), *assets.rglob("*-still.webp")]):
        print(f.relative_to(B.WS), f.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True)
    mode = sys.argv[1]
    if mode == "check":
        check()
    elif mode == "clips":
        clips(int(sys.argv[2]) if len(sys.argv) > 2 else 30)
    elif mode == "export":
        export()
    else:
        preview()
