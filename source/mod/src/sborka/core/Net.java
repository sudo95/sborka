package sborka.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;

/** Downloads. The pack itself comes from its GitHub repository, mods from Modrinth. */
public final class Net {
    private static final String MODRINTH = "https://cdn.modrinth.com/";
    private static final String OWN = "gh:";
    private static final List<String> BASES = bases();

    private static List<String> bases() {
        String test = System.getProperty("sborka.base");
        if (test != null) return List.of(test);
        Properties p = new Properties();
        try (InputStream in = Net.class.getResourceAsStream("/sborka.properties")) { p.load(in); }
        catch (IOException | NullPointerException e) { return List.of(); }
        String repo = p.getProperty("repo", "");
        return List.of("https://raw.githubusercontent.com/" + repo + "/main/", "https://cdn.jsdelivr.net/gh/" + repo + "@main/");
    }

    public static boolean allowed(String url) {
        return url.startsWith(MODRINTH) || (url.startsWith(OWN) && !url.contains(".."));
    }

    /** A small file from the pack's repository. */
    public static byte[] own(String path) throws IOException {
        IOException last = new IOException("адрес обновлений не задан");
        for (String base : BASES) {
            try (InputStream in = open(base + path)) { return in.readAllBytes(); }
            catch (IOException e) { last = e; }
        }
        throw last;
    }

    public static void file(Pack.Item item, Path to) throws IOException {
        List<String> urls = item.url().startsWith(OWN)
                ? BASES.stream().map(b -> b + item.url().substring(OWN.length())).toList() : List.of(item.url());
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++)
            for (String url : urls) {
                try (InputStream in = open(url)) {
                    Files.createDirectories(to.getParent());
                    Files.write(to, in.readAllBytes());
                    if (good(to, item)) return;
                    last = new IOException("файл скачался с ошибкой");
                } catch (IOException e) { last = e; }
            }
        throw new IOException("не получилось скачать " + item.name() + " (" + last.getMessage() + ")", last);
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url.replace(" ", "%20")).toURL().openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(20_000);
        c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "sborka-updater/1.0");
        if (c.getResponseCode() != 200) throw new IOException("ответ сервера " + c.getResponseCode());
        return c.getInputStream();
    }

    public static boolean good(Path f, Pack.Item item) throws IOException {
        return Files.isRegularFile(f) && Files.size(f) == item.size() && sha512(f).equals(item.sha512());
    }

    static String sha512(Path f) throws IOException {
        try (InputStream in = Files.newInputStream(f)) { return sha512(in); }
    }

    static String sha512(InputStream in) throws IOException {
        try {
            DigestInputStream d = new DigestInputStream(in, MessageDigest.getInstance("SHA-512"));
            d.transferTo(java.io.OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(d.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }
}
