package sborka.karta;

import com.peptic.atlas.explore.ChunkScanner;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * One dimension of Xaero's map. Xaero remembers the top block, its height, the water above it and the biome of every
 * column. From that the ground is built again in a world nobody sees, and the atlas's own scanner draws it, so the
 * moved parts look exactly like the parts it draws while walking.
 */
@SuppressWarnings("deprecation") // the same checks the atlas uses
final class XaeroMap {
    /** Chunk radius to create that world with: it keeps 3 more, enough for a region with its neighbours. */
    static final int VIEW = 17;
    private static final int EDGE = 2, WIDE = 32 + 2 * EDGE, SIDE = WIDE * 16; // a region with a margin, in chunks and blocks
    private static final int NONE = Integer.MIN_VALUE, FLOOR = 28; // blocks of ground below the surface: the scanner looks 24 down
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
            NETHERRACK = Blocks.NETHERRACK.defaultBlockState(), GRAVEL = Blocks.GRAVEL.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState();

    record Drawn(int x, int z, ChunkScanner.Result cells) {}
    interface Seen { boolean at(int chunkX, int chunkZ); }

    /** A saved chunk, columns ordered z * 16 + x. */
    private static final class Tile {
        final BlockState[] block = new BlockState[256], over = new BlockState[256];
        final short[] height = new short[256], top = new short[256];
        final boolean[] water = new boolean[256];
        @SuppressWarnings({"unchecked", "rawtypes"}) final Holder<Biome>[] biome = new Holder[256];

        void take(Tile t, int i) {
            block[i] = t.block[i]; over[i] = t.over[i]; height[i] = t.height[i]; top[i] = t.top[i]; water[i] = t.water[i];
            if (t.biome[i] != null) biome[i] = t.biome[i];
        }
    }

    private enum Sort { GROUND, ON_GROUND, HIGH }

    int broken; // files that could not be read
    private final ClientLevel level;
    private final boolean roof;
    private final List<Path> layers = new ArrayList<>();
    private final Map<Long, Map<Long, Tile>> regions = new HashMap<>();
    private final Map<BlockState, Sort> sorts = new HashMap<>();
    private final HolderLookup.RegistryLookup<Block> blocks;
    private final HolderLookup.RegistryLookup<Biome> biomes;
    private final Method ground, tree, index;
    private final Object storage;
    private final Field centerX, centerZ;
    private final AtomicReferenceArray<LevelChunk> chunks;

    @SuppressWarnings("unchecked")
    XaeroMap(ClientLevel level, Path world) throws IOException, ReflectiveOperationException {
        this.level = level;
        roof = level.dimensionType().hasCeiling();
        blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        if (!roof) layers.add(world);
        else { // under a roof the surface is only bedrock, the ground is in the cave layers: first the one seen from the roof
            layers.add(world.resolve("caves/" + NONE));
            for (int i = 7; i >= 0; i--) layers.add(world.resolve("caves/" + i));
            layers.removeIf(p -> !Files.isDirectory(p));
        }
        ground = open(ChunkScanner.class.getDeclaredMethod("ground", BlockState.class));
        tree = open(ChunkScanner.class.getDeclaredMethod("tree", BlockState.class));
        Field f = open(ClientChunkCache.class.getDeclaredField("storage"));
        storage = f.get(level.getChunkSource());
        Class<?> s = storage.getClass();
        index = open(s.getDeclaredMethod("getIndex", int.class, int.class));
        centerX = open(s.getDeclaredField("viewCenterX"));
        centerZ = open(s.getDeclaredField("viewCenterZ"));
        chunks = (AtomicReferenceArray<LevelChunk>) open(s.getDeclaredField("chunks")).get(storage);
    }

    private static <T extends java.lang.reflect.AccessibleObject> T open(T x) { x.setAccessible(true); return x; }

    /** Xaero can keep several worlds of one server apart; the usual one is called mw$default. */
    static Path world(Path dimension) throws IOException {
        if (!Files.isDirectory(dimension)) return null;
        Path usual = dimension.resolve("mw$default"), best = null;
        if (Files.isDirectory(usual)) return usual;
        long most = 0;
        try (Stream<Path> s = Files.list(dimension)) {
            for (Path p : s.filter(x -> Files.isDirectory(x) && x.getFileName().toString().startsWith("mw")).sorted().toList())
                try (Stream<Path> z = Files.walk(p)) {
                    long n = z.filter(x -> x.toString().endsWith(".zip")).count();
                    if (n > most) { most = n; best = p; }
                }
        }
        return best;
    }

