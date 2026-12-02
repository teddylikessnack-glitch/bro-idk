package dev.bearclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Saved map markers per world + dimension, plus an automatic "Death point" marker. Stored in config/. */
public final class Waypoints {
    public static final class Waypoint {
        public final String world, dim, name;
        public final int x, z, color;
        Waypoint(String world, String dim, String name, int x, int z, int color) {
            this.world = world; this.dim = dim; this.name = name; this.x = x; this.z = z; this.color = color;
        }
    }

    private static final int[] PALETTE = {0xFF55FFFF, 0xFFFFD34D, 0xFFFF6BD6, 0xFF7CFF6B, 0xFFFF9A3C, 0xFFA78BFA};
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("bearclient_waypoints.txt");
    private static final List<Waypoint> ALL = new ArrayList<>();

    private static boolean loaded, wasAlive = true;
    private static int lastX, lastZ, counter, version;
    private static List<Waypoint> cache = List.of();
    private static String cacheKey = "";
    private static int cacheVersion = -1;

    private Waypoints() {}

    public static String worldKey(Minecraft mc) {
        try {
            var sd = mc.getCurrentServer();
            if (sd != null) return "mp:" + sd.ip;
            var s = mc.getSingleplayerServer();
            if (s != null) return "sp:" + s.getWorldData().getLevelName();
        } catch (RuntimeException ignored) {}
        return "unknown";
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            for (String line : Files.readAllLines(FILE)) {
                String[] p = line.split("\t");
                if (p.length < 6) continue;
                try {
                    ALL.add(new Waypoint(p[0], p[1], p[2], Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5])));
                } catch (NumberFormatException ignored) {}
            }
        } catch (IOException ignored) {}
    }

    private static void save() {
        List<String> lines = new ArrayList<>();
        for (Waypoint w : ALL) lines.add(w.world + "\t" + w.dim + "\t" + w.name + "\t" + w.x + "\t" + w.z + "\t" + w.color);
        try { Files.write(FILE, lines); } catch (IOException ignored) {}
    }

    /** Waypoints of the world + dimension you're in (cached; safe to call every frame). */
    public static List<Waypoint> here(Minecraft mc) {
        load();
        if (mc.level == null) return List.of();
        String key = worldKey(mc) + "|" + G.shortKey(mc.level.dimension());
        if (version != cacheVersion || !key.equals(cacheKey)) {
            List<Waypoint> out = new ArrayList<>();
            for (Waypoint w : ALL) if ((w.world + "|" + w.dim).equals(key)) out.add(w);
            cache = out;
            cacheKey = key;
            cacheVersion = version;
        }
        return cache;
    }

    public static Waypoint add(Minecraft mc, String name, int x, int z, int color) {
        load();
        if (mc.level == null) return null;
        name = name.replace('\t', ' ').replace('\n', ' ');
        Waypoint w = new Waypoint(worldKey(mc), G.shortKey(mc.level.dimension()), name, x, z, color);
        ALL.add(w);
        version++;
        save();
        return w;
    }

    public static Waypoint addAt(Minecraft mc, int x, int z) {
        counter++;
        return add(mc, "Waypoint " + (here(mc).size() + 1), x, z, PALETTE[counter % PALETTE.length]);
    }

    public static void remove(Waypoint w) {
        if (ALL.remove(w)) { version++; save(); }
    }

    /** Drops a "Death point" marker when you die. */
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) { wasAlive = true; return; }
        boolean alive = mc.player.isAlive();
        if (alive) { lastX = mc.player.getBlockX(); lastZ = mc.player.getBlockZ(); }
        if (wasAlive && !alive) add(mc, "Death point", lastX, lastZ, 0xFFFF4444);
        wasAlive = alive;
    }
}
