package sborka.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Switches on the resource packs that come with the pack. Each one only once: what the player switches off stays off. */
public final class ResourcePacks {
    private static final Pattern NAME = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final String KEY = "resourcePacks:";

    /** Has to run before the game reads options.txt. */
    public static void enable(Path dir) throws IOException {
        Path state = dir.resolve("sborka/installed.zip"), memo = dir.resolve("sborka/resourcepacks.txt"), options = dir.resolve("options.txt");
        if (!Files.exists(state) || !Files.exists(options)) return;
        Set<String> ours = new Pack(Files.readAllBytes(state)).files.values().stream()
                .filter(i -> i.path().startsWith("resourcepacks/") && Files.exists(dir.resolve(i.path()))).map(i -> "file/" + i.name())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> known = Files.exists(memo) ? new LinkedHashSet<>(Files.readAllLines(memo)) : new LinkedHashSet<>();
        if (known.equals(ours)) return;

        List<String> lines = new ArrayList<>(Files.readAllLines(options));
        int at = 0;
        while (at < lines.size() && !lines.get(at).startsWith(KEY)) at++;
        List<String> on = new ArrayList<>();
        if (at < lines.size()) for (Matcher m = NAME.matcher(lines.get(at)); m.find(); ) on.add(m.group(1));

        List<String> gone = known.stream().filter(k -> !ours.contains(k)).toList(); // an older version of the same pack
        boolean switchedOff = !gone.isEmpty() && gone.stream().noneMatch(on::contains);
        on.removeAll(gone);
        if (!switchedOff) for (String o : ours) if (!known.contains(o) && !on.contains(o)) on.add(o);

        String line = KEY + on.stream().map(s -> '"' + s + '"').collect(Collectors.joining(",", "[", "]"));
        if (at < lines.size()) lines.set(at, line); else lines.add(line);
        Files.write(options, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
        Files.write(memo, ours);
    }
}
