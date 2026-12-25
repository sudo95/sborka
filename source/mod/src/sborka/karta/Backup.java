package sborka.karta;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Packs the whole old map with its waypoints and settings into backup-karta and reads the result back to be sure. */
final class Backup {
    private Backup() {}

    static Path make(Path game) throws IOException {
        List<Path> files = new ArrayList<>();
        for (String root : List.of("xaero", "config/xaero")) {
            if (!Files.isDirectory(game.resolve(root))) continue;
            try (Stream<Path> s = Files.walk(game.resolve(root))) {
                s.filter(p -> Files.isRegularFile(p) && !drawnAgain(game.relativize(p))).sorted().forEach(files::add);
            }
        }
        long size = 0, newest = 0;
        for (Path p : files) { size += Files.size(p); newest = Math.max(newest, Files.getLastModifiedTime(p).toMillis()); }

        Path dir = game.resolve("backup-karta");
        Files.createDirectories(dir);
        try (Stream<Path> s = Files.list(dir)) {
            for (Path old : s.filter(p -> p.getFileName().toString().matches("xaero-.*\\.zip")).toList())
                if (Files.getLastModifiedTime(old).toMillis() > newest && whole(old, files.size())) return old;
        }
        if (Files.getFileStore(dir).getUsableSpace() < size * 2 + (100L << 20)) throw new IOException("мало места на диске для копии карты");

        String name = "xaero-" + DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss").format(LocalDateTime.now()) + ".zip";
        Path part = dir.resolve(name + ".part"), to = dir.resolve(name);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(part))) {
            z.setLevel(Deflater.BEST_SPEED);
            for (Path p : files) {
                ZipEntry e = new ZipEntry(game.relativize(p).toString().replace('\\', '/'));
                e.setLastModifiedTime(Files.getLastModifiedTime(p));
                z.putNextEntry(e);
                Files.copy(p, z);
                z.closeEntry();
            }
        }
        if (!whole(part, files.size())) throw new IOException("копия карты записалась с ошибкой");
        return Files.move(part, to, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Xaero's ready-made pictures: large, and it makes them again from the map itself. */
    private static boolean drawnAgain(Path p) {
        for (Path x : p) if (x.toString().equals("cache") || x.toString().startsWith("cache_")) return true;
        return false;
    }

    private static boolean whole(Path zip, int files) {
        try (ZipFile z = new ZipFile(zip.toFile())) {
            if (z.size() != files) return false;
            for (ZipEntry e : z.stream().toList()) try (InputStream in = z.getInputStream(e)) { // also checks the checksums
                if (in.transferTo(java.io.OutputStream.nullOutputStream()) != e.getSize()) return false;
            }
            return true;
        } catch (IOException e) { return false; }
    }
}
