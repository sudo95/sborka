package sborka.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** One version of the modpack: what to download, which settings to put where. */
public final class Pack {
    public record Item(String path, String url, long size, String sha512) {
        public String name() { return path.substring(path.lastIndexOf('/') + 1); }
    }

    private static final Pattern FILE = Pattern.compile("(mods/[^/\\\\:*?\"<>|]+\\.jar|(shaderpacks|resourcepacks)/[^/\\\\:*?\"<>|]+\\.zip)");
    private static final Pattern SETTING = Pattern.compile("(config|shaderpacks)/[^\\\\:*?\"<>|]+");

    public final Map<String, Item> files = new LinkedHashMap<>();
    public final Map<String, byte[]> settings = new LinkedHashMap<>();
    public final Map<String, String> binds, graphics;
    public final Info info;
    public final byte[] fabricJson;

    public Pack(byte[] zip) throws IOException {
        Map<String, byte[]> all = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) if (!e.isDirectory()) all.put(e.getName(), in.readAllBytes());
        }
        for (String need : List.of("info.txt", "files.tsv", "binds.txt", "graphics.txt", "fabric.json"))
            if (!all.containsKey(need)) throw new IOException("в сборке нет " + need);
        info = new Info(text(all.get("info.txt")));
        for (String l : lines(all.get("files.tsv"))) {
            String[] p = l.split("\t");
            Item i = new Item(p[0], p[1], Long.parseLong(p[2]), p[3]);
            if (!FILE.matcher(i.path).matches() || !Net.allowed(i.url)) throw new IOException("недопустимый файл в сборке: " + i.path);
            files.put(i.path, i);
        }
        binds = options(all.get("binds.txt"));
        graphics = options(all.get("graphics.txt"));
        fabricJson = all.get("fabric.json");
        for (var e : all.entrySet()) {
            if (!e.getKey().startsWith("overrides/")) continue;
            String path = e.getKey().substring("overrides/".length());
            if (!SETTING.matcher(path).matches() || List.of(path.split("/")).contains("..")) throw new IOException("недопустимый файл в сборке: " + path);
            settings.put(path, e.getValue());
        }
    }

    static String text(byte[] b) { return new String(b, StandardCharsets.UTF_8); }

    static List<String> lines(byte[] b) { return text(b).lines().filter(l -> !l.isBlank()).toList(); }

    static Map<String, String> options(byte[] b) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String l : lines(b)) {
            int i = l.indexOf(':');
            if (i > 0) m.put(l.substring(0, i), l.substring(i + 1));
        }
        return m;
    }

    /** key=value lines; "change" may repeat. */
    public static final class Info {
        public final int version;
        public final String date, fabric, path, sha512;
        public final List<String> changes = new ArrayList<>();

        public Info(String text) throws IOException {
            Map<String, String> m = new LinkedHashMap<>();
            for (String l : lines(text.getBytes(StandardCharsets.UTF_8))) {
                int i = l.indexOf('=');
                if (i <= 0) continue;
                if (l.startsWith("change=")) changes.add(l.substring(i + 1).trim());
                else m.put(l.substring(0, i).trim(), l.substring(i + 1).trim());
            }
            try { version = Integer.parseInt(m.getOrDefault("version", "")); }
            catch (NumberFormatException e) { throw new IOException("не понимаю описание сборки"); }
            date = m.getOrDefault("date", "");
            fabric = m.getOrDefault("fabric", "");
            path = m.getOrDefault("path", "");
            sha512 = m.getOrDefault("sha512", "");
        }
    }
}
