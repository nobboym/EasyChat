package local.easychat;

import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

final class ChatSettings {
    enum Mode {
        ALERT,
        MASK,
        BLOCK,
        OFF
    }

    final YamlConfiguration config, messages;
    final String source;
    final long delay, mentionDelay;
    final Mode mode;
    final Sound sound;
    final Set<String> configured;
    final Pattern shortcut;
    final Map<String, String> shortcuts;

    private static YamlConfiguration read(Main plugin, String name, String source)
            throws Exception {
        var file = new YamlConfiguration();
        file.loadFromString(source);
        var defaults = new YamlConfiguration();
        try (Reader in =
                new InputStreamReader(
                        Objects.requireNonNull(plugin.getResource(name)), StandardCharsets.UTF_8)) {
            defaults.load(in);
        }
        for (String path : defaults.getKeys(true)) {
            if (!file.contains(path)) continue;
            if (defaults.isString(path) && !file.isString(path) && !path.equals("badword.mode"))
                throw new IllegalArgumentException(name + " requires text at " + path);
            if (defaults.isBoolean(path) && !file.isBoolean(path))
                throw new IllegalArgumentException(name + " requires true or false at " + path);
            if (defaults.isConfigurationSection(path) && !file.isConfigurationSection(path))
                throw new IllegalArgumentException(name + " requires a section at " + path);
        }
        file.setDefaults(defaults);
        return file;
    }

    ChatSettings(Main plugin, String candidate) throws Exception {
        Path root = plugin.getDataFolder().toPath();
        source = candidate == null ? Files.readString(root.resolve("config.yml")) : candidate;
        config = read(plugin, "config.yml", source);
        messages = read(plugin, "messages.yml", Files.readString(root.resolve("messages.yml")));
        var words = new YamlConfiguration();
        words.load(root.resolve("badwords.yml").toFile());
        if (!words.isList("badwords"))
            throw new IllegalArgumentException("badwords.yml must contain a badwords list");
        Set<String> list = new LinkedHashSet<>();
        for (Object raw : words.getList("badwords", List.of())) {
            if (!(raw instanceof String word) || word.isBlank())
                throw new IllegalArgumentException("Every filtered word must be text");
            list.add(word.strip().toLowerCase(Locale.ROOT));
        }
        configured = Set.copyOf(list);
        delay = Math.round(number("chat.cooldown", 0, 3600) * 1000);
        mentionDelay = Math.round(number("mention.cooldown", 0, 3600) * 1000);
        integer("caps.max-percent", 0, 100);
        integer("caps.min-letters", 1, 256);
        number("mention.volume", 0, 10);
        number("mention.pitch", 0, 2);
        String soundName = config.getString("mention.sound").strip().toUpperCase(Locale.ROOT);
        sound = "NONE".equals(soundName) ? null : Sound.valueOf(soundName);
        mode =
                Boolean.FALSE.equals(config.get("badword.mode"))
                        ? Mode.OFF
                        : Mode.valueOf(
                                config.getString("badword.mode", "ALERT").toUpperCase(Locale.ROOT));
        validateFormat("chat.format");
        for (String group :
                Objects.requireNonNull(config.getConfigurationSection("chat.formats"))
                        .getKeys(false)) validateFormat("chat.formats." + group);
        for (String group :
                Objects.requireNonNull(config.getConfigurationSection("ranks")).getKeys(false))
            if (!config.isString("ranks." + group))
                throw new IllegalArgumentException("Invalid rank color for " + group);
        if (!config.isList("api.allowed-plugins")
                || config.getList("api.allowed-plugins", List.of()).stream()
                        .anyMatch(x -> !(x instanceof String)))
            throw new IllegalArgumentException("Expected a list of plugin names");
        Map<String, String> custom = new HashMap<>();
        var section = config.getConfigurationSection("placeholders");
        if (section != null)
            for (String key : section.getKeys(false)) {
                if (key.isBlank() || key.equals("{message}") || !section.isString(key))
                    throw new IllegalArgumentException("Invalid shortcut " + key);
                custom.put(key, section.getString(key));
            }
        shortcuts = Map.copyOf(custom);
        var keys = new ArrayList<>(custom.keySet());
        keys.addAll(
                List.of(
                        "{player}",
                        "{player_displayname}",
                        "{player_world}",
                        "{player_health}",
                        "{player_max_health}",
                        "{money}",
                        "{balance}",
                        "{group}",
                        "{prefix}",
                        "{suffix}"));
        shortcut = Pattern.compile(alternatives(keys));
    }

