package dev.bearclient;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class ModuleManager {
    public static final List<Module> ALL = new ArrayList<>();
    public static Module rainbow;
    public static Module safeMode;
    public static Module radar;

    private static final Set<String> pending = new HashSet<>();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("bearclient.properties");
    private static boolean applied;
    private static int ticks;

    private ModuleManager() {}

    public static void init() {
        Modules.registerAll();
        load();
    }

    /** True when "Server-Safe Mode" is on: radar / minimap / world map are hidden. */
    public static boolean safe() { return safeMode != null && safeMode.isEnabled(); }

    /** True when entity dots should be drawn on the maps (Radar on, Server-Safe Mode off). */
    public static boolean radarOn() { return radar != null && radar.isEnabled() && !safe(); }

    private static final Map<Category, List<Module>> SORTED = new EnumMap<>(Category.class);

    /** Modules of a category, sorted alphabetically (cached). */
    public static List<Module> in(Category c) {
        return SORTED.computeIfAbsent(c, k -> {
            List<Module> out = new ArrayList<>();
            for (Module m : ALL) if (m.category == k) out.add(m);
            out.sort(Comparator.comparing(m -> m.name.toLowerCase()));
            return out;
        });
    }

    public static void tick(Minecraft mc) {
        if (!applied) { // enable saved modules once the options are available
            applied = true;
            for (Module m : ALL) if (pending.contains(m.name)) m.setEnabled(true);
        }
        ticks++;
        boolean refresh = ticks % 4 == 0 && mc.player != null && mc.level != null;
        for (Module m : ALL) {
            if (!m.isEnabled()) continue;
            try {
                m.onTick(mc);
                if (refresh) m.setLines(m.buildLines(mc));
            } catch (RuntimeException e) {
                m.setLines(List.of());
            }
        }
    }

    /** Toggles a module safely (an error inside one module can never block the menu) and refreshes its HUD text. */
    public static void toggle(Module m) {
        Minecraft mc = Minecraft.getInstance();
        try { m.toggle(); } catch (RuntimeException e) {
            try { m.setEnabled(false); } catch (RuntimeException ignored) {}
        }
        if (m.isEnabled() && mc.player != null && mc.level != null) {
            try { m.setLines(m.buildLines(mc)); } catch (RuntimeException e) { m.setLines(List.of()); }
        }
        save();
    }

    public static void shutdown(Minecraft mc) {
        save();
        for (Module m : ALL) if (m.isEnabled() && (m.category == Category.PERFORMANCE || m.name.equals("Zoom"))) m.setEnabled(false);
        mc.options.save(); // persist the player's original settings, not our tweaks
    }

    private static void load() {
        if (!Files.exists(FILE)) {
            pending.addAll(List.of("Watermark", "FPS Counter", "Coordinates", "Armor HUD", "Keystrokes", "Minimap", "Radar"));
            return;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(FILE)) { p.load(in); } catch (IOException e) { return; }
        boolean current = "2".equals(p.getProperty("config.version")); // older layouts are reset to the new defaults
        for (Module m : ALL) {
            if ("true".equals(p.getProperty(m.key() + ".enabled"))) pending.add(m.name);
            String c = current ? p.getProperty(m.key() + ".corner") : null;
            if (c != null) try { m.corner = Corner.valueOf(c); } catch (IllegalArgumentException ignored) {}
            if (current && "true".equals(p.getProperty(m.key() + ".placed"))) {
                try {
                    m.px = Integer.parseInt(p.getProperty(m.key() + ".x", "0"));
                    m.py = Integer.parseInt(p.getProperty(m.key() + ".y", "0"));
                    m.placed = true;
                } catch (NumberFormatException e) { m.placed = false; }
            }
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("config.version", "2");
        for (Module m : ALL) {
            p.setProperty(m.key() + ".enabled", String.valueOf(m.isEnabled()));
            p.setProperty(m.key() + ".corner", m.corner.name());
            p.setProperty(m.key() + ".placed", String.valueOf(m.placed));
            p.setProperty(m.key() + ".x", String.valueOf(m.px));
            p.setProperty(m.key() + ".y", String.valueOf(m.py));
        }
        try (OutputStream out = Files.newOutputStream(FILE)) { p.store(out, "Bear Client"); } catch (IOException ignored) {}
    }
}