    List<int[]> regions() throws IOException {
        TreeSet<int[]> out = new TreeSet<>((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        for (Path l : layers) try (Stream<Path> s = Files.list(l)) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.matches("-?\\d+_-?\\d+\\.zip"))
                    .forEach(n -> { String[] q = n.replace(".zip", "").split("_"); out.add(new int[]{Integer.parseInt(q[0]), Integer.parseInt(q[1])}); });
        }
        return List.copyOf(out);
    }

    /** Whether a place near these chunk coordinates is on the old map at all. */
    boolean covers(int cx, int cz) { return layers.stream().anyMatch(l -> Files.exists(l.resolve((cx >> 5) + "_" + (cz >> 5) + ".zip"))); }

    /** Reads the saved chunks around a place, so that likeness() has them at hand. */
    void load(int cx, int cz, int radius) {
        for (int x = cx - radius >> 5; x <= cx + radius >> 5; x++) for (int z = cz - radius >> 5; z <= cz + radius >> 5; z++) region(x, z);
    }

    /** Compares the saved chunks with the world around the player, every column of them. */
    Ground.Match likeness(ClientLevel real, int cx, int cz, int radius) {
        List<Tile> saved = new ArrayList<>();
        List<LevelChunk> now = new ArrayList<>();
        for (int x = cx - radius; x <= cx + radius; x++) for (int z = cz - radius; z <= cz + radius; z++) {
            Tile t = tile(x, z);
            LevelChunk k = t == null ? null : real.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (k == null) continue;
            saved.add(t);
            now.add(k);
        }
        int n = saved.size(), all = 0, same = 0, aside = 0;
        for (int j = 0; j < n; j++) for (int i = 0; i < 256; i++) {
            if (saved.get(j).block[i].isAir()) continue;
            all++;
            if (same(saved.get(j), i, now.get(j))) same++;
            if (same(saved.get(j), i, now.get((j + n / 2) % n))) aside++;
        }
        return new Ground.Match(n, all == 0 ? 0 : (float) same / all, all == 0 ? 0 : (float) aside / all);
    }

    private boolean same(Tile t, int i, LevelChunk k) {
        int x = i & 15, z = i >> 4;
        if (roof) return k.getBlockState(new BlockPos(x, t.height[i], z)).is(t.block[i].getBlock()) && !k.getBlockState(new BlockPos(x, t.height[i] + 1, z)).isSolidRender(); // a floor with space above it
        return Math.abs(k.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - t.top[i]) <= 2
                && k.getBlockState(new BlockPos(x, t.height[i], z)).is(t.block[i].getBlock());
    }

    /** Draws the saved chunks of a region that the atlas has not seen yet. */
    List<Drawn> draw(int rx, int rz, Seen seen) throws ReflectiveOperationException {
        regions.keySet().removeIf(k -> ChunkPos.getX(k) < rx - 1);
        List<Long> need = region(rx, rz).keySet().stream().filter(k -> !seen.at(ChunkPos.getX(k), ChunkPos.getZ(k))).sorted().toList();
        if (need.isEmpty()) return List.of();
        int x0 = rx * 32 - EDGE, z0 = rz * 32 - EDGE;
        int[] earth = roof ? null : earth(x0, z0);
        centerX.setInt(storage, rx * 32 + 16);
        centerZ.setInt(storage, rz * 32 + 16);
        for (int i = 0; i < chunks.length(); i++) chunks.set(i, null);
        for (int z = 0; z < WIDE; z++) for (int x = 0; x < WIDE; x++) {
            Tile t = tile(x0 + x, z0 + z);
            if (t != null) chunks.set((Integer) index.invoke(storage, x0 + x, z0 + z), roof ? under(x0 + x, z0 + z, t) : open(x0 + x, z0 + z, t, earth, x * 16, z * 16));
        }
        List<Drawn> out = new ArrayList<>();
        for (long k : need) {
            int x = ChunkPos.getX(k), z = ChunkPos.getZ(k);
            out.add(new Drawn(x, z, ChunkScanner.scan(level, chunks.get((Integer) index.invoke(storage, x, z)))));
        }
        return out;
    }

