package sborka.karta;

import com.peptic.atlas.AtlasClient;
import com.peptic.atlas.data.DimensionMap;
import com.peptic.atlas.data.StructureMarker;
import com.peptic.atlas.data.Waypoint;
import com.peptic.atlas.data.WorldAtlas;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Brings what the player has already explored into the atlas of the server they are on, once, in the background:
 * the old Xaero's map with its waypoints, and the atlas of the same world when the server has moved to a new address.
 * The old files are only read. Before Xaero's map is moved it is packed into backup-karta.
 */
public final class Karta {
    static final Logger LOG = LoggerFactory.getLogger("sborka");
    private static final int DELAY = 100, AGAIN = 300; // ticks: after joining, then between looks at the ground around the player
    private static final int AROUND = 5; // chunks

    /** Where Xaero keeps a dimension: folder of the map, folder of the waypoints, sea level. */
    private record Dim(String id, String map, String points, int sea) {}
    private static final List<Dim> DIMS = List.of(new Dim("minecraft:overworld", "null", "dim%0", 63),
            new Dim("minecraft:the_nether", "DIM-1", "dim%-1", 32), new Dim("minecraft:the_end", "DIM1", "dim%1", 0));

    private static volatile boolean busy;
    private static int waited;
    private static WorldAtlas opened; // since joining: the atlas, the ground seen, and the maps that turned out to be of other worlds
    private static Ground ground;
    private static volatile WorldAtlas failed; // no more attempts until the next join
    private static final Set<String> others = ConcurrentHashMap.newKeySet();

    /** The atlas of another address. */
    private record Twin(Path root, String address) {}

    /** The player left the server; the rest is done after the next join. */
    private static final class Left extends Exception { private static final long serialVersionUID = 1; }

    /** Counts what has been moved. */
    private static final class Sum { int chunks, marks, broken; Path backup; }

