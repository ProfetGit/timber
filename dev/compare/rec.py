#!/usr/bin/env python3
"""The same fall filmed per version and loader: rec.py <mc[:loader],..> <on,off> [work dir]. Jars must be built. Videos land in
~/Videos/Timber versions/ (frames are picked by game time, 60 fps)."""
import bisect, re, subprocess, sys
from pathlib import Path

WS = Path(__file__).resolve().parents[4]
sys.path[:0] = [str(WS / "tools/Clients"), str(WS / "tools/ModTest")]
import clients, client

MOD = WS / "mods/Timber"
PROFILES = Path.home() / ".local/share/ModrinthApp/profiles"
PACK = PROFILES / "Fabric 26.3/shaderpacks/ComplementaryReimagined_r5.9.3.zip"
VIDEOS = Path.home() / "Videos/Timber versions"
TREE = __import__("os").environ.get("TREE", "f_fancy_oak")


def pack_options():
    txt = PACK.with_name(PACK.name + ".txt").read_text()
    for k, v in (("CLOUD_SHADOWS", "false"), ("CLOUD_STYLE_DEFINE", "0")):
        line = f"{k}={v}"
        txt = re.sub(rf"(?m)^{k}=.*$", line, txt) if re.search(rf"(?m)^{k}=", txt) else txt + f"\n{line}\n"
    return txt


def shader_mods(mc, loader):
    if loader == "forge" or (loader == "neoforge" and mc == "1.20.1"):
        seen = set()
        return [*clients.modrinth("oculus", mc, "forge", seen), *clients.modrinth("embeddium", mc, "forge", seen)]
    if loader == "fabric" and mc in ("26.3", "26.2"):
        mods = PROFILES / ("Fabric 26.3" if mc == "26.3" else "DH 26.2") / "mods"
        return [next(mods.glob(g)) for g in ("iris-fabric-*.jar", "sodium-fabric-*.jar")]
    return list(clients.modrinth("iris", mc, loader, set()))


def record(target, mode, work, label, extra):
    mc, _, loader = target.partition(":")
    loader = loader or "fabric"
    tag = mc if loader == "fabric" else f"{mc}-{loader}"
    ver = re.search(r"(?m)^mod\.version=(.+)$", (MOD / "gradle.properties").read_text()).group(1).strip()
    jar = MOD / f"versions/{mc}-{loader}/build/libs/vanilla_timber-{ver}+{mc}-{loader}.jar"
    out = work / f"{tag}-{mode}"
    shaders = mode == "on"
    r = client.run(mc=mc, loader=loader, out=out, game=work / f"game/{tag}-{mode}", mod_jars=[jar],
                   mods=shader_mods(mc, loader) if shaders else [],
                   props={"vanilla_timber.selftest": str(out), "vanilla_timber.selftest.mode": "full",
                          "vanilla_timber.selftest.scene": "compare", "vanilla_timber.selftest.groups": TREE, **extra},
                   options={"volume": 0.0, "render_distance": 8, "fps": 60}, width=960, height=540, timeout=600,
                   fabric_api_jar=loader == "fabric", shaders=PACK if shaders else None, shader_options=pack_options() if shaders else None,
                   label=f"timber-compare {tag} {mode}")
    print(tag, mode, r["status"], r.get("failed"), flush=True)
    rows = [(float(t), out / f"frames/compare/f{int(i):03d}.png")
            for i, t in (line.split() for line in (out / "times.txt").read_text().splitlines())]
    rows = [row for row in rows if row[1].exists()]
    ts = [row[0] - rows[0][0] for row in rows]
    who = mc if loader == "fabric" else f"{mc} {dict(forge='Forge', neoforge='NeoForge')[loader]}"
    name = VIDEOS / f"Minecraft {who} - shaders {mode.upper()}{label}.mp4"
    p = subprocess.Popen(["ffmpeg", "-v", "error", "-y", "-f", "image2pipe", "-framerate", "60", "-i", "-", "-c:v", "libx264",
                          "-crf", "16", "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(name)], stdin=subprocess.PIPE)
    for k in range(int(ts[-1] * 3)):
        p.stdin.write(rows[max(0, bisect.bisect_right(ts, k / 3 + 1e-6) - 1)][1].read_bytes())
    p.stdin.close()
    assert p.wait() == 0
    print("wrote", name, flush=True)


if __name__ == "__main__":
    work = Path(sys.argv[3] if len(sys.argv) > 3 else "/tmp/timber-compare")
    VIDEOS.mkdir(parents=True, exist_ok=True)
    for mc in sys.argv[1].split(","):
        for mode in sys.argv[2].split(","):
            record(mc, mode, work, " (fixed)", {})