    private Tile tile(int x, int z) { return region(x >> 5, z >> 5).get(ChunkPos.pack(x, z)); }

    private Map<Long, Tile> region(int rx, int rz) {
        return regions.computeIfAbsent(ChunkPos.pack(rx, rz), k -> {
            Map<Long, Tile> out = new HashMap<>();
            for (Path l : layers) {
                Path f = l.resolve(rx + "_" + rz + ".zip");
                if (!Files.exists(f)) continue;
                try { read(f, rx * 32, rz * 32, out); }
                catch (IOException | RuntimeException e) { broken++; Karta.LOG.warn("Кусок старой карты {} не прочитан: {}", f.getFileName(), e.toString()); }
            }
            return out;
        });
    }

    /** Xaero's region file, version 8: 8x8 groups of 4x4 chunks, 256 columns each, x first. */
    private void read(Path file, int x0, int z0, Map<Long, Tile> out) throws IOException {
        byte[] all;
        try (ZipFile z = new ZipFile(file.toFile())) {
            ZipEntry e = z.getEntry("region.xaero");
            if (e == null) throw new IOException("пусто");
            all = z.getInputStream(e).readAllBytes();
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(all));
        if (in.read() != 255 || in.readInt() >> 16 != 8) throw new IOException("другая версия файла");
        List<BlockState> states = new ArrayList<>();
        List<Holder<Biome>> kinds = new ArrayList<>();
        for (int group = in.read(); group >= 0; group = in.read())
            for (int c = 0; c < 16; c++) {
                int v = in.readInt();
                if (v == -1) continue;
                Tile t = new Tile();
                for (int k = 0; k < 256; k++) column(in, k == 0 ? v : in.readInt(), t, (k & 15) << 4 | k >> 4, states, kinds);
                in.skipBytes(6); // how Xaero wrote it: version, cave start, cave depth
                Tile higher = out.putIfAbsent(ChunkPos.pack(x0 + (group >> 4) * 4 + (c >> 2), z0 + (group & 15) * 4 + (c & 3)), t);
                if (higher != null) for (int i = 0; i < 256; i++) if (higher.block[i].isAir() && !t.block[i].isAir()) higher.take(t, i);
            }
    }

    private void column(DataInputStream in, int v, Tile t, int i, List<BlockState> states, List<Holder<Biome>> kinds) throws IOException {
        t.block[i] = (v & 1) == 0 ? GRASS : state(in, (v & 0x200000) != 0, states);
        int h = ((v >> 12 & 255) | (v >> 25 & 15) << 8) << 20 >> 20;
        if ((v & 64) != 0) h = in.read();
        int top = (v & 0x1000000) != 0 ? h & ~255 | in.read() : h;
        t.height[i] = (short) h;
        t.top[i] = (short) Math.max(h, top);
        for (int n = (v & 2) != 0 ? in.read() : 0; n > 0; n--) {
            int o = in.readInt();
            if ((o & 1) == 0) { t.water[i] = true; continue; }
            BlockState s = state(in, (o & 1024) != 0, states);
            if (t.over[i] == null) t.over[i] = s;
        }
        if ((v & 0x100000) == 0) return;
        if ((v & 0x400000) == 0) { t.biome[i] = kinds.get(in.readInt()); return; }
        Identifier id = Identifier.tryParse(in.readUTF());
        Holder<Biome> b = id == null ? null : biomes.get(ResourceKey.create(Registries.BIOME, id)).orElse(null);
        kinds.add(b);
        t.biome[i] = b;
    }

    private BlockState state(DataInputStream in, boolean fresh, List<BlockState> states) throws IOException {
        if (!fresh) return states.get(in.readInt());
        BlockState s = NbtUtils.readBlockState(blocks, NbtIo.read(in));
        states.add(s);
        return s;
    }

