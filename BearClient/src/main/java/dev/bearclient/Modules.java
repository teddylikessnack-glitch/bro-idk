package dev.bearclient;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class Modules {
    private Modules() {}

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String[] DIRS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    private static void add(Module m) { ModuleManager.ALL.add(m); }

    // ---------- helpers for option-based performance modules ----------

    static final class Tweak<T> {
        private final Function<Options, OptionInstance<T>> getter;
        private final Function<T, T> chooser; // current value -> value to apply
        private T saved;

        Tweak(Function<Options, OptionInstance<T>> getter, Function<T, T> chooser) {
            this.getter = getter;
            this.chooser = chooser;
        }

        void apply(Options o) {
            OptionInstance<T> opt = getter.apply(o);
            if (opt == null) return; // option doesn't exist in this Minecraft version
            saved = opt.get();
            opt.set(chooser.apply(saved));
        }

        void restore(Options o) {
            if (saved != null) {
                OptionInstance<T> opt = getter.apply(o);
                if (opt != null) opt.set(saved);
                saved = null;
            }
        }
    }

    static <T> Tweak<T> tweak(Function<Options, OptionInstance<T>> getter, Function<T, T> chooser) {
        return new Tweak<>(getter, chooser);
    }

    /** Sets an enum option to the constant with the given name (keeps the current value if it doesn't exist). */
    static <E extends Enum<E>> Tweak<E> enumTweak(Function<Options, OptionInstance<E>> getter, String name) {
        return new Tweak<>(getter, cur -> {
            for (E e : cur.getDeclaringClass().getEnumConstants()) if (e.name().equals(name)) return e;
            return cur;
        });
    }

    /**
     * Turns on "Fast Graphics" whatever the option is called/typed in this Minecraft version.
     * Looks the option up by method name at runtime; does nothing if none of the names exist.
     */
    @SuppressWarnings("unchecked")
    static Tweak<Object> fastGraphicsTweak(String... methodNames) {
        Function<Options, OptionInstance<Object>> getter = o -> {
            for (String n : methodNames) {
                try {
                    Method m = Options.class.getMethod(n);
                    if (m.invoke(o) instanceof OptionInstance<?> oi) return (OptionInstance<Object>) oi;
                } catch (ReflectiveOperationException | RuntimeException ignored) {}
            }
            return null;
        };
        return new Tweak<>(getter, cur -> {
            if (cur instanceof Boolean) return Boolean.TRUE; // boolean "fast graphics" toggle
            if (cur instanceof Enum<?> e) {                   // enum-style option: pick FAST
                for (Object c : e.getDeclaringClass().getEnumConstants())
                    if (((Enum<?>) c).name().equals("FAST")) return c;
            }
            return cur;
        });
    }

    @SuppressWarnings("unchecked")
    static OptionInstance<Object> opt(Options o, String... names) {
        for (String n : names) {
            try {
                Method m = Options.class.getMethod(n);
                if (m.invoke(o) instanceof OptionInstance<?> oi) return (OptionInstance<Object>) oi;
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        return null;
    }

    static final class TweakModule extends Module {
        private final Tweak<?>[] tweaks;

        TweakModule(String name, String desc, Tweak<?>... tweaks) {
            super(name, Category.PERFORMANCE, desc);
            this.tweaks = tweaks;
        }

        @Override public void onEnable(Minecraft mc) { for (Tweak<?> t : tweaks) t.apply(mc.options); }
        @Override public void onDisable(Minecraft mc) { for (Tweak<?> t : tweaks) t.restore(mc.options); }
    }

    private static void drawKey(GuiGraphicsExtractor g, Font f, String label, float level, int x, int y, int w) {
        G.fill(g, x, y, x + w, y + 20, G.lerp(0x90000000, 0xE6FFFFFF, level));
        G.outline(g, x, y, x + w, y + 20, G.lerp(0x40FFFFFF, 0xFFFFFFFF, level));
        G.centered(g, f, label, x + w / 2, y + 6, G.lerp(0xFFFFFFFF, 0xFF000000, level));
    }

    static void registerAll() {
        // Registered first so the watermark sits at the top of the top-left stack.
        add(new Module("Watermark", Category.CUSTOMIZATION, "Shows the client name and version.") {
            @Override public List<String> buildLines(Minecraft mc) {
                return List.of(BearClient.NAME + " v" + BearClient.VERSION);
            }
        }.at(Corner.TOP_LEFT));

        // ===================== PERFORMANCE =====================
        add(new TweakModule("Fast Graphics", "Fast graphics, no clouds, simple lighting. Restored when disabled.",
                fastGraphicsTweak("fastGraphics", "graphicsMode", "graphicsPreset"),
                enumTweak(Options::cloudStatus, "OFF"),
                tweak(Options::ambientOcclusion, cur -> false)));

        add(new TweakModule("Low Particles", "Minimal particles to cut overdraw in fights and explosions.",
                enumTweak(Options::particles, "MINIMAL")));

        add(new TweakModule("Entity Distance", "Renders entities at half distance.",
                tweak(Options::entityDistanceScaling, cur -> 0.5)));

        add(new Module("Dynamic Distance", Category.PERFORMANCE,
                "Lowers render distance when FPS drops, raises it again when FPS recovers.") {
            private int base;

            @Override public void onEnable(Minecraft mc) { base = mc.options.renderDistance().get(); }

            @Override public void onDisable(Minecraft mc) {
                if (base > 0) mc.options.renderDistance().set(base);
            }

            @Override public void onTick(Minecraft mc) {
                if (mc.player == null || mc.player.tickCount % 100 != 0) return;
                OptionInstance<Integer> opt = mc.options.renderDistance();
                int fps = mc.getFps(), cur = opt.get();
                if (fps < 40 && cur > 6) opt.set(cur - 2);
                else if (fps > 100 && cur < base) opt.set(cur + 1);
            }
        });

        add(new Module("Unfocused Limit", Category.PERFORMANCE,
                "Caps FPS to 15 while the game window is in the background.") {
            private Integer saved;

            @Override public void onTick(Minecraft mc) {
                boolean active = mc.isWindowActive();
                OptionInstance<Integer> fps = mc.options.framerateLimit();
                if (!active && saved == null) { saved = fps.get(); fps.set(15); }
                else if (active && saved != null) { fps.set(saved); saved = null; }
            }

            @Override public void onDisable(Minecraft mc) {
                if (saved != null) { mc.options.framerateLimit().set(saved); saved = null; }
            }
        });

        // ===================== DEBUG =====================
        add(new Module("FPS Counter", Category.DEBUG, "Classic FPS counter. Drag it anywhere with Move HUD.") {
            @Override public List<String> buildLines(Minecraft mc) {
                return List.of("FPS: " + mc.getFps());
            }
        }.at(Corner.TOP_LEFT));

        add(new Module("Coordinates", Category.DEBUG, "Position, facing direction and biome.") {
            @Override public List<String> buildLines(Minecraft mc) {
                BlockPos p = mc.player.blockPosition();
                String biome = mc.level.getBiome(p).unwrapKey().map(G::shortKey).orElse("?");
                return List.of(
                        String.format("XYZ: %.1f %.1f %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()),
                        "Facing: " + mc.player.getDirection().getSerializedName(),
                        "Biome: " + biome);
            }
        }.at(Corner.TOP_LEFT));

        add(new Module("CPS", Category.DEBUG, "Clicks per second: left | right.") {
            private final java.util.ArrayDeque<Long> leftClicks = new java.util.ArrayDeque<>();
            private final java.util.ArrayDeque<Long> rightClicks = new java.util.ArrayDeque<>();
            private boolean prevL, prevR;

            @Override public void onTick(Minecraft mc) {
                long now = System.currentTimeMillis();
                boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
                if (l && !prevL) leftClicks.add(now);
                if (r && !prevR) rightClicks.add(now);
                prevL = l; prevR = r;
                while (!leftClicks.isEmpty() && now - leftClicks.peekFirst() > 1000) leftClicks.pollFirst();
                while (!rightClicks.isEmpty() && now - rightClicks.peekFirst() > 1000) rightClicks.pollFirst();
            }

            @Override public List<String> buildLines(Minecraft mc) {
                return List.of("CPS: " + leftClicks.size() + " | " + rightClicks.size());
            }
        }.at(Corner.TOP_LEFT));

        add(new Module("Memory Usage", Category.DEBUG, "Used / max Java heap memory.") {
            @Override public List<String> buildLines(Minecraft mc) {
                Runtime rt = Runtime.getRuntime();
                long used = (rt.totalMemory() - rt.freeMemory()) >> 20, max = rt.maxMemory() >> 20;
                return List.of("Mem: " + used + " / " + max + " MB");
            }
        }.at(Corner.BOTTOM_RIGHT));

        add(new Module("Ping", Category.DEBUG, "Latency to the server.") {
            @Override public List<String> buildLines(Minecraft mc) {
                var conn = mc.getConnection();
                if (conn == null) return List.of("Ping: -");
                PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
                return List.of(info == null ? "Ping: -" : "Ping: " + info.getLatency() + " ms");
            }
        }.at(Corner.BOTTOM_RIGHT));

        add(new Module("World Info", Category.DEBUG, "Entities, light level and dimension.") {
            @Override public List<String> buildLines(Minecraft mc) {
                int n = 0;
                for (Entity ignored : mc.level.entitiesForRendering()) n++;
                BlockPos p = mc.player.blockPosition();
                return List.of(
                        "Entities: " + n,
                        "Light: " + mc.level.getMaxLocalRawBrightness(p),
                        "Dim: " + G.shortKey(mc.level.dimension()));
            }
        }.at(Corner.BOTTOM_RIGHT));

        add(new Module("Speed", Category.DEBUG, "Horizontal speed in blocks per second.") {
            private Vec3 last;
            private double speed;

            @Override public void onTick(Minecraft mc) {
                if (mc.player == null) { last = null; return; }
                Vec3 p = mc.player.position();
                if (last != null) speed = speed * 0.8 + Math.hypot(p.x - last.x, p.z - last.z) * 20 * 0.2;
                last = p;
            }

            @Override public List<String> buildLines(Minecraft mc) {
                return List.of(String.format("Speed: %.2f b/s", speed));
            }
        }.at(Corner.BOTTOM_RIGHT));

        add(new Module("Frametime Graph", Category.DEBUG, "Bar graph of the last 120 frames (green = 60+ FPS).") {
            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                int gw = BearClient.frameCount(), gh = 32;
                int x = posX(w, gw), y = posY(h, gh);
                remember(x, y, gw, gh);
                G.fill(g, x - 1, y - 1, x + gw + 1, y + gh + 1, 0x90000000);
                for (int i = 0; i < gw; i++) {
                    float ms = BearClient.frameMs(i);
                    int bar = Math.min(gh, Math.max(1, (int) (ms * 1.5f)));
                    int color = ms < 16.7f ? 0xFF55FF55 : ms < 33.4f ? 0xFFFFD34D : 0xFFFF5555;
                    G.fill(g, x + i, y + gh - bar, x + i + 1, y + gh, color);
                }
            }
        }.at(Corner.BOTTOM_LEFT));

        // ===================== CUSTOMIZATION =====================
        add(new Module("Clock", Category.CUSTOMIZATION, "Real-world time.") {
            @Override public List<String> buildLines(Minecraft mc) {
                return List.of(LocalTime.now().format(CLOCK));
            }
        }.at(Corner.BOTTOM_RIGHT));

        add(new Module("Keystrokes", Category.CUSTOMIZATION, "WASD, space and mouse buttons with a smooth press animation.") {
            private final float[] lvl = new float[7];

            private void step(int i, KeyMapping kb) { lvl[i] += ((kb.isDown() ? 1f : 0f) - lvl[i]) * 0.4f; }

            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                Font f = mc.font;
                int x = placed ? Mth.clamp(px, 0, Math.max(0, w - 64)) : 6;
                int y = placed ? Mth.clamp(py, 0, Math.max(0, h - 86)) : h / 2 - 30;
                remember(x, y, 64, 86);
                step(0, mc.options.keyUp); step(1, mc.options.keyLeft); step(2, mc.options.keyDown);
                step(3, mc.options.keyRight); step(4, mc.options.keyJump);
                step(5, mc.options.keyAttack); step(6, mc.options.keyUse);
                drawKey(g, f, "W", lvl[0], x + 22, y, 20);
                drawKey(g, f, "A", lvl[1], x, y + 22, 20);
                drawKey(g, f, "S", lvl[2], x + 22, y + 22, 20);
                drawKey(g, f, "D", lvl[3], x + 44, y + 22, 20);
                drawKey(g, f, "SPACE", lvl[4], x, y + 44, 64);
                drawKey(g, f, "LMB", lvl[5], x, y + 66, 31);
                drawKey(g, f, "RMB", lvl[6], x + 33, y + 66, 31);
            }
        }.movable());

        add(new Module("Armor HUD", Category.CUSTOMIZATION, "Armor pieces with durability next to the hotbar.") {
            private final EquipmentSlot[] slots = {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                int x = placed ? Mth.clamp(px, 0, Math.max(0, w - 16)) : w / 2 - 91 - 24;
                int y = placed ? Mth.clamp(py, 0, Math.max(0, h - 72)) : h - 96;
                remember(x, y, 16, 72);
                for (EquipmentSlot slot : slots) {
                    ItemStack s = mc.player.getItemBySlot(slot);
                    if (!s.isEmpty()) {
                        G.item(g, s, x, y);
                        G.itemDecorations(g, mc.font, s, x, y);
                    }
                    y += 18;
                }
            }
        }.movable());

        add(new Module("Zoom", Category.CUSTOMIZATION, "Hold the Zoom key (C) to zoom in smoothly; release to zoom back out.") {
            private Integer saved;
            private float cur;

            @Override public void onTick(Minecraft mc) {
                OptionInstance<Object> fov = opt(mc.options, "fov");
                if (fov == null) return;
                boolean held = BearClient.zoomKey != null && BearClient.zoomKey.isDown() && mc.gui.screen() == null;
                float target;
                if (held) {
                    if (saved == null && fov.get() instanceof Integer i) { saved = i; cur = i; }
                    if (saved == null) return;
                    target = 30f;
                } else if (saved != null) {
                    target = saved;
                } else {
                    return;
                }
                cur += (target - cur) * 0.4f;
                if (!held && Math.abs(cur - saved) < 0.7f) { fov.set(saved); saved = null; return; }
                fov.set((int) Math.round(cur));
            }

            @Override public void onDisable(Minecraft mc) {
                OptionInstance<Object> fov = opt(mc.options, "fov");
                if (fov != null && saved != null) fov.set(saved);
                saved = null;
            }
        });

        ModuleManager.rainbow = new Module("Rainbow Accent", Category.CUSTOMIZATION,
                "Animates the HUD accent color through the rainbow.") {};
        add(ModuleManager.rainbow);

        ModuleManager.safeMode = new Module("Server-Safe Mode", Category.OVERLAY,
                "Hides Radar, Minimap and World Map. Turn on for servers that ban map or radar mods.") {};
        add(ModuleManager.safeMode);

        // ===================== OVERLAY =====================
        add(new Module("Minimap", Category.OVERLAY, "Smooth top-down map with radar dots and waypoints. Press M for the full world map.") {
            private final MapTexture tex = new MapTexture("minimap", 160, 160);
            private final MapRenderer fallback = new MapRenderer();
            private final int n = 96; // every block of a 96 x 96 area
            private String coords = "";

            @Override public void onTick(Minecraft mc) {
                if (mc.player == null || ModuleManager.safe()) return;
                tex.update(mc.player.getX(), mc.player.getZ(), n, n, 1, 20, false);
                if (mc.player.tickCount % 5 == 0) coords = mc.player.getBlockX() + ", " + mc.player.getBlockZ();
            }

            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                if (ModuleManager.safe()) return;
                int x = posX(w, n), y = posY(h, n);
                remember(x, y, n, n + 13);
                int accent = BearClient.accent();
                double ppx = mc.player.getX(), ppz = mc.player.getZ();

                G.fill(g, x - 2, y - 2, x + n + 2, y + n + 2, G.lerp(accent, 0xFF000000, 0.35f));
                G.fill(g, x - 1, y - 1, x + n + 1, y + n + 1, 0xFF05060A);
                if (!tex.draw(g, x, y, n, n, 1, ppx, ppz, 1)) fallback.draw(g, x, y, n, n, 1, ppx, ppz, 1);
                G.gradient(g, x, y, x + n, y + 10, 0x90000000, 0x00000000);
                G.gradient(g, x, y + n - 10, x + n, y + n, 0x00000000, 0x90000000);

                double bx0 = ppx - n / 2.0, bz0 = ppz - n / 2.0;
                for (Waypoints.Waypoint wp : Waypoints.here(mc)) {
                    int sx = x + (int) (wp.x + 0.5 - bx0), sy = y + (int) (wp.z + 0.5 - bz0);
                    if (sx < x + 3 || sx >= x + n - 3 || sy < y + 3 || sy >= y + n - 3) continue;
                    G.fill(g, sx - 2, sy - 2, sx + 3, sy + 3, 0xFF000000);
                    G.fill(g, sx - 1, sy - 1, sx + 2, sy + 2, wp.color);
                }
                if (ModuleManager.radarOn()) RadarData.drawDots(g, mc.font, x, y, n, n, bx0, bz0, 1, 1, 0, -1000, -1000);

                int px2 = x + n / 2, py2 = y + n / 2;
                double yaw = Math.toRadians(mc.player.getYRot());
                int tx = px2 + (int) (-Math.sin(yaw) * 7), ty = py2 + (int) (Math.cos(yaw) * 7);
                G.fill(g, px2 - 2, py2 - 2, px2 + 3, py2 + 3, 0xFF000000);
                G.fill(g, px2 - 1, py2 - 1, px2 + 2, py2 + 2, 0xFFFFFFFF);
                G.fill(g, tx - 1, ty - 1, tx + 2, ty + 2, accent);
                G.text(g, mc.font, "N", x + n / 2 - 2, y + 2, 0xFFFFFFFF);
                G.centered(g, mc.font, coords, x + n / 2, y + n + 4, 0xFFD0D4E4);
            }
        }.at(Corner.TOP_RIGHT));

        ModuleManager.radar = new Module("Radar", Category.OVERLAY,
                "Shows nearby entities as dots on the Minimap and World Map (red hostile, green passive, white players).") {};
        add(ModuleManager.radar);

        add(new Module("Compass", Category.OVERLAY, "Heading and yaw at the top of the screen.") {
            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                float yaw = Mth.wrapDegrees(mc.player.getYRot());
                float pos = (yaw % 360 + 360) % 360;
                int idx = Math.round(pos / 45f) % 8;
                String label = DIRS[idx] + "  " + Math.round(pos) + "\u00B0";
                int tw = mc.font.width(label);
                int x = placed ? Mth.clamp(px, 0, Math.max(0, w - tw)) : (w - tw) / 2;
                int y = placed ? Mth.clamp(py, 0, Math.max(0, h - 10)) : 6;
                remember(x, y, tw, 10);
                G.text(g, mc.font, label, x, y, BearClient.accent());
            }
        }.movable());

        add(new Module("Low Health FX", Category.OVERLAY, "Pulsing red vignette when you are at 3 hearts or less.") {
            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                float hp = mc.player.getHealth();
                if (hp > 6f || !mc.player.isAlive()) return;
                float danger = 1f - Math.max(hp, 0f) / 7f;
                float pulse = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 180.0);
                int steps = 14, step = Math.max(2, Math.min(w, h) / 70);
                for (int i = 0; i < steps; i++) {
                    int a = (int) (110 * danger * pulse * (1f - i / (float) steps));
                    if (a <= 0) continue;
                    int col = (a << 24) | 0xB00000, o = i * step;
                    G.fill(g, o, o, w - o, o + step, col);
                    G.fill(g, o, h - o - step, w - o, h - o, col);
                    G.fill(g, o, o + step, o + step, h - o - step, col);
                    G.fill(g, w - o - step, o + step, w - o, h - o - step, col);
                }
            }
        });

        add(new Module("Warm Tint", Category.OVERLAY, "Subtle warm color filter over the whole screen.") {
            @Override public void renderOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
                G.fill(g, 0, 0, w, h, 0x1AFFA23C);
            }
        });
    }
}
