package local.easychat;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.ChatEvent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;
import java.util.function.Function;
import java.util.regex.*;

/** Paper handles delivery to the final audience, including other plugins' cancellations. */
public final class ChatListener implements Listener {
    private final Main plugin;
    private final Map<UUID, Long> nextChat = new HashMap<>();

    private record Ping(UUID from, UUID to) {}

    private final Map<Ping, Long> nextPing = new HashMap<>();
    private static final PlainTextComponentSerializer PLAIN =
            PlainTextComponentSerializer.plainText();
    private static final Pattern NAME =
            Pattern.compile("(?<![\\p{L}\\p{N}_])(@?)([a-zA-Z0-9_]{1,16})(?![\\p{L}\\p{N}_])");
    private static final Pattern WORD = Pattern.compile("\\p{L}+(?:['’]\\p{L}+)*");
    private static final Pattern SECTION = Pattern.compile("(?i)§[0-9a-fklmnorx]?");
    private static final String MARKER = "\uFFFC";

    public ChatListener(Main plugin) {
        this.plugin = plugin;
    }

    void resetTimers() {
        nextChat.clear();
        nextPing.clear();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.snapshot(p);
        if (e.joinMessage() != null) e.joinMessage(announcement(p, "joinmsg"));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void quit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        nextChat.remove(id);
        nextPing.keySet().removeIf(k -> k.from.equals(id) || k.to.equals(id));
        if (e.quitMessage() != null) e.quitMessage(announcement(p, "leavemsg"));
        plugin.forget(p);
    }

