package sborka.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/** Runs after the game has closed. Either everything is applied or everything is put back. */
public final class Apply {
    interface Undo { void run() throws IOException; }

    private final Path dir, home, backup;
    private final Deque<Undo> undo = new ArrayDeque<>();

    Apply(Path dir) {
        this.dir = dir;
        home = dir.resolve("sborka");
        backup = dir.resolve("backup-sborka-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
    }

    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]);
        StatusWindow window = StatusWindow.open();
        String result, message;
        try {
            var game = ProcessHandle.of(Long.parseLong(args[1]));
            if (game.isPresent()) game.get().onExit().get(10, TimeUnit.MINUTES);
            message = new Apply(dir).run();
            result = "ok";
        } catch (Exception e) {
            e.printStackTrace();
            result = e instanceof TimeoutException ? "игра так и не закрылась" : String.valueOf(e.getMessage());
            message = "Причина: " + result + ".\n\nСборка осталась прежней, играть можно. Обновление предложу снова при запуске игры.";
        }
        Path file = dir.resolve("sborka/result.txt");
        Files.writeString(file, result);
        System.out.println(result);
        window.finish(result.equals("ok"), message, file);
    }

    /** Returns the text for the player. */
    String run() throws IOException {
        Path stage = home.resolve("update");
        byte[] zip = Files.readAllBytes(stage.resolve("new.zip"));
        Pack now = new Pack(Files.readAllBytes(home.resolve("installed.zip"))), next = new Pack(zip);
        try {
            for (Pack.Item i : now.files.values()) {
                Path f = dir.resolve(i.path());
                if (!next.files.containsKey(i.path()) && Files.exists(f)) toBackup(f);
            }
            for (Pack.Item i : next.files.values()) {
                if (!Updater.wanted(dir, now, i)) continue;
                Path from = stage.resolve("files").resolve(i.name()), to = dir.resolve(i.path());
                if (!Net.good(from, i)) throw new IOException("файл обновления повреждён: " + i.name());
                if (Files.exists(to)) toBackup(to);
                Files.createDirectories(to.getParent());
                retry(() -> Files.move(from, to));
                undo.push(() -> Files.move(to, from));
            }
            for (var e : next.settings.entrySet())
                if (!Arrays.equals(now.settings.get(e.getKey()), e.getValue())) setting(e.getKey(), e.getValue());
            options(now, next);
            Path fabric = dir.resolve("versions").resolve(next.info.fabric).resolve(next.info.fabric + ".json");
            if (next.info.fabric.matches("[\\w.+-]+") && !Files.exists(fabric) && Files.isDirectory(dir.resolve("versions"))) write(fabric, next.fabricJson);
            write(home.resolve("installed.zip"), zip);
        } catch (IOException | RuntimeException e) {
            while (!undo.isEmpty())
                try { undo.pop().run(); } catch (IOException x) { x.printStackTrace(); }
            throw e;
        }
        return "Сборка обновлена до версии " + next.info.version + "."
                + (next.info.fabric.equals(now.info.fabric) ? "" : "\nВ лаунчере выбери версию " + next.info.fabric + ".");
    }

    private void setting(String path, byte[] data) throws IOException {
        Path f = dir.resolve(path);
        if (path.equals("config/iris.properties") && Files.exists(f)) { // shader on or off is the player's choice
            String mine = Files.readString(f).contains("enableShaders=false") ? "enableShaders=false" : "enableShaders=true";
            data = Pack.text(data).replaceFirst("enableShaders=\\w+", mine).getBytes(StandardCharsets.UTF_8);
        }
        write(f, data);
    }

    /** Only what the update changed. Binds always, graphics only where the player kept the pack's value. */
    private void options(Pack now, Pack next) throws IOException {
        Path f = dir.resolve("options.txt");
        if (!Files.exists(f)) return;
        Map<String, String> mine = new LinkedHashMap<>(Pack.options(Files.readAllBytes(f))), was = Map.copyOf(mine);
        next.binds.forEach((k, v) -> { if (!Objects.equals(now.binds.get(k), v)) mine.put(k, v); });
        next.graphics.forEach((k, v) -> {
            String old = now.graphics.get(k);
            if (!Objects.equals(old, v) && (mine.get(k) == null || mine.get(k).equals(old))) mine.put(k, v);
        });
        if (mine.equals(was)) return;
        StringBuilder s = new StringBuilder();
        mine.forEach((k, v) -> s.append(k).append(':').append(v).append('\n'));
        write(f, s.toString().getBytes(StandardCharsets.UTF_8));
    }

    private Path backupPath(Path f) throws IOException {
        Path to = backup.resolve(dir.relativize(f).toString());
        Files.createDirectories(to.getParent());
        return to;
    }

    private void toBackup(Path f) throws IOException {
        Path to = backupPath(f);
        retry(() -> Files.move(f, to));
        undo.push(() -> Files.move(to, f, StandardCopyOption.REPLACE_EXISTING));
    }

    private void write(Path f, byte[] data) throws IOException {
        if (Files.exists(f)) {
            byte[] old = Files.readAllBytes(f);
            if (Arrays.equals(old, data)) return;
            if (!f.startsWith(home)) Files.write(backupPath(f), old);
            undo.push(() -> Files.write(f, old));
        } else undo.push(() -> Files.deleteIfExists(f));
        Files.createDirectories(f.getParent());
        retry(() -> Files.write(f, data));
    }

    /** Windows may keep a file busy for a moment after the game has closed. */
    private static void retry(Undo action) throws IOException {
        for (int i = 0; ; i++) {
            try { action.run(); return; }
            catch (IOException e) {
                if (i == 20) throw new IOException("файл занят другой программой: " + e.getMessage(), e);
                try { Thread.sleep(500); } catch (InterruptedException x) { throw e; }
            }
        }
    }

    static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        List<Path> all;
        try (Stream<Path> s = Files.walk(p)) { all = s.sorted(Comparator.reverseOrder()).toList(); }
        for (Path x : all) Files.deleteIfExists(x);
    }
}