    private Karta() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            if (c.level == null || c.player == null) { waited = 0; return; }
            if (++waited < DELAY || (waited - DELAY) % AGAIN != 0) return;
            try { start(c); }
            catch (Exception | LinkageError e) { LOG.error("Карта не перенесена", e); }
        });
    }

    private static void start(Minecraft c) throws IOException {
        WorldAtlas atlas = AtlasClient.atlas();
        ServerData server = c.getCurrentServer();
        if (atlas == null || server == null || server.isRealm()) return; // in singleplayer Xaero draws from the world itself
        if (atlas != opened) {
            opened = atlas;
            others.clear();
            ground = Files.exists(atlas.root.resolve(Ground.FILE)) ? Ground.read(atlas.root) : new Ground(server.ip);
        }
        int x = c.player.chunkPosition().x(), z = c.player.chunkPosition().z();
        Ground here = ground;
        here.look(c.level, x, z, AROUND);
        if (busy || atlas == failed) return;

        Path game = FabricLoader.getInstance().getGameDir(), maps = game.resolve("xaero/world-map"), points = game.resolve("xaero/minimap");
        String own = name(folder(maps, server.ip), folder(points, server.ip));
        Set<String> done = done(atlas.root, own);
        boolean mine = own != null && !done.contains("xaero:" + own);
        List<ClientLevel> levels = mine ? levels(c) : null;
        ResourceKey<Level> in = c.level.dimension();
        Dim dim = DIMS.stream().filter(d -> d.id.equals(in.identifier().toString())).findFirst().orElse(null);
        run(c, atlas, () -> {
            here.write(atlas.root);
            if (mine) move(c, atlas, game, null, Set.of(own), done, levels);
            for (Path p : atlases(atlas.root)) { // is one of the other atlases of this world? only the ground can tell
                String key = "atlas:" + p.getFileName();
                if (done.contains(key) || others.contains(key) || done(p, null).contains("atlas:" + atlas.root.getFileName())) continue; // that one began as a copy of this one
                Ground there = Ground.read(p);
                Ground.Match m = here.match(there);
                if (answer(key, m)) move(c, atlas, game, new Twin(p, there.address), Set.of(), done, onGame(c, atlas, () -> levels(c)));
            }
            for (Path p : folders(maps)) { // and the maps of those who had no atlas at the old address yet
                String key = "xaero:" + p.getFileName();
                Path world = dim == null || !p.getFileName().toString().startsWith("Multiplayer_") || done.contains(key) || others.contains(key) ? null : XaeroMap.world(p.resolve(dim.map));
                if (world == null) continue;
                XaeroMap old = new XaeroMap(c.level, world);
                if (!old.covers(x, z)) continue;
                old.load(x, z, AROUND);
                Ground.Match m = onGame(c, atlas, () -> c.level.dimension() == in ? old.likeness(c.level, x, z, AROUND) : new Ground.Match(0, 0, 0));
                if (answer(key, m)) move(c, atlas, game, null, Set.of(p.getFileName().toString()), done, onGame(c, atlas, () -> levels(c)));
            }
            return null;
        });
    }

    /** An old map that is not in the atlas of this server yet. */
    public record Old(String folder, String address, long regions) {}

    /** Null when there is no server or no atlas to move a map into. */
    public static List<Old> left() {
        WorldAtlas atlas = AtlasClient.atlas();
        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (atlas == null || server == null || server.isRealm()) return null;
        List<Old> out = new ArrayList<>();
        try {
            Path game = FabricLoader.getInstance().getGameDir(), maps = game.resolve("xaero/world-map");
            Set<String> done = done(atlas.root, name(folder(maps, server.ip), folder(game.resolve("xaero/minimap"), server.ip)));
            for (Path p : folders(maps)) {
                String n = p.getFileName().toString();
                if (!n.startsWith("Multiplayer_") || done.contains("xaero:" + n)) continue;
                try (Stream<Path> s = Files.walk(p)) { out.add(new Old(n, n.substring("Multiplayer_".length()).replace("%us%", "_"), s.filter(f -> f.toString().endsWith(".zip") && !f.toString().contains("cache")).count())); }
            }
        } catch (IOException e) { LOG.warn("Не прочитана папка старых карт", e); }
        out.removeIf(o -> o.regions == 0);
        return out;
    }

    /** The player knows better: moves an old map without comparing it with the world. */
    public static void move(String folder) {
        Minecraft c = Minecraft.getInstance();
        WorldAtlas atlas = AtlasClient.atlas();
        if (atlas == null || c.level == null) return;
        if (busy) { toast(c, "Карта уже переносится", "Подожди немного, играть можно"); return; }
        Path game = FabricLoader.getInstance().getGameDir();
        failed = null;
        run(c, atlas, () -> { move(c, atlas, game, null, Set.of(folder), done(atlas.root, null), onGame(c, atlas, () -> levels(c))); return null; });
    }

    private static boolean answer(String key, Ground.Match m) {
        if (m.enough()) LOG.info("Карта другого адреса: {}{}", m, m.yes() ? ", это тот же мир" : "");
        if (m.no()) others.add(key);
        return m.yes();
    }

    /** Worlds that are never shown: the old map is rebuilt in them. */
    private static List<ClientLevel> levels(Minecraft c) {
        List<ClientLevel> out = new ArrayList<>();
        for (Dim d : DIMS) {
            ResourceKey<net.minecraft.world.level.dimension.DimensionType> type = ResourceKey.create(Registries.DIMENSION_TYPE, Identifier.parse(d.id));
            out.add(new ClientLevel(c.getConnection(), new ClientLevel.ClientLevelData(Difficulty.PEACEFUL, false, false),
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(d.id)), c.level.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(type),
                    XaeroMap.VIEW, 4, c.levelExtractor, d.sea));
        }
        return out;
    }

    private static void run(Minecraft c, WorldAtlas atlas, Job<?> job) {
        busy = true;
        Thread t = new Thread(() -> {
            try { job.run(); }
            catch (Left e) { LOG.info("Перенос карты продолжится при следующем входе"); }
            catch (Exception | LinkageError | OutOfMemoryError e) {
                failed = atlas;
                LOG.error("Карта не перенесена", e);
                toast(c, "Карта не перенеслась", "Старая карта цела, попробую ещё раз при следующем входе");
            } finally { busy = false; }
        }, "sborka-karta");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Moves the atlas of another address with the old map belonging to it, or old maps alone. */
    private static void move(Minecraft c, WorldAtlas atlas, Path game, Twin twin, Set<String> xaero, Set<String> done, List<ClientLevel> levels) throws Exception {
        long began = System.nanoTime();
        Sum sum = new Sum();
        toast(c, twin == null ? "Переношу старую карту" : "Знакомый мир, новый адрес", twin == null ? "Можно играть, это займёт пару минут" : "Переношу карту и метки, можно играть");
        if (twin != null) { // what has not been moved at the old address is moved now
            twin(c, atlas, twin.root, sum);
            String old = name(folder(game.resolve("xaero/world-map"), twin.address), folder(game.resolve("xaero/minimap"), twin.address));
            done.addAll(done(twin.root, old));
            done.add("atlas:" + twin.root.getFileName());
            if (old != null && !done.contains("xaero:" + old)) xaero = Set.of(old);
        }
        if (!xaero.isEmpty()) sum.backup = Backup.make(game);
        for (String n : xaero) {
            xaero(c, atlas, game.resolve("xaero/world-map").resolve(n), game.resolve("xaero/minimap").resolve(n), levels, sum);
            done.add("xaero:" + n);
        }
        onGame(c, atlas, () -> { atlas.save(); return 0; });
        Thread.sleep(3000); // the atlas writes its files in its own thread
        onGame(c, atlas, () -> 0);
        String copy = sum.backup == null ? "" : game.relativize(sum.backup).toString();
        StringBuilder note = new StringBuilder("chunks=" + sum.chunks + "\nwaypoints=" + sum.marks + "\nbroken=" + sum.broken + "\nbackup=" + copy + "\n");
        for (String d : done) note.append("from=").append(d).append('\n');
        Files.createDirectories(atlas.root);
        Files.writeString(atlas.root.resolve(NOTE), note);
        LOG.info("Карта перенесена: чанков {}, меток {}, нечитаемых файлов {}, за {} с, копия {}", sum.chunks, sum.marks, sum.broken, (System.nanoTime() - began) / 1_000_000_000, copy.isEmpty() ? "не нужна" : copy);
        toast(c, "Карта перенесена", "Меток: " + sum.marks + (copy.isEmpty() ? ". Карта старого адреса тоже осталась" : ". Копия старой карты лежит в папке backup-karta"));
    }

    /** Copies the atlas of the same world from another address. */
    private static void twin(Minecraft c, WorldAtlas atlas, Path root, Sum sum) throws Exception {
        WorldAtlas old = AtlasCopy.open(root);
        try {
            sum.marks += onGame(c, atlas, () -> {
                for (Waypoint w : old.markers.waypoints()) put(atlas, w.copy());
                List<Waypoint> deaths = new ArrayList<>(old.markers.deaths()), now = new ArrayList<>(atlas.markers.deaths());
                deaths.removeIf(w -> now.stream().anyMatch(x -> x.id.equals(w.id)));
                for (Waypoint w : now) atlas.markers.removeDeath(w.id); // only the last three are kept, so the older ones go in first
                for (Waypoint w : deaths) atlas.markers.addDeath(w.copy());
                for (Waypoint w : now) atlas.markers.addDeath(w);
                for (StructureMarker s : old.markers.structures()) atlas.markers.addStructure(s);
                return old.markers.waypoints().size();
            });
            for (Identifier id : old.mappedDimensions()) {
                DimensionMap to = onGame(c, atlas, () -> atlas.dimension(id));
                AtlasCopy.pieces(root, id, old.dimension(id), pieces -> {
                    sum.chunks += onGame(c, atlas, () -> {
                        int n = 0;
                        for (AtlasCopy.Piece p : pieces) if (!to.isChunkExplored(p.x(), p.z())) { to.putChunk(p.x(), p.z(), p.kinds(), p.streams()); n++; }
                        return n;
                    });
                    Thread.sleep(20);
                });
            }
        } finally { old.close(); }
    }

    /** After an interrupted attempt some waypoints are already there. */
    private static void put(WorldAtlas atlas, Waypoint w) {
        if (atlas.markers.waypointsIn(w.dimension).stream().noneMatch(x -> x.x == w.x && x.z == w.z && x.name.equals(w.name))) atlas.markers.putWaypoint(w);
    }

    private static void xaero(Minecraft c, WorldAtlas atlas, Path map, Path points, List<ClientLevel> levels, Sum sum) throws Exception {
        for (Dim d : DIMS) {
            List<Waypoint> old = XaeroPoints.read(points.resolve(d.points), d.id);
            sum.marks += onGame(c, atlas, () -> { for (Waypoint w : old) put(atlas, w); return old.size(); });
        }
        for (int i = 0; i < DIMS.size(); i++) {
            Dim d = DIMS.get(i);
            Path world = XaeroMap.world(map.resolve(d.map));
            if (world == null) continue;
            DimensionMap to = onGame(c, atlas, () -> atlas.dimension(Identifier.parse(d.id)));
            XaeroMap from = new XaeroMap(levels.get(i), world);
            for (int[] r : from.regions()) {
                List<XaeroMap.Drawn> drawn = from.draw(r[0], r[1], to::isChunkExplored);
                sum.chunks += onGame(c, atlas, () -> { // what the atlas has seen itself is newer
                    int n = 0;
                    for (XaeroMap.Drawn x : drawn) if (!to.isChunkExplored(x.x(), x.z())) { to.putChunk(x.x(), x.z(), x.cells().kinds(), x.cells().streams()); n++; }
                    return n;
                });
                Thread.sleep(20);
            }
            sum.broken += from.broken;
        }
    }

    private interface Job<T> { T run() throws Exception; }

    /** Runs a piece on the game's own thread, but only while the same atlas is still open. */
    private static <T> T onGame(Minecraft c, WorldAtlas atlas, Job<T> job) throws Exception {
        Object[] r = new Object[1];
        Exception[] bad = new Exception[1];
        c.submit(() -> {
            try { if (AtlasClient.atlas() != atlas) throw new Left(); r[0] = job.run(); }
            catch (Exception e) { bad[0] = e; }
        }).get();
        if (bad[0] != null) throw bad[0];
        @SuppressWarnings("unchecked") T t = (T) r[0];
        return t;
    }

    private static final String NOTE = "sborka-karta.txt";

    /** What is already in an atlas. The first version of the note did not say from where: it was the address's own old map. */
    private static Set<String> done(Path root, String own) throws IOException {
        Set<String> out = new LinkedHashSet<>();
        Path note = root.resolve(NOTE);
        if (!Files.exists(note)) return out;
        for (String l : Files.readAllLines(note)) if (l.startsWith("from=")) out.add(l.substring(5));
        if (out.isEmpty() && own != null) out.add("xaero:" + own);
        return out;
    }

    private static String name(Path map, Path points) { return map != null ? map.getFileName().toString() : points != null ? points.getFileName().toString() : null; }

    /** Atlases of the other addresses, the last used one first. */
    private static List<Path> atlases(Path root) throws IOException {
        return folders(root.getParent()).stream().filter(p -> !p.equals(root) && Files.exists(p.resolve(Ground.FILE)))
                .sorted(Comparator.comparingLong((Path p) -> p.resolve(Ground.FILE).toFile().lastModified()).reversed()).toList();
    }

    private static List<Path> folders(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        try (Stream<Path> s = Files.list(root)) { return s.filter(Files::isDirectory).sorted().toList(); }
    }

    /** Xaero names a server's folder after its address without the port. */
    static Path folder(Path root, String address) throws IOException {
        String host = address.trim();
        int port = host.indexOf(':') == host.lastIndexOf(':') ? host.indexOf(':') : host.lastIndexOf("]:") + 1;
        if (port > 0) host = host.substring(0, port);
        String want = plain(host);
        for (Path p : folders(root)) {
            String n = p.getFileName().toString();
            if (n.startsWith("Multiplayer_") && plain(n.substring("Multiplayer_".length())).equals(want)) return p;
        }
        return null;
    }

    private static String plain(String host) {
        return host.replace("%us%", "_").replace("[", "").replace("]", "").replace(':', '.').replaceAll("[.,]+$", "").toLowerCase(Locale.ROOT);
    }

    private static void toast(Minecraft c, String title, String text) {
        c.execute(() -> SystemToast.add(c.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal(title), Component.literal(text)));
    }
}
