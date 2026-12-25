package sborka.karta;

import com.peptic.atlas.data.DimensionMap;
import com.peptic.atlas.data.WorldAtlas;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;

/** Reads the atlas of another address. The atlas keeps a separate map for every address, even if the world is the same. */
final class AtlasCopy {
    record Piece(int x, int z, byte[] kinds, short[] streams) {}
    interface Taker { void take(List<Piece> pieces) throws Exception; }

    private static final int CHUNKS = 32; // along the side of a region file

    private AtlasCopy() {}

    static WorldAtlas open(Path root) throws ReflectiveOperationException {
        Constructor<WorldAtlas> c = WorldAtlas.class.getDeclaredConstructor(Path.class);
        c.setAccessible(true);
        return c.newInstance(root);
    }

    static void pieces(Path root, Identifier dimension, DimensionMap from, Taker taker) throws Exception {
        Path dir = root.resolve("dimensions").resolve(dimension.getNamespace()).resolve(dimension.getPath()).resolve("regions");
        if (!Files.isDirectory(dir)) return;
        List<String> names;
        try (Stream<Path> s = Files.list(dir)) { names = s.map(p -> p.getFileName().toString()).filter(n -> n.matches("r\\.-?\\d+\\.-?\\d+\\.bin")).sorted().toList(); }
        for (String n : names) {
            String[] q = n.split("\\.");
            int x0 = Integer.parseInt(q[1]) * CHUNKS, z0 = Integer.parseInt(q[2]) * CHUNKS;
            List<Piece> out = new ArrayList<>();
            for (int z = z0; z < z0 + CHUNKS; z++) for (int x = x0; x < x0 + CHUNKS; x++) {
                if (!from.isChunkExplored(x, z)) continue;
                byte[] kinds = new byte[16];
                short[] streams = new short[16];
                for (int i = 0; i < 16; i++) {
                    kinds[i] = (byte) from.kindAt(x * 4 + (i & 3), z * 4 + (i >> 2));
                    streams[i] = (short) from.streamsAt(x * 4 + (i & 3), z * 4 + (i >> 2));
                }
                out.add(new Piece(x, z, kinds, streams));
            }
            if (!out.isEmpty()) taker.take(out);
        }
    }
}