    private Sort sort(BlockState b) {
        return sorts.computeIfAbsent(b, s -> {
            try {
                if ((Boolean) ground.invoke(null, s)) return Sort.GROUND;
                if ((Boolean) tree.invoke(null, s) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) return Sort.HIGH;
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            return !s.getFluidState().isEmpty() || s.is(BlockTags.SNOW) || s.is(BlockTags.ICE) || !s.isSolid() ? Sort.ON_GROUND : Sort.HIGH;
        });
    }

    /** Height of the ground everywhere in the window: under trees and roofs Xaero does not know it, so the nearest known one is taken. */
    private int[] earth(int x0, int z0) {
        int[] g = new int[SIDE * SIDE], queue = new int[SIDE * SIDE];
        Arrays.fill(g, NONE);
        int read = 0, write = 0;
        for (int cz = 0; cz < WIDE; cz++) for (int cx = 0; cx < WIDE; cx++) {
            Tile t = tile(x0 + cx, z0 + cz);
            for (int i = 0; t != null && i < 256; i++) {
                if (t.block[i].isAir() || t.water[i] || !t.block[i].getFluidState().isEmpty()) continue;
                Sort s = sort(t.block[i]);
                if (s == Sort.HIGH) continue;
                int at = (cz * 16 + (i >> 4)) * SIDE + cx * 16 + (i & 15);
                g[at] = s == Sort.GROUND ? t.height[i] : t.height[i] - 1;
                queue[write++] = at;
            }
        }
        while (read < write) {
            int at = queue[read++], x = at % SIDE, z = at / SIDE;
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0), n = nz * SIDE + nx;
                if (nx < 0 || nz < 0 || nx >= SIDE || nz >= SIDE || g[n] != NONE) continue;
                g[n] = g[at];
                queue[write++] = n;
            }
        }
        return g;
    }

    /** A chunk under the open sky. */
    private LevelChunk open(int cx, int cz, Tile t, int[] earth, int wx, int wz) {
        LevelChunk k = new LevelChunk(level, new ChunkPos(cx, cz));
        for (int i = 0; i < 256; i++) {
            BlockState s = t.block[i];
            if (s.isAir()) continue;
            int x = i & 15, z = i >> 4, h = t.height[i], floor = h;
            Sort sort = s.getFluidState().is(FluidTags.LAVA) ? Sort.GROUND : sort(s);
            if (sort == Sort.ON_GROUND) floor = h - 1;
            if (sort == Sort.HIGH) {
                int near = earth[(wz + z) * SIDE + wx + x];
                floor = t.water[i] || near == NONE ? h - 1 : Math.clamp(near, h - 24, h - 1);
            }
            for (int y = floor; y > floor - FLOOR; y--) put(k, x, y, z, y > floor - 4 ? DIRT : STONE);
            if (sort != Sort.GROUND) put(k, x, floor, z, t.water[i] && sort == Sort.ON_GROUND ? GRAVEL : GRASS);
            put(k, x, h, z, s);
            if (t.water[i]) for (int y = h + 1; y <= t.top[i]; y++) put(k, x, y, z, WATER);
            if (t.over[i] != null) put(k, x, Math.max(t.top[i], h + 1), z, t.over[i]); // ice, glass
        }
        return finish(k, t);
    }

    /** A chunk of the Nether: rock with one open space above the floor that Xaero has seen. */
    private LevelChunk under(int cx, int cz, Tile t) {
        LevelChunk k = new LevelChunk(level, new ChunkPos(cx, cz));
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4, h = t.height[i];
            boolean unknown = t.block[i].isAir();
            for (int y = 126; y > (unknown ? 60 : Math.min(h + 40, 120)); y--) put(k, x, y, z, NETHERRACK);
            if (unknown) continue;
            put(k, x, h, z, t.block[i]);
            for (int y = h - 1; y > h - 8; y--) put(k, x, y, z, NETHERRACK);
        }
        return finish(k, t);
    }

    private static void put(LevelChunk k, int x, int y, int z, BlockState s) {
        if (y >= k.getMinY() && y <= k.getMaxY()) k.getSection(k.getSectionIndex(y)).setBlockState(x, y & 15, z, s, false);
    }

    private static LevelChunk finish(LevelChunk k, Tile t) {
        Holder<Biome> any = null;
        for (Holder<Biome> b : t.biome) if (b != null) { any = b; break; }
        Holder<Biome> rest = any;
        if (rest != null) k.fillBiomes((x, y, z) -> { Holder<Biome> b = t.biome[(z & 15) << 4 | x & 15]; return b == null ? rest : b; });
        Heightmap.primeHeightmaps(k, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES));
        return k;
    }
}
