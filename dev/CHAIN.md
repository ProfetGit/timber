# Timber 2.0 build chain (2026-11-03)

The user asked for Timber 2.0 to be built "from start to finish without requiring me to intervene". The work runs as
a chain of sessions. An orchestrator session starts each link and reads only the start of each link's final message.
You are one link.

## Each link
1. Read `STATUS.md` (its `## Next` is your starting point), then `PRD.md` (the milestone rows in §13 and the sections
   they name), `CLAUDE.md`, and `dev/m1/DESIGN.md` while M1 is open.
   Workspace rules: `.claude/rules/mod-engineering.md`, `.claude/rules/mod-change-lanes.md`.
2. Work through the milestones in order (M1 → M7) and meet each exit check in PRD §13.
   - Commit locally after every step, with the identity from `git -C mods/Stage config user.name/user.email`.
   - Bump the version for every build you install.
   - Run ModTest as `python3 tools/ModTest/mt.py mods/Timber …` (plain `Timber` resolves to the frozen data pack).
3. Never wait for the user. Where the PRD asks for the user (a feel check, a verdict, a choice):
   - Feel checks and verdicts: make the stills, contact sheet or clip, run the `critic` agent on them, fix what it
     REJECTs, and add the item to `STATUS.md` `## Director review queue` (what to look at, the paths, the play
     command). Then go on.
   - Choices: make the call the PRD's defaults point to, and log it in `STATUS.md` `## Calls made without the user`
     (date, call, why).
   - The M1 GO/STOP rule is measurable: apply it exactly. On STOP, switch to the Lean variant as PRD §12 says, and
     record it in both sections.
4. Allowed: Gradle dependencies, Minecraft and loader toolchains (Fabric, NeoForge, Forge installers from their
   official mavens) and the test profiles' existing mods.
   Not allowed: third-party mod jars that aren't on disk (biome mods, claim mods, competitors). Use fixture mods or
   data packs inside the test setup instead, and put the real-mod hand test in the review queue.
5. Never push, upload, publish, edit store pages or post anything. M7 ends with the release lane green and every
   release artifact built (jars, README, CurseForge description body, changelog, 60 fps WebP clips), ready for the
   `release` skill. Stop there.
6. Heavy runs (over about 2 minutes, matrices, recordings) go through `wb job run` with a background `wb job wait`.
7. Keep your context lean, because each link ends at about 250k (links 1-6 each finished about one step). Hand big
   reads to subagents and keep only their conclusions: decompiled sources go to `mc-source`, probe TSVs, logs and
   frame dumps go to `Explore` or a short script that prints a summary. Never `cat` a big log, and read stills as
   one contact sheet. When a fix is planned and small, build it in the same link rather than writing it up.

## Ending your turn
- When your context passes about 250k tokens at a committed stopping point, or a milestone closes and you're past
  200k:
  1. update `STATUS.md` (`## Next` = the exact next step and anything half-known);
  2. update `dev/m1/DESIGN.md` or the milestone notes;
  3. commit;
  4. end your turn.
- Don't use the `handoff` skill and don't propose or start sessions; the orchestrator starts the next link.
- Your final message (and the wrap-up recap) must **begin** with one of these lines, because the orchestrator only
  sees the first 400 characters:
  - `CHAIN: continue <milestone.step>, <one-line state>`
  - `CHAIN: done` (M7 exit met, release artifacts ready)
  - `CHAIN: blocked <reason>` (only when nothing in your power moves it forward, e.g. a permission refusal)
