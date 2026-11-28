package io.github.profetgit.vanillatimber.selftest;

import io.github.profetgit.profetsettings.CrashPrompt;
import io.github.profetgit.profetsettings.MenuButton;
import io.github.profetgit.profetsettings.ModDef;
import io.github.profetgit.profetsettings.Preview;
import io.github.profetgit.profetsettings.ProfetSettings;
import io.github.profetgit.profetsettings.ProfetSettingsScreen;
import io.github.profetgit.profetsettings.Setting;
import io.github.profetgit.vanillatimber.Timber;
import io.github.profetgit.vanillatimber.client.ConfigHook;
import io.github.profetgit.vanillatimber.client.TimberScreen;
import io.github.profetgit.vanillatimber.client.ui.TimberSettings;
import io.github.profetgit.vanillatimber.server.Config;
import io.github.profetgit.vanillatimber.server.Config.Key;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.Identifier;

// Scene "ui" (only when named; run at 1920x1080): Timber in the shared Profet settings screen. Every option through the
// real mouse, the file written, presets, Cancel, the operator and read-only modes, every preview at fixed moments, the
// bug report modal (never sent: the endpoint is cleared).
final class UiScenes {
    private static final String KEYS = "chops chop_curve sneak protect animation style land_blocks drops knockback trunk_damage replant "
        + "require_axe durability max_logs max_blocks radius feedback display_cap slice_ms";
    private static final String SWITCHES = "chops protect animation knockback replant require_axe durability feedback";

    private UiScenes() {}

