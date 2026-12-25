package sborka.karta;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Remembers the shape of the ground where the player has been lately, 16 heights for a chunk, next to the map of that
 * address. When a server moves, its world stays the same and players return to where they left, so the ground there is
 * enough to know the world again. The server itself tells nothing that would do: neither its seed nor any id.
 */
final class Ground {
    static final String FILE = "sborka-mir.bin";
    private static final int MAGIC = 0x53624D31, KEEP = 4096, DEEP = 72; // chunks remembered, blocks to look down
    private static final short NOTHING = Short.MIN_VALUE;
    private static final List<String> DIMS = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");

    record Place(int dim, int x, int z) {}
    /** Chunks that could be compared, the share of heights that match, the same share with the ground shifted aside. */
    record Match(int chunks, float same, float aside) {
        boolean enough() { return chunks >= 20; }
        /** Flat ground matches when shifted too, so it proves nothing. */
        boolean yes() { return enough() && same >= 0.75f && same - aside >= 0.35f; }
        boolean no() { return enough() && same < 0.4f; }
        @Override public String toString() { return "чанков " + chunks + ", совпало " + Math.round(same * 100) + "%, со сдвигом " + Math.round(aside * 100) + "%"; }
    }

    final String address;
    private final LinkedHashMap<Place, short[]> all = new LinkedHashMap<>(); // the latest places are at the end
    private final Set<Place> fresh = new HashSet<>(); // seen since joining
    private boolean changed;

    Ground(String address) { this.address = address; }

    static Ground read(Path root) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(root.resolve(FILE))))) {
            if (in.readInt() != MAGIC) throw new IOException("другой формат");
            Ground g = new Ground(in.readUTF());
            for (int n = Math.min(in.readInt(), KEEP); n > 0; n--) {
                Place p = new Place(in.readByte(), in.readInt(), in.readInt());
                short[] h = new short[16];
                for (int i = 0; i < 16; i++) h[i] = in.readShort();
                g.all.put(p, h);
            }
            return g;
        }
    }

    synchronized void write(Path root) throws IOException {
        if (!changed) return;
        Files.createDirectories(root);
        Path part = root.resolve(FILE + ".part");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part)))) {
            out.writeInt(MAGIC);
            out.writeUTF(address);
            out.writeInt(all.size());
            for (var e : all.entrySet()) {
                out.writeByte(e.getKey().dim);
                out.writeInt(e.getKey().x);
                out.writeInt(e.getKey().z);
                for (short h : e.getValue()) out.writeShort(h);
            }
        }
        Files.move(part, root.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
        changed = false;
    }

    /** Looks at the loaded chunks around the player that were not seen since joining. Quick: runs on the game's thread. */
    synchronized void look(ClientLevel level, int cx, int cz, int radius) {
        int dim = DIMS.indexOf(level.dimension().identifier().toString());
        if (dim < 0) return;
        for (int x = cx - radius; x <= cx + radius; x++) for (int z = cz - radius; z <= cz + radius; z++) {
            Place p = new Place(dim, x, z);
            LevelChunk k = fresh.contains(p) ? null : level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
            if (k == null) continue;
            short[] h = new short[16];
            boolean any = false;
            for (int i = 0; i < 16; i++) any |= (h[i] = height(k, (i & 3) * 4 + 1, (i >> 2) * 4 + 1, level.dimensionType().hasCeiling())) != NOTHING;
            fresh.add(p);
            if (!any) continue; // the void between the islands of the End
            all.remove(p);
            all.put(p, h);
            changed = true;
        }
        Iterator<Place> old = all.keySet().iterator();
        while (all.size() > KEEP) { old.next(); old.remove(); }
    }

    /** The first solid block from above, under water too. Under a roof: the first floor below an open space. */
    private static short height(LevelChunk k, int x, int z, boolean roof) {
        int y = roof ? 100 : k.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), low = Math.max(k.getMinY(), y - DEEP);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, y, z);
        if (roof) while (y > low && !k.getBlockState(at.setY(y)).isAir()) y--;
        for (; y >= low; y--) {
            BlockState s = k.getBlockState(at.setY(y));
            if (!s.isAir() && s.getFluidState().isEmpty() && s.isSolidRender()) return (short) y; // not leaves, plants or snow: they change
        }
        return NOTHING;
    }

    /** Compares what was seen since joining with the ground remembered at another address. */
    synchronized Match match(Ground other) {
        List<short[]> now = new ArrayList<>(), then = new ArrayList<>();
        for (Place p : fresh) {
            short[] a = all.get(p), b = other.all.get(p);
            if (a != null && b != null) { now.add(a); then.add(b); }
        }
        int n = now.size(), same = 0, aside = 0;
        for (int j = 0; j < n; j++) for (int i = 0; i < 16; i++) {
            if (now.get(j)[i] == then.get(j)[i]) same++;
            if (now.get(j)[i] == then.get((j + n / 2) % n)[i]) aside++;
        }
        return new Match(n, n == 0 ? 0 : same / 16f / n, n == 0 ? 0 : aside / 16f / n);
    }
}