    static String alternatives(Collection<String> tokens) {
        return String.join(
                "|",
                tokens.stream()
                        .sorted(Comparator.comparingInt(String::length).reversed())
                        .map(Pattern::quote)
                        .toList());
    }

    static Pattern filter(Set<String> words) {
        if (words.isEmpty()) return Pattern.compile("(?!)");
        return Pattern.compile(
                "(?<![\\p{L}\\p{N}_])(?:" + alternatives(words) + ")(?![\\p{L}\\p{N}_])",
                Pattern.UNICODE_CASE | Pattern.CASE_INSENSITIVE);
    }

    private double number(String path, double min, double max) {
        Object raw = config.get(path);
        if (!(raw instanceof Number n)
                || !Double.isFinite(n.doubleValue())
                || n.doubleValue() < min
                || n.doubleValue() > max)
            throw new IllegalArgumentException(path + " must be between " + min + " and " + max);
        return n.doubleValue();
    }

    private void integer(String key, int min, int max) {
        if (!config.isInt(key))
            throw new IllegalArgumentException("Expected a whole number at " + key);
        number(key, min, max);
    }

    private void validateFormat(String path) {
        String text = config.getString(path);
        if (text == null
                || !config.isString(path)
                || text.indexOf("{message}") < 0
                || text.indexOf("{message}") != text.lastIndexOf("{message}"))
            throw new IllegalArgumentException(path + " must contain {message} exactly once");
    }

    // Edit one scalar, keeping custom comments and formatting. Refuse to overwrite unsaved edits.
    ChatSettings edit(Main plugin, String path, String value) throws Exception {
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        if (!Files.readString(file).equals(source))
            throw new IOException("Run /easychat reload before opening the editor again");
        String[] parts = path.split("\\.", 2);
        Matcher header =
                Pattern.compile("(?m)^" + Pattern.quote(parts[0]) + ":[ \\t]*(?:#.*)?$")
                        .matcher(source);
        String changed;
        if (!header.find()) {
            if (config.contains(parts[0], true))
                throw new IOException("Edit inline or quoted YAML mappings in config.yml");
            changed = source + "\n" + parts[0] + ":\n  " + parts[1] + ": " + value + "\n";
        } else {
            int start = header.end();
            Matcher next = Pattern.compile("(?m)^[A-Za-z0-9_-]+:").matcher(source);
            int end = next.find(start) ? next.start() : source.length();
            Matcher line =
                    Pattern.compile(
                                    "(?m)^([ \\t]+"
                                            + Pattern.quote(parts[1])
                                            + ":[ \\t]*)[^#\\r\\n]+?([ \\t]*(?:#.*)?)$")
                            .matcher(source)
                            .region(start, end);
            if (line.find())
                changed =
                        source.substring(0, line.start())
                                + line.group(1)
                                + value
                                + line.group(2)
                                + source.substring(line.end());
            else if (config.contains(path, true))
                throw new IOException("Edit inline or quoted YAML keys in config.yml");
            else
                changed =
                        source.substring(0, start)
                                + (source.contains("\r\n") ? "\r\n" : "\n")
                                + "  "
                                + parts[1]
                                + ": "
                                + value
                                + source.substring(start);
        }
        var settings = new ChatSettings(plugin, changed);
        if (!value.replace("'", "").equalsIgnoreCase(String.valueOf(settings.config.get(path))))
            throw new IllegalArgumentException("Edit " + path + " directly in config.yml");
        for (String key : config.getKeys(true)) {
            if (!path.equals(key)
                    && !config.isConfigurationSection(key)
                    && !Objects.equals(config.get(key), settings.config.get(key)))
                throw new IOException("Would change an unrelated key. Edit config.yml manually.");
        }
        Path tmp = Files.createTempFile(file.getParent(), "easychat-", ".tmp");
        try {
            Files.writeString(tmp, changed);
            Files.move(
                    tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return settings;
    }
}
