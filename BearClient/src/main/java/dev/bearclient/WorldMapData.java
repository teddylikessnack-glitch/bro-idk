package dev.bearclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Top-down color map of every chunk the client has loaded (remembered while you stay connected).
 * One int[256] of ARGB colors per chunk. Drawing is done by {@link MapRenderer}.
 */
public final class WorldMapData {
    private static final int SCAN_RADIUS = 16;       // chunks around the player
    private static final long BUDGET_NANOS = 1_500_000L; // max ~1.5 ms of scanning per tick, never a stutter
    private static final int REFRESH_PER_TICK = 1;   // re-scans per tick (picks up building / digging)
    private static final int NEAR_REFRESH = 200;     // ticks between re-scans of chunks within 8 chunks
    private static final int FAR_REFRESH = 1200;
    private static final int MAX_CHUNKS = 30_000;    // ~35 MB worst case

    private static final int[][] OFFSETS = buildOffsets();

    static final class Chunk {
        final int[] colors = new int[256]; // ARGB, 0 = unknown / empty
        int lastScan = -1_000_000;
    }

    private static final Map<String, Map<Long, Chunk>> DIMENSIONS = new HashMap<>();
    private static Map<Long, Chunk> chunks;
    private static ClientLevel lastLevel;
    private static int ticks;
    private static int version; // bumped whenever any chunk changes, so cached drawings know to rebuild

    private WorldMapData() {}

    private static int[][] buildOffsets() {
        List<int[]> list = new ArrayList<>();
        for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++)
            for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++)
                if (x * x + z * z <= SCAN_RADIUS * SCAN_RADIUS) list.add(new int[]{x, z});
        list.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        return list.toArray(new int[0][]);
    }

    public static long key(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

    static Chunk chunk(long key) { return chunks == null ? null : chunks.get(key); }

    public static int version() { return version; }

    public static void clear() {
        DIMENSIONS.clear();
        chunks = null;
        lastLevel = null;
        version++;
    }

    public static int knownChunks() { return chunks == null ? 0 : chunks.size(); }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) return;

        if (level != lastLevel) {
            lastLevel = level;
            chunks = DIMENSIONS.computeIfAbsent(G.shortKey(level.dimension()), k -> new HashMap<>());
            version++;
        }
        ticks++;

        int pcx = p.getBlockX() >> 4, pcz = p.getBlockZ() >> 4;
        long deadline = System.nanoTime() + BUDGET_NANOS;
        int refresh = REFRESH_PER_TICK;
        for (int[] o : OFFSETS) {
            int cx = pcx + o[0], cz = pcz + o[1];
            long k = key(cx, cz);
            Chunk c = chunks.get(k);
            boolean isNew = c == null;
            if (!isNew) {
                int limit = o[0] * o[0] + o[1] * o[1] <= 64 ? NEAR_REFRESH : FAR_REFRESH;
                if (ticks - c.lastScan < limit || refresh == 0) continue;
            }
            LevelChunk lc = level.getChunkSource().getChunkNow(cx, cz);
            if (lc == null) continue;
            if (isNew) { c = new Chunk(); chunks.put(k, c); } else refresh--;
            boolean changed = scan(level, lc, c, p.getBlockY());
            c.lastScan = ticks;
            if (changed) version++;                       // unchanged re-scans don't trigger texture rebuilds
            if (System.nanoTime() > deadline) break;      // spread work across ticks
        }

        if (ticks % 400 == 0 && chunks.size() > MAX_CHUNKS) {
            chunks.keySet().removeIf(k -> {
                int cx = (int) (k >> 32), cz = (int) (long) k;
                return Math.abs(cx - pcx) > 48 || Math.abs(cz - pcz) > 48;
            });
            version++;
        }
    }

    /** Surface height of a column in another chunk, or {@code fallback} if that chunk isn't loaded. */
    private static int neighborHeight(ClientLevel level, int wx, int wz, int fallback) {
        LevelChunk n = level.getChunkSource().getChunkNow(wx >> 4, wz >> 4);
        return n == null ? fallback : n.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15) - 1;
    }

    private static final int[] SCRATCH = new int[256], HEIGHTS = new int[256];

    /** @return true if the chunk's colors changed. */
    private static boolean scan(ClientLevel level, LevelChunk lc, Chunk out, int playerY) {
        int minY = level.getMinY();
        boolean ceiling = level.dimensionType().hasCeiling(); // Nether: slice at the player's height
        int baseX = lc.getPos().getMinBlockX(), baseZ = lc.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int[] heights = HEIGHTS;

        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int wx = baseX + x, wz = baseZ + z;
                int idx = (z << 4) | x;
                int y;
                if (ceiling) {
                    y = Math.min(level.getMaxY(), playerY + 1);
                    while (y > minY && lc.getBlockState(pos.set(wx, y, wz)).isAir()) y--;
                } else {
                    y = lc.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                }
                y = Math.max(minY, y);
                heights[idx] = y;

                BlockState state = lc.getBlockState(pos.set(wx, y, wz));
                if (state.isAir()) { SCRATCH[idx] = 0; continue; }

                if (state.getFluidState().is(FluidTags.WATER)) {
                    int depth = 0;
                    while (depth < 14 && y - depth - 1 > minY
                            && lc.getBlockState(pos.set(wx, y - depth - 1, wz)).getFluidState().is(FluidTags.WATER)) depth++;
                    SCRATCH[idx] = shade(MapColor.WATER.col, Math.max(0.45f, 1f - depth * 0.045f));
                    continue;
                }

                int rgb = state.getMapColor(level, pos).col;
                if (rgb == 0) rgb = 0x202020;

                // Relief shading against the north-west neighbour (works across chunk borders). Steps of 8% keep
                // flat ground one color, so large areas still merge into a few rectangles, while walls, roofs,
                // cliffs and ditches get crisp edges that make structures readable.
                int ref;
                if (x > 0 && z > 0) ref = heights[((z - 1) << 4) | (x - 1)];
                else if (ceiling) ref = y;
                else ref = neighborHeight(level, wx - 1, wz - 1, y);
                float f = 1f + Mth.clamp(y - ref, -3, 3) * 0.08f;
                SCRATCH[idx] = shade(rgb, f);
            }
        }
        if (java.util.Arrays.equals(SCRATCH, out.colors)) return false;
        System.arraycopy(SCRATCH, 0, out.colors, 0, 256);
        return true;
    }

    private static int shade(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
