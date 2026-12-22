package sborka.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Runs inside the game: finds an update and downloads it. Nothing in use is touched here, see Apply. */
public final class Updater {
    final Path dir, home, stage;

    public Updater(Path minecraft) {
        dir = minecraft;
        home = dir.resolve("sborka");
        stage = home.resolve("update");
    }

    Path installedZip() { return home.resolve("installed.zip"); }

    /** False when the mod was simply copied somewhere without the pack. */
    public boolean active() { return Files.isRegularFile(installedZip()); }

    public Pack.Info installed() throws IOException { return new Pack(Files.readAllBytes(installedZip())).info; }

    /** Null when there is nothing newer. */
    public Pack.Info check() throws IOException {
        if (!active()) return null;
        Pack.Info latest = new Pack.Info(Pack.text(Net.own("latest.txt")));
        return latest.version > installed().version ? latest : null;
    }

    public void prepare(Pack.Info latest, Path modJar, Consumer<String> status) throws IOException {
        Apply.deleteTree(stage);
        Files.createDirectories(stage);
        status.accept("Скачиваю описание сборки…");
        byte[] zip = Net.own(latest.path);
        if (!Net.sha512(new ByteArrayInputStream(zip)).equals(latest.sha512)) throw new IOException("описание сборки скачалось с ошибкой");
        Pack now = new Pack(Files.readAllBytes(installedZip())), next = new Pack(zip);
        if (next.info.version != latest.version) throw new IOException("версия сборки не совпала");

        List<Pack.Item> need = new ArrayList<>();
        for (Pack.Item i : next.files.values()) if (wanted(dir, now, i)) need.add(i);
        int n = 0;
        for (Pack.Item i : need) {
            status.accept("Скачиваю " + (++n) + " из " + need.size() + ": " + i.name());
            Net.file(i, stage.resolve("files").resolve(i.name()));
        }
        Files.copy(modJar, stage.resolve("apply.jar"));
        Files.write(stage.resolve("new.zip"), zip); // last: marks the update as complete
    }

    /** A mod the player removed on purpose stays removed until the pack changes that mod. */
    static boolean wanted(Path dir, Pack now, Pack.Item i) throws IOException {
        Path here = dir.resolve(i.path());
        if (Net.good(here, i)) return false;
        Pack.Item before = now.files.get(i.path());
        return before == null || !before.sha512().equals(i.sha512()) || Files.exists(here);
    }

    /** Starts a small separate program that waits for the game to close and then swaps the files. */
    public void applyAfterExit() throws IOException {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path java = Files.exists(bin.resolve("javaw.exe")) ? bin.resolve("javaw.exe") : bin.resolve(Files.exists(bin.resolve("java.exe")) ? "java.exe" : "java");
        Process p = new ProcessBuilder(java.toString(), "-Xmx256m", "-Dapple.awt.application.name=Сборка", "-cp", stage.resolve("apply.jar").toString(),
                "sborka.core.Apply", dir.toAbsolutePath().toString(), Long.toString(ProcessHandle.current().pid()))
                .directory(home.toFile()).redirectErrorStream(true).redirectOutput(home.resolve("update.log").toFile()).start();
        p.getOutputStream().close();
    }

    /** What the last update ended with: null, "ok" or an error text. Reported once. */
    public String lastResult() throws IOException {
        Path r = home.resolve("result.txt");
        if (!Files.exists(r)) return null;
        String s = Files.readString(r).trim();
        Files.delete(r); // also closes the "you can start the game" window
        try { Apply.deleteTree(stage); }
        catch (IOException e) { /* that window may still hold its file, the next update cleans up */ }
        return s;
    }
}