    static void add(Script s) {
        s.run(mc -> {
                reset();
                gui(mc, 2);
            })
            .waitTicks(10)
            .check("ui: fonts, icon and language load", mc -> {
                for (String path : new String[] {"profet_settings:font/five.ttf", "profet_settings:textures/gui/sprites/golem.png", "vanilla_timber:icon.png",
                    "vanilla_timber:textures/gui/preview/glow.png", "vanilla_timber:preview/swing.json"}) {
                    if (mc.getResourceManager().getResource(Identifier.tryParse(path)).isEmpty()) return "missing " + path;
                }
                for (String key : new String[] {"profet_settings.ui.done", "vanilla_timber.config.chops", "vanilla_timber.preview.off.animation", "vanilla_timber.preset.chop"}) {
                    if (net.minecraft.client.resources.language.I18n.get(key).equals(key)) return "untranslated " + key;
                }
                return null;
            });
        //? if fabric {
        s.run(mc -> mc.gui.setScreen(new PauseScreen(true))).waitTicks(15)
            .check("ui: the Game Menu has exactly one golem button", mc -> golems(mc).size() == 1 ? null : "golem buttons: " + golems(mc).size())
            .run(mc -> {
                Button b = golems(mc).get(0);
                click(mc, b.getX() + 10, b.getY() + 10);
            })
            .waitTicks(30)
            .check("ui: the golem button opens the hub", mc -> ProfetSettings.isScreen(mc.gui.screen()) ? null : "screen " + mc.gui.screen());
        //?}
        menuButton(s);
        s.run(mc -> mc.gui.setScreen(ConfigHook.create(null))).waitTicks(30)
            .check("ui: the config button opens the hub on Timber", mc -> hub(mc).debugSelected().id.equals(Timber.ID) ? null : "selected " + hub(mc).debugSelected().id)
            .check("ui: singleplayer edits the config file", mc -> TimberSettings.lastMode == TimberScreen.Mode.LOCAL ? null : "mode " + TimberSettings.lastMode)
            .check("ui: every option is listed with a label and a description", mc -> {
                List<String> keys = new ArrayList<>();
                for (Setting o : hub(mc).debugSelected().all()) {
                    keys.add(o.key);
                    if (o.label.startsWith("vanilla_timber.") || o.desc.isBlank() || o.desc.startsWith("vanilla_timber.")) return "untranslated " + o.key;
                }
                return String.join(" ", keys).equals(KEYS) ? null : "keys " + keys;
            });
        for (int gs : new int[] {2, 3, 4}) {
            s.run(mc -> {
                    gui(mc, gs);
                    mc.gui.setScreen(ConfigHook.create(null));
                })
                .waitTicks(30)
                .run(mc -> SelfTest.record("ui layout gs" + gs, true, hub(mc).debugLayout()));
            capture(s, "ui-gs" + gs + "-a-top");
            s.run(mc -> hub(mc).debugScroll(100000)).waitTicks(30);
            capture(s, "ui-gs" + gs + "-b-end");
        }
        s.run(mc -> {
                gui(mc, 2);
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(30);
        previews(s);
        presetPreviews(s);
        s.run(mc -> Preview.debugTime = -1);
        controls(s);
        cancel(s);
        modes(s);
        bugReport(s);
        crashPrompt(s);
        s.run(mc -> {
            reset();
            TimberSettings.forced = null;
            mc.gui.setScreen(null);
        });
    }

    // ---- previews ----

    private static void previews(Script s) {
        String only = System.getProperty("vanilla_timber.selftest.pv", "");
        for (String[] p : PREVIEWS) {
            boolean film = p[1].equals("landfilm");
            if ((film || !only.isEmpty()) && !java.util.Arrays.asList(only.split("[,+]")).contains(p[1])) continue;
            String[] t = p[3].split(" ");
            int[] times = new int[t.length];
            for (int i = 0; i < t.length; i++) times[i] = Integer.parseInt(t[i]);
            if (!p[4].isEmpty()) s.run(mc -> set(p[4]));
            preview(s, p[0], film ? "land" : p[1], film ? "-film" : p[2], times);
            if (!p[4].isEmpty()) s.run(mc -> reset());
        }
    }

    private static final String FILM = java.util.stream.IntStream.rangeClosed(0, 118).mapToObj(i -> String.valueOf(1300 + i * 33)).collect(java.util.stream.Collectors.joining(" "));

    // {setting row, preview kind, suffix, ms..., config "key=value,..." for the variant}
    private static final String[][] PREVIEWS = {
        {"animation", "fall", "", "0 400 700 950 1100 1250 1400 1550 1700 1900 2200 2600 3200", ""},
        {"style", "fall", "-poof", "950 1250 1500 1700 1800 1900 2000 2200 2600", "style=1"},
        {"animation", "fall", "-instant", "700 1000 1100 1200 1400 2000", "animation=0"},
        {"land_blocks", "land", "-off", "1700", ""},
        {"land_blocks", "land", "", "1500 1900 2400 3000 3600 4200 4800", "land_blocks=60"},
        {"land_blocks", "land", "-all", "3600 4800", "land_blocks=100"},
        // every 33 ms of the stays-fallen fall, for a frame-by-frame sheet (pv=landfilm)
        {"land_blocks", "landfilm", "", FILM, "land_blocks=60"},
        {"drops", "drops", "", "1600 2000 2600", ""},
        {"drops", "drops", "-player", "1600 2000 2600", "drops=1"},
        {"replant", "replant", "-off", "3600", ""},
        {"replant", "replant", "", "3300 3600 4000", "replant=1"},
        {"knockback", "knock", "", "950 1500 1700 1900 2200 2600", ""},
        {"knockback", "knock", "-dense", "1700 1733 1766 1799 1832 1865 1898 1931 1964 1997 2030 2063 2096 2129 2162 2195", ""},
        {"animation", "fall", "-dense", "1850 1883 1916 1949 1982 2015 2048 2081 2114 2147 2180 2213 2246 2279 2312 2345 2378 2411 2444 2477 2510 2543 2576 2609 2642", ""},
        {"knockback", "knock", "-off", "1700 1900", "knockback=0"},
        {"trunk_damage", "knock", "-kill", "1700 1900 2400 2800", "trunk_damage=20"},
        {"durability", "durability", "", "500 950 1100 1500", ""},
        {"durability", "durability", "-off", "950 1100", "durability=0"},
        {"chops", "chop", "-off", "700 1200", ""},
        {"chops", "chop", "", "500 800 1200 1700 2200 2700 3300 3600 4000 4600", "chops=1"},
        {"chop_curve", "chop", "-few", "2200 3000", "chops=1,chop_curve=1"},
        {"sneak", "sneak", "", "100 800 1100 2000 4300 4600 5000 5600 6500", ""},
        {"sneak", "sneak", "-sneakfells", "800 1100 2000 4600 5600 6500", "sneak=1"},
        {"require_axe", "tool", "", "1100 2000 4600 5600 6500", ""},
        {"require_axe", "tool", "-off", "4600 5600 6500", "require_axe=0"},
        {"protect", "protect", "", "50 350 700 1100 1600 2200 2600 3200 3900 4700 5500", ""},
        {"protect", "protect", "-off", "700 1600 2200 2600 2900 3200 3900 4700 5500", "protect=0"},
        {"feedback", "feedback", "", "1500 1900", ""},
        {"feedback", "feedback", "-off", "1500", "feedback=0"},
    };

    // every Quick setup button shows its own scene, played with that preset's values
    private static final String[][] PRESET_PREVIEWS = {
        {"0", "default", "950 1900 2600"}, {"1", "chop", "1200 2700 4600"}, {"2", "tidy", "1900 2600 4000"},
        {"3", "fallen", "1900 3600 4800"}, {"4", "instant", "700 1100"},
    };

    private static void presetPreviews(Script s) {
        String only = System.getProperty("vanilla_timber.selftest.pv", "");
        if (!only.isEmpty() && !java.util.Arrays.asList(only.split("[,+]")).contains("presets")) return;
        for (String[] p : PRESET_PREVIEWS) {
            int i = Integer.parseInt(p[0]);
            String[] t = p[2].split(" ");
            s.run(mc -> {
                    mc.gui.setScreen(ConfigHook.create(null));
                    Preview.debugTime = Integer.parseInt(t[0]);
                })
                .waitTicks(20)
                .run(mc -> hub(mc).debugScroll(0))
                .waitTicks(6)
                .run(mc -> {
                    int[] pt = hub(mc).debugPresetPoint(i);
                    hub(mc).debugHover(pt[0], pt[1]);
                })
                .waitTicks(12)
                .check("ui: Quick setup " + p[1] + " shows its own preview", mc -> ("preset." + p[1]).equals(hub(mc).debugPreviewKind()) ? null : "preview " + hub(mc).debugPreviewKind())
                .check("ui: Quick setup " + p[1] + " has its plain-words note", mc -> {
                    String n = hub(mc).debugPreviewNote();
                    return n != null && !n.isBlank() && !n.matches(".*\\d.*") ? null : "note " + n;
                });
            for (String tt : t) {
                s.run(mc -> Preview.debugTime = Integer.parseInt(tt)).waitTicks(3);
                capture(s, "ui-pv-preset-" + p[1] + "-" + tt);
            }
        }
    }

    private static void preview(Script s, String key, String kind, String suffix, int... times) {
        s.run(mc -> {
                mc.gui.setScreen(ConfigHook.create(null));
                Preview.debugTime = times[0];
            })
            .waitTicks(20)
            .run(mc -> hub(mc).debugRevealRow(key))
            .waitTicks(4)
            .run(mc -> {
                Setting o = hub(mc).debugSelected().find(key);
                int[] p = hub(mc).debugPoint(key, o.kind == Setting.Kind.BOOL ? -1f : 0.5f);
                hub(mc).debugHover(p[0], p[1]);
            })
            .waitTicks(12)
            .check("ui: " + key + " shows the " + kind + " preview" + suffix, mc -> kind.equals(hub(mc).debugPreviewKind()) ? null : "preview " + hub(mc).debugPreviewKind());
        for (int t : times) {
            s.run(mc -> Preview.debugTime = t).waitTicks(3);
            capture(s, "ui-pv-" + kind + suffix + "-" + t);
        }
    }

    // ---- every control through the real mouse ----

    private static void controls(Script s) {
        s.run(mc -> mc.gui.setScreen(ConfigHook.create(null))).waitTicks(20);
        for (String key : SWITCHES.split(" ")) {
            Key k = Key.of(key);
            int[] was = new int[1];
            s.run(mc -> was[0] = Config.get(k));
            click(s, key, -1f);
            s.check("ui: the " + key + " switch changes the option and the file", mc -> Config.get(k) == 1 - was[0]
                && file().contains("\"" + key + "\":" + (1 - was[0])) ? null : "value " + Config.get(k) + " file " + file());
            click(s, key, -1f);
            s.check("ui: the " + key + " switch changes it back", mc -> Config.get(k) == was[0] ? null : "stuck at " + Config.get(k));
        }
        click(s, "sneak", 1f);
        click(s, "sneak", 1f);
        s.check("ui: the sneaking choice picks Always fell and saves it", mc -> Config.get(Key.SNEAK) == 2 && file().contains("\"sneak\":2") ? null : "sneak " + Config.get(Key.SNEAK));
        click(s, "style", 1f);
        s.check("ui: the style choice picks Poof", mc -> Config.get(Key.STYLE) == 1 && file().contains("\"style\":1") ? null : "style " + Config.get(Key.STYLE));
        click(s, "trunk_damage", 1f);
        s.check("ui: the trunk damage slider reaches 20 and is saved", mc -> Config.get(Key.TRUNK_DAMAGE) == 20 && file().contains("\"trunk_damage\":20") ? null : "damage " + Config.get(Key.TRUNK_DAMAGE));
        click(s, "land_blocks", 0f);
        s.check("ui: the stays-fallen slider reaches 0", mc -> Config.get(Key.LAND_BLOCKS) == 0 ? null : "land " + Config.get(Key.LAND_BLOCKS));
        s.run(mc -> hub(mc).debugRevealRow("max_logs")).waitTicks(4).run(mc -> {
                int[] a = hub(mc).debugPoint("max_logs", 0f), b = hub(mc).debugPoint("max_logs", 1f);
                hub(mc).debugPress(a[0], a[1]);
                hub(mc).debugDrag(b[0] + 30, b[1]);
                hub(mc).debugRelease(b[0] + 30, b[1]);
            })
            .waitTicks(20)
            .check("ui: a slider drag reaches the maximum and is saved", mc -> Config.get(Key.MAX_LOGS) == Key.MAX_LOGS.max
                && file().contains("\"max_logs\":" + Key.MAX_LOGS.max) ? null : "max_logs " + Config.get(Key.MAX_LOGS));
        capture(s, "ui-c-changed-row");
        s.run(mc -> press(mc, hub(mc).debugReset("max_logs"))).waitTicks(10)
            .check("ui: the reset arrow restores max logs", mc -> Config.get(Key.MAX_LOGS) == Key.MAX_LOGS.def ? null : "max_logs " + Config.get(Key.MAX_LOGS))
            .run(mc -> hub(mc).debugScroll(0)).waitTicks(10);
        preset(s, 1, "Chop mode", () -> Config.get(Key.CHOPS) == 1 && Config.get(Key.STYLE) == 0 && Config.get(Key.SNEAK) == 0);
        preset(s, 2, "Tidy", () -> Config.get(Key.CHOPS) == 0 && Config.get(Key.REPLANT) == 1 && Config.get(Key.DROPS) == 1);
        preset(s, 3, "Stays fallen", () -> Config.get(Key.LAND_BLOCKS) == 60 && Config.get(Key.REPLANT) == 0);
        preset(s, 4, "Instant", () -> Config.get(Key.ANIMATION) == 0 && Config.get(Key.LAND_BLOCKS) == 0);
        capture(s, "ui-d-preset-instant");
        preset(s, 0, "Default", () -> {
            for (Key k : Key.values()) if (Config.get(k) != k.def) return false;
            return true;
        });
        s.check("ui: the tools list survives the screen", mc -> file().contains("\"tools\":[") ? null : file())
            .run(mc -> press(mc, hub(mc).debugDone())).waitTicks(10)
            .check("ui: Done closes the screen", mc -> mc.gui.screen() == null ? null : "screen " + mc.gui.screen());
    }

    private static void preset(Script s, int index, String name, java.util.function.BooleanSupplier want) {
        s.run(mc -> hub(mc).debugScroll(0)).waitTicks(6)
            .run(mc -> press(mc, hub(mc).debugPreset(index))).waitTicks(20)
            .check("ui: Quick setup " + name, mc -> want.getAsBoolean() ? null : "config " + file());
    }

    private static void cancel(Script s) {
        String[] opening = new String[1];
        s.run(mc -> {
                set("trunk_damage=6,replant=1");
                opening[0] = values();
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(30);
        for (String key : SWITCHES.split(" ")) click(s, key, -1f);
        click(s, "radius", 1f);
        s.check("ui: options changed before Cancel", mc -> !opening[0].equals(values()) ? null : "nothing changed")
            .run(mc -> press(mc, hub(mc).debugCancel())).waitTicks(15)
            .check("ui: Cancel puts every option back", mc -> opening[0].equals(values()) ? null : "now " + values() + " was " + opening[0])
            .check("ui: Cancel writes the old values to the file", mc -> file().contains("\"trunk_damage\":6") && file().contains("\"replant\":1") ? null : file())
            .check("ui: Cancel closes the screen", mc -> mc.gui.screen() == null ? null : "screen " + mc.gui.screen())
            .run(mc -> reset());
    }

    // a server operator's values go out as /timber config commands; a player who isn't one can't change anything
    private static void modes(Script s) {
        s.run(mc -> {
                TimberSettings.forced = TimberScreen.Mode.READ_ONLY;
                TimberSettings.applied.clear();
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(20);
        click(s, "chops", -1f);
        s.check("ui: read-only: a click changes nothing", mc -> Config.get(Key.CHOPS) == 0 && TimberSettings.applied.isEmpty() ? null : "applied " + TimberSettings.applied)
            .check("ui: read-only: the rows are locked with a note about operators", mc -> {
                String n = hub(mc).debugSelected().lockedNote();
                return n != null && n.toLowerCase().contains("operator") ? null : "note " + n;
            });
        capture(s, "ui-g-read-only");
        // the client's copy of the server values must say replant is off before the operator clicks it
        s.run(mc -> mc.gui.setScreen(null))
            .server(server -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "timber config replant 0"))
            .until("ui: the server's settings reach the client", 100, mc -> {
                var r = io.github.profetgit.vanillatimber.client.ChopClient.server();
                return r != null && r.get("replant", -1) == 0;
            })
            .run(mc -> {
                TimberSettings.forced = TimberScreen.Mode.OPERATOR;
                TimberSettings.applied.clear();
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(20);
        click(s, "replant", -1f);
        s.check("ui: operator: a switch sends /timber config", mc -> TimberSettings.applied.contains("replant=1") ? null : "applied " + TimberSettings.applied)
            .until("ui: the command reaches the server", 100, mc -> Config.get(Key.REPLANT) == 1)
            .check("ui: operator: the switch shows the new value", mc -> hub(mc).debugSelected().find("replant").getBool() ? null : "switch still off");
        click(s, "replant", -1f);
        s.until("ui: operator: and back", 100, mc -> Config.get(Key.REPLANT) == 0)
            .run(mc -> {
                TimberSettings.forced = null;
                mc.gui.setScreen(null);
                reset();
            });
    }

    // ---- the bug report (never sent) ----

    private static void bugReport(Script s) {
        List<java.net.URI> opened = new ArrayList<>();
        @SuppressWarnings("unchecked")
        java.util.function.Consumer<java.net.URI>[] prev = new java.util.function.Consumer[1];
        s.run(mc -> {
                gui(mc, 2);
                ProfetSettings.debugResetBugState();
                // never file real issues from tests
                ProfetSettings.reportEndpoint = "";
                prev[0] = ProfetSettings.uriOpener;
                ProfetSettings.uriOpener = opened::add;
                opened.clear();
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(20)
            .check("bug: Report bug button is shown for Timber", mc -> hub(mc).debugBugButton() != null ? null : "no button")
            .run(mc -> press(mc, hub(mc).debugBugButton()))
            .waitTicks(20)
            .check("bug: clicking Report bug opens the modal", mc -> hub(mc).debugBugModalOpen() ? null : "modal did not open");
        capture(s, "ui-bug-modal");
        s.run(mc -> {
                int[] tp = hub(mc).debugBugTitle();
                click(mc, tp[0], tp[1]);
                for (char ch : "Tree floats".toCharArray()) UiInput.type(mc, ch);
                int[] dp = hub(mc).debugBugDesc();
                click(mc, dp[0], dp[1]);
                for (char ch : "A birch stays up.".toCharArray()) UiInput.type(mc, ch);
            })
            .waitTicks(10)
            .check("bug: body has Timber, the version, the settings and the typed text", mc -> {
                String body = hub(mc).debugBugBody();
                if (!body.contains("Timber")) return "missing mod name";
                if (!body.contains(UiInput.versionName())) return "missing MC version";
                if (!body.contains("## Settings")) return "missing settings section";
                if (!body.contains("A birch stays up.")) return "missing typed description";
                String home = System.getProperty("user.home", "");
                return !home.isEmpty() && body.contains(home) ? "home path leaked" : null;
            })
            .run(mc -> press(mc, hub(mc).debugBugSend()))
            .waitTicks(10)
            .check("bug: with no endpoint, Open on GitHub opens a pre-filled Timber issue", mc -> {
                ProfetSettings.uriOpener = prev[0];
                if (opened.size() != 1) return "opened " + opened.size();
                String u = opened.get(0).toString();
                return u.startsWith("https://github.com/ProfetGit/timber/issues/new?") && u.contains("Tree%20floats") ? null : "url " + u;
            })
            .run(mc -> UiInput.escape(hub(mc)))
            .waitTicks(10)
            .check("bug: Escape closes the modal", mc -> !hub(mc).debugBugModalOpen() ? null : "still open")
            .run(mc -> {
                ProfetSettings.debugResetBugState();
                mc.gui.setScreen(null);
            });
    }

    // ---- the golem button on the Game Menu ----

    private static void menuButton(Script s) {
        s.check("menu: vanilla 1.21 layout, beside the lowest half-width row", mc -> placed(menu(), MenuButton.AUTO, 346, 162, false))
            .check("menu: another mod's button there, the golem goes elsewhere", mc -> {
                List<MenuButton.Box> b = menu();
                b.add(new MenuButton.Box(346, 162, 20, 20));
                MenuButton.Spot at = MenuButton.place(MenuButton.AUTO, 480, 270, b, true);
                if (at.x() == 346 && at.y() == 162) return "covers it";
                return at.y() == 162 && MenuButton.free(new MenuButton.Box(at.x(), at.y(), 20, 20), 480, 270, b) ? null : "spot " + at;
            })
            .check("menu: joins the game's icon row", mc -> {
                List<MenuButton.Box> b = menu();
                for (int i = 0; i < 4; i++) b.add(new MenuButton.Box(196 + 24 * i, 214, 20, 20));
                return placed(b, MenuButton.AUTO, 280, 214, true);
            })
            .check("menu: one small button beside a row is not an icon row", mc -> {
                List<MenuButton.Box> b = menu();
                b.add(new MenuButton.Box(110, 114, 20, 20));
                return placed(b, MenuButton.AUTO, 346, 162, false);
            })
            // issue #14: two mod buttons left of the rows and Field Guide's left of Disconnect read as an icon row and were shoved
            .check("menu: scattered small buttons are left alone", mc -> {
                List<MenuButton.Box> b = menu();
                for (int y : new int[] {114, 138, 186}) b.add(new MenuButton.Box(114, y, 20, 20));
                return placed(b, MenuButton.AUTO, 346, 162, false);
            })
            .check("menu: corner choices", mc -> {
                String e = placed(menu(), MenuButton.TOP_LEFT, 4, 4, false);
                if (e == null) e = placed(menu(), MenuButton.TOP_RIGHT, 456, 4, false);
                if (e == null) e = placed(menu(), MenuButton.BOTTOM_LEFT, 4, 246, false);
                if (e == null) e = placed(menu(), MenuButton.BOTTOM_RIGHT, 456, 246, false);
                List<MenuButton.Box> taken = menu();
                taken.add(new MenuButton.Box(4, 4, 20, 20));
                if (e == null) e = placed(taken, MenuButton.TOP_LEFT, 28, 4, false);
                return e;
            })
            .check("menu: hidden places nothing", mc -> MenuButton.place(MenuButton.HIDDEN, 480, 270, menu(), true) == null ? null : "placed");
        for (int gs : new int[] {2, 3, 4}) {
            s.run(mc -> {
                    MenuButton.set(MenuButton.AUTO);
                    gui(mc, gs);
                    mc.gui.setScreen(new PauseScreen(true));
                })
                .waitTicks(15)
                .check("menu: gs" + gs + ": one golem button that covers no other button", mc -> golems(mc).size() != 1 ? "golem buttons: " + golems(mc).size() : covered(mc));
            capture(s, "ui-menu-gs" + gs);
        }
        // a mod that adds its button after ours: whatever lands on the golem, the golem moves on the next frame
        int[] was = new int[2];
        s.run(mc -> {
                gui(mc, 2);
                mc.gui.setScreen(new PauseScreen(true));
            })
            .waitTicks(15)
            .run(mc -> {
                Button g = golems(mc).get(0);
                was[0] = g.getX();
                was[1] = g.getY();
                for (var w : mc.gui.screen().children()) {
                    if (w instanceof Button b && b != g && b.getWidth() == 98) {
                        b.setX(g.getX());
                        b.setY(g.getY());
                        return;
                    }
                }
                for (var w : mc.gui.screen().children()) {
                    if (w instanceof Button b && b != g && b.getWidth() == 20) {
                        b.setX(g.getX());
                        b.setY(g.getY());
                        return;
                    }
                }
                throw new IllegalStateException("no button to move");
            })
            .waitTicks(10)
            .check("menu: covered later, the golem moves to a free spot", mc -> {
                Button g = golems(mc).get(0);
                return g.getX() == was[0] && g.getY() == was[1] ? "did not move" : covered(mc);
            });
        capture(s, "ui-menu-moved");
        s.run(mc -> {
                MenuButton.set(MenuButton.TOP_LEFT);
                mc.gui.setScreen(new PauseScreen(true));
            })
            .waitTicks(15)
            .check("menu: Top left puts it in the corner", mc -> {
                Button g = golems(mc).get(0);
                return g.getX() == 4 && g.getY() == 4 ? null : g.getX() + "," + g.getY();
            })
            .run(mc -> {
                MenuButton.set(MenuButton.AUTO);
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(30)
            .check("menu: the option is listed but is not one of Timber's", mc -> {
                ModDef m = hub(mc).debugSelected();
                boolean listed = m.groups.stream().anyMatch(g -> g.items().stream().anyMatch(o -> o.key.equals(MenuButton.KEY)));
                return listed && m.find(MenuButton.KEY) == null ? null : "listed " + listed;
            });
        click(s, MenuButton.KEY, 1f);
        s.check("menu: a click changes the saved spot and no Timber setting", mc -> MenuButton.get() != MenuButton.AUTO && hub(mc).debugSelected().changedCount() == 0 ? null
            : "spot " + MenuButton.get() + " changed " + hub(mc).debugSelected().changedCount());
        capture(s, "ui-menu-option");
        s.run(mc -> press(mc, hub(mc).debugCancel())).waitTicks(15)
            .check("menu: Cancel puts the spot back", mc -> MenuButton.get() == MenuButton.AUTO ? null : "spot " + MenuButton.get())
            .run(mc -> {
                mc.gui.setScreen(null);
                gui(mc, 2);
            });
    }

    // a 480x270 Game Menu as before the icon row: two full-width buttons and two rows of halves
    private static List<MenuButton.Box> menu() {
        List<MenuButton.Box> b = new ArrayList<>();
        b.add(new MenuButton.Box(138, 66, 204, 20));
        for (int y : new int[] {90, 114, 138, 162}) {
            b.add(new MenuButton.Box(138, y, 98, 20));
            b.add(new MenuButton.Box(244, y, 98, 20));
        }
        b.add(new MenuButton.Box(138, 186, 204, 20));
        return b;
    }

    private static String placed(List<MenuButton.Box> others, int choice, int x, int y, boolean joins) {
        MenuButton.Spot s = MenuButton.place(choice, 480, 270, others, true);
        return s != null && s.x() == x && s.y() == y && s.joinsRow() == joins ? null : "choice " + choice + ": " + s;
    }

    private static String covered(Minecraft mc) {
        Button g = golems(mc).get(0);
        for (var w : mc.gui.screen().children()) {
            if (w != g && w instanceof Button b && b.visible && g.getX() < b.getX() + b.getWidth() && b.getX() < g.getX() + 20
                && g.getY() < b.getY() + b.getHeight() && b.getY() < g.getY() + 20) {
                return "golem " + g.getX() + "," + g.getY() + " covers a button at " + b.getX() + "," + b.getY();
            }
        }
        return null;
    }

    // ---- the title screen's crash prompt ----

    private static final String FRAME = "\tat net.minecraft.client.Minecraft.tick(Minecraft.java:1) ~[client.jar%23!/:?] "
        + "{re:mixin,pl:mixin:APP:vanilla_timber.mixins.json:MinecraftMixin from mod vanilla_timber,pl:mi\n";

    private static void crashPrompt(Script s) {
        java.nio.file.Path[] file = new java.nio.file.Path[1];
        s.run(mc -> {
                ProfetSettings.debugResetBugState();
                // another mod's crash on Forge: our name only in the mixin tags and the transformer audit
                crash(mc, file, "java.lang.NullPointerException: other\n" + FRAME
                    + "Transformer Audit:\n  net.minecraft.client.Minecraft\n    REASON: mixin\n"
                    + "    PLUGIN: mixin:APP:vanilla_timber.mixins.json:MinecraftMixin\n    PLUGIN: mixin:AFTER\n\n\n");
            })
            .check("crash: another mod's crash that lists our mixins is not offered", mc -> CrashPrompt.pending() ? "offered" : null)
            .run(mc -> {
                gui(mc, 2);
                mc.gui.setScreen(ConfigHook.create(null));
            })
            .waitTicks(20)
            .run(mc -> press(mc, hub(mc).debugBugButton()))
            .waitTicks(20)
            .check("crash: a hand-written report says the attached crash does not name Timber", mc -> {
                String body = hub(mc).debugBugBody();
                return body.contains("does not name") ? null : "no note";
            })
            .run(mc -> {
                UiInput.escape(hub(mc));
                mc.gui.setScreen(null);
                ProfetSettings.debugResetBugState();
                crash(mc, file, "java.lang.NullPointerException: ours\n"
                    + "\tat io.github.profetgit.vanillatimber.client.MeshFall.draw(MeshFall.java:1)\n\n");
                CrashPrompt.rescanForTest();
            })
            .check("crash: a crash in Timber's own code is offered", mc -> CrashPrompt.pending() ? null : "not offered")
            .run(mc -> {
                try {
                    Files.deleteIfExists(file[0]);
                } catch (IOException ignored) {}
                ProfetSettings.debugResetBugState();
            });
    }

    // a crash report from just before this session, replacing the one before it
    private static void crash(Minecraft mc, java.nio.file.Path[] file, String trace) {
        try {
            java.nio.file.Path dir = mc.gameDirectory.toPath().resolve("crash-reports");
            Files.createDirectories(dir);
            if (file[0] != null) Files.deleteIfExists(file[0]);
            file[0] = dir.resolve("crash-2000-01-01_00.00.0" + (trace.contains("ours") ? 2 : 1) + "-client.txt");
            Files.writeString(file[0], "---- Minecraft Crash Report ----\n// Test fixture\n\nTime: 2000-01-01\nDescription: Unexpected error\n\n" + trace
                + "A detailed walkthrough of the error, its code path and all known details is as follows:\n-- System Details --\n");
            long start = java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime();
            Files.setLastModifiedTime(file[0], java.nio.file.attribute.FileTime.fromMillis(start - 30_000));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- helpers ----

    private static void set(String kv) {
        for (String p : kv.split(",")) {
            String[] a = p.split("=");
            Config.set(Key.of(a[0]), Integer.parseInt(a[1]));
        }
    }

    private static void reset() {
        for (Key k : Key.values()) if (Config.get(k) != k.def) Config.set(k, k.def);
    }

    private static String values() {
        StringBuilder b = new StringBuilder();
        for (Key k : Key.values()) b.append(k.json).append('=').append(Config.get(k)).append(' ');
        return b.toString();
    }

    private static String file() {
        try {
            return Files.readString(Config.file()).replaceAll("\\s", "");
        } catch (IOException e) {
            return "";
        }
    }

    private static void gui(Minecraft mc, int scale) {
        mc.options.guiScale().set(scale);
        UiInput.resize(mc);
    }

    private static void capture(Script s, String name) {
        s.run(mc -> SelfTest.startCapture(name, 1)).until("ui: frame " + name + " written", 60, mc -> !SelfTest.capturing());
    }

    private static ProfetSettingsScreen hub(Minecraft mc) {
        return (ProfetSettingsScreen) mc.gui.screen();
    }

    private static List<Button> golems(Minecraft mc) {
        List<Button> out = new ArrayList<>();
        for (var w : mc.gui.screen().children()) if (w instanceof Button b && b.getClass().getSimpleName().equals("GolemButton")) out.add(b);
        return out;
    }

    private static void click(Minecraft mc, int guiX, int guiY) {
        UiInput.click(mc, guiX, guiY);
    }

    private static void click(Script s, String key, float frac) {
        s.run(mc -> hub(mc).debugRevealRow(key))
            .waitTicks(4)
            .run(mc -> {
                int[] p = hub(mc).debugPoint(key, frac);
                if (p == null) throw new IllegalStateException("no control for " + key);
                click(mc, p[0], p[1]);
            })
            .waitTicks(15);
    }

    private static void press(Minecraft mc, int[] p) {
        if (p == null) throw new IllegalStateException("nothing to press");
        hub(mc).debugPress(p[0], p[1]);
        hub(mc).debugRelease(p[0], p[1]);
    }

    @SuppressWarnings("unused")
    private static List<Object> values(ProfetSettingsScreen hub) {
        List<Object> out = new ArrayList<>();
        for (ModDef m : hub.debugMods()) if (m.id.equals(Timber.ID)) for (Setting o : m.all()) out.add(o.get.get());
        return out;
    }
}
