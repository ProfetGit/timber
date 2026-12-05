#!/usr/bin/env python3
"""The calm draft of the Timber description (not the live README), into out-clean/.
Run: aseprite -b --script dev/readme-v2/clean.lua && python3 -B dev/readme-v2/build_clean.py"""
import sys

from PIL import Image

import build as B

sys.path.insert(0, str(B.WS / "tools/Description-Kit/dev"))
import make_assets as M  # noqa: E402

OUT, ART = B.HERE / "out-clean", B.HERE / "clean"
N, PW, PAD, BG, S = B.N, B.PW, B.PAD, B.BG, 4
CARD, HERO, SHOT = (744, 420), (1520, 728), (1520, 808)


def art(name):
    im = Image.open(ART / f"{name}.png").convert("RGBA")
    return im.resize((im.width * S, im.height * S), B.NEAREST)


def framed(name, frames):
    top, out = art(name), []
    for f in frames:
        c = Image.new("RGBA", top.size, (0, 0, 0, 0))
        c.paste(f, (2 * S, 2 * S))
        c.alpha_composite(top)
        out.append(c)
    return out


def main():
    OUT.mkdir(exist_ok=True)
    takes, trailer = B.TAKES, B.TRAILER
    shots = {
        "any": B.clip(trailer, [(18.15, 19.1), (19.15, 20.1), (21.15, 22.1), (24.15, 25.1)], 0.74, CARD),
        "giants": B.clip(takes / "timber2_spruce/timber2_spruce.mp4", [(1.2, 5.2)], size=CARD),
        "builds": B.clip(trailer, [(36.2, 38.1), (32.2, 34.2)], 0.74, CARD),
        "bonk": B.preview(["knock-dense", "knock"], CARD),
        "chop": B.clip(takes / "timber21_oak/timber21_oak.mp4", [(0.6, 4.6)], size=CARD),
        "poof": B.clip(takes / "timber227_poof/timber227_poof.mp4", [(3.2, 7.2)], size=CARD),
        "stays": B.preview(["land", "land-all"], CARD),
        "replant": B.preview(["replant"], CARD),
    }
    moving = ("giants", "chop", "poof")
    still_at = {"any": 48, "builds": 0, "bonk": 20, "stays": -1, "replant": -1}
    cards = {n: framed(f"card_{n}", f if n in moving else [f[still_at[n]]]) for n, f in shots.items()}
    hero = framed("hero", B.clip(takes / "timber2_oak/timber2_oak.mp4", [(0.5, 4.5)], size=HERO))
    shot = Image.open(B.SETTINGS).convert("RGB").crop((80, 70, 1840, 1007)).resize(SHOT, B.SMOOTH)
    settings = framed("settings", [shot])
    for n, c in cards.items():
        B.save(OUT / f"card-{n}.webp", c)
    B.save(OUT / "hero.webp", hero)
    B.save(OUT / "settings.webp", settings)
    cards = {n: (c * N)[:N] for n, c in cards.items()}

    gap = lambda h: [Image.new("RGBA", (PW, h), (0, 0, 0, 0))]
    M.SPR = B.HERE / "titles"

    def head(n):
        """The kit's own section title: the published picture, or one composed the same way for a new heading."""
        published = B.MOD / f"docs/desc/title-{n}.webp"
        if published.exists():
            return B.block(B.still(published))
        return B.block([M.up(M.compose_title("timber", M.PACKS["timber"], n)[0])])
    row = lambda *n: B.block(B.grid([cards[k] for k in n]))
    tiles = [B.anim(B.WS / f"media/assets/promo/{n}.webp") for n in ("veinminer", "tidy-pockets", "having-a-blast",
                                                                      "far-out-zoom")]
    new = [
        B.block(B.anim(B.MOD / "docs/banner.webp")), B.block([art("tags")]), B.block(hero),
        gap(10), head("features"), row("any", "giants", "builds", "bonk"),
        gap(10), head("extras"), B.paragraph("All off until you turn them on."), row("chop", "poof", "stays", "replant"),
        gap(10), head("server-friendly"), B.block([art("facts")]),
        gap(10), head("settings"), B.block(settings),
        B.paragraph("**Install:** put the jar in the **mods** folder. Fabric and Quilt also need Fabric API."),
        B.paragraph("Don't run it with FallingTree or HT's TreeChop.  ·  [Enchanted Timber add-on](#)"),
        gap(10), head("more-from-profet"), B.block(B.grid(tiles)),
        B.block(B.still(B.WS / "media/assets/kofi-banner.webp")),
        B.block(B.still(B.WS / "media/assets/bisecthosting-banner.webp")),
        B.paragraph("Free on any server. Modpacks: credit Profet and link here. No re-uploading or selling. "
                    "[Full license](#)"),
    ]
    old = B.readme_blocks((B.MOD / "README.md").read_text(), False)
    after, before = B.page(new), B.page(old)
    after[N // 2].save(OUT / "page-after.png")
    cut, y = 0, PAD
    for b in new:
        if y + b[0].height / 2 > after[0].height / 2:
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
    cols[0].save(OUT / "page-after-moving.webp", save_all=True, append_images=cols[1:], duration=1000 // B.FPS, loop=0,
                 quality=80, method=3)
    cols[N // 2].save(OUT / "page-columns.png")
    print("page heights", before[0].height, after[0].height)


if __name__ == "__main__":
    main()