    private Component announcement(Player p, String name) {
        String raw = plugin.getConfig().getString("chat." + name);
        if (!p.hasPermission("EasyChat.Chat." + name) || raw.isBlank()) return null;
        return Main.component(plugin.processPlaceholders(raw, p, null));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void death(PlayerDeathEvent event) {
        if (event.deathMessage() == null) return;
        Player p = event.getEntity(), killer = p.getKiller();
        String base =
                killer != null
                                && killer.hasPermission("EasyChat.Kill.custom")
                                && plugin.getMessagesConfig().isConfigurationSection("kill")
                        ? "kill"
                        : "death";
        if (base.equals("death") && !p.hasPermission("EasyChat.Death.custom")) return;
        String dimension =
                switch (p.getWorld().getEnvironment()) {
                    case NETHER -> "nether";
                    case THE_END -> "the_end";
                    default -> "default";
                };
        var messages = plugin.getMessagesConfig();
        String path = base + ".";
        String text =
                messages.getString(
                        path + p.getWorld().getName(),
                        messages.getString(
                                path + dimension, messages.getString(path + "default", "")));
        if (!text.isBlank())
            event.deathMessage(Main.component(plugin.processPlaceholders(text, p, killer)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void chat(ChatEvent event) {
        Player p = event.getPlayer();
        if (!p.isOnline()) {
            event.setCancelled(true);
            return;
        }
        var s = plugin.settings();
        long remaining = nextChat.getOrDefault(p.getUniqueId(), 0L) - System.currentTimeMillis();
        if (remaining > 0 && !p.hasPermission("EasyChat.Bypass.cooldown")) {
            event.setCancelled(true);
            plugin.message(
                    p,
                    "cooldown.message",
                    "&cWait {time} seconds.",
                    "time",
                    String.valueOf((remaining + 999) / 1000));
            return;
        }
        Main.Rank rank = plugin.rank(p);
        Component body = body(p, PLAIN.serialize(event.message()), rank);
        String visible = PLAIN.serialize(body);
        if (visible.isBlank()) {
            event.setCancelled(true);
            return;
        }
        if (s.mode != ChatSettings.Mode.OFF && !p.hasPermission("EasyChat.Bypass.Filter")) {
            Matcher hit = plugin.filter().matcher(visible);
            if (hit.find()) {
                if (s.config.getBoolean("badword.alert-staff")) {
                    String notice = s.config.getString("badword.alert-format");
                    if (!notice.isBlank()) {
                        var alert =
                                Main.component(
                                        plugin.template(notice, p, null, rank)
                                                .replace("{badword}", hit.group()));
                        for (Player viewer : Bukkit.getOnlinePlayers())
                            if (viewer.hasPermission("EasyChat.Admin.BadwordAlert"))
                                viewer.sendMessage(alert);
                    }
                }
                if (s.mode == ChatSettings.Mode.BLOCK) {
                    event.setCancelled(true);
                    if (s.delay > 0 && !p.hasPermission("EasyChat.Bypass.cooldown"))
                        nextChat.put(p.getUniqueId(), System.currentTimeMillis() + s.delay);
                    plugin.message(p, "filter.blocked", "&cThat message contains a blocked word.");
                    return;
                }
                if (s.mode == ChatSettings.Mode.MASK)
                    body =
                            Component.text(
                                    hit.replaceAll(
                                            Matcher.quoteReplacement(
                                                    s.config.getString(
                                                            "badword.replacement", "***"))));
            }
        }
        event.viewers()
                .removeIf(viewer ->
                        viewer instanceof Player recipient && plugin.isIgnored(recipient, p));
        event.message(body);
        Function<Component, Component> frame = frame(p, rank);
        event.renderer(
                ChatRenderer.viewerUnaware((source, display, message) -> frame.apply(message)));
    }

    Component render(Player p, Component body) {
        return frame(p, plugin.rank(p)).apply(body);
    }

    private Function<Component, Component> frame(Player p, Main.Rank rank) {
        var c = plugin.getConfig();
        String fmt = c.getString("chat.formats." + rank.group(), c.getString("chat.format"));
        Component frame =
                Main.component(plugin.template(fmt.replace("{message}", MARKER), p, null, rank));
        return body ->
                frame.replaceText(builder -> builder.matchLiteral(MARKER).once().replacement(body));
    }

    private Component body(Player p, String raw, Main.Rank rank) {
        // Expand only configured shortcuts and trusted built-in names. Never send raw user text to
        // PAPI.
        var s = plugin.settings();
        raw = SECTION.matcher(raw).replaceAll("");
        var matcher = s.shortcut.matcher(raw);
        Map<String, String> expanded = new HashMap<>();
        StringBuilder out = new StringBuilder();
        int start = 0;
        boolean cap =
                s.config.getBoolean("caps.enabled") && !p.hasPermission("EasyChat.Bypass.Caps");
        while (matcher.find()) {
            appendUser(p, raw.substring(start, matcher.start()), cap, out);
            out.append(
                    expanded.computeIfAbsent(
                            matcher.group(),
                            key -> Main.color(plugin.template(key, p, null, rank))));
            start = matcher.end();
        }
        appendUser(p, raw.substring(start), cap, out);
        return LegacyComponentSerializer.legacySection().deserialize(out.toString());
    }

    private void appendUser(Player p, String text, boolean cap, StringBuilder out) {
        int start = 0;
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '&') continue;
            char code = Character.toLowerCase(text.charAt(i + 1));
            boolean color = "0123456789abcdef".indexOf(code) >= 0;
            if (!color && "klmnor".indexOf(code) < 0) continue;
            String node = color ? "EasyChat.Color." : "EasyChat.Format.";
            boolean allowed = p.hasPermission(node + "*") || p.hasPermission(node + "&" + code);
            // Keep ordinary text such as R&D for players without formatting permissions.
            if (!allowed && i > start && Character.isLetterOrDigit(text.charAt(i - 1))) continue;
            appendWordText(text.substring(start, i), cap, out);
            if (allowed) out.append('§').append(code);
            start = i + 2;
            i++;
        }
        appendWordText(text.substring(start), cap, out);
    }

    private void appendWordText(String text, boolean cap, StringBuilder out) {
        if (!cap) {
            out.append(text);
            return;
        }
        var config = plugin.getConfig();
        int min = config.getInt("caps.min-letters"), percent = config.getInt("caps.max-percent");
        out.append(
                WORD.matcher(text)
                        .replaceAll(m -> {
                            String word = m.group();
                            long letters = word.codePoints().filter(Character::isLetter).count();
                            long upper = word.codePoints().filter(Character::isUpperCase).count();
                            return letters >= min && upper * 100 > letters * percent
                                    ? word.toLowerCase(Locale.ROOT)
                                    : word;
                        }));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void delivered(ChatEvent event) {
        Player sender = event.getPlayer();
        var s = plugin.settings();
        long now = System.currentTimeMillis();
        if (s.delay > 0 && !sender.hasPermission("EasyChat.Bypass.cooldown"))
            nextChat.put(sender.getUniqueId(), now + s.delay);
        if (!s.config.getBoolean("mention.enabled")) return;
        Matcher matches = NAME.matcher(PLAIN.serialize(event.message()));
        Set<String> names = new HashSet<>();
        while (matches.find()) {
            if (!matches.group(1).isEmpty() || !s.config.getBoolean("mention.require-at"))
                names.add(matches.group(2).toLowerCase(Locale.ROOT));
        }
        if (names.isEmpty()) return;
        for (var audience : event.viewers()) {
            if (!(audience instanceof Player target)
                    || target == sender
                    || !target.isOnline()
                    || !names.contains(target.getName().toLowerCase(Locale.ROOT))
                    || !plugin.isMentionEnabled(target)
                    || plugin.isIgnored(target, sender)
                    || !target.canSee(sender)) continue;
            var id = new Ping(sender.getUniqueId(), target.getUniqueId());
            if (nextPing.getOrDefault(id, 0L) > now) continue;
            if (s.mentionDelay > 0) nextPing.put(id, now + s.mentionDelay);
            if (s.sound != null)
                target.playSound(
                        target.getLocation(),
                        s.sound,
                        (float) s.config.getDouble("mention.volume"),
                        (float) s.config.getDouble("mention.pitch"));
            String action =
                    s.config.getString(
                            "mention.actionbar", s.messages.getString("mention.actionbar"));
            if (!action.isBlank())
                target.sendActionBar(
                        Main.component(plugin.processPlaceholders(action, sender, null)));
        }
    }
}
