package local.easychat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.milkbowl.vault.chat.Chat;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class Main extends JavaPlugin {
    private Chat vaultChat;
    private LuckPerms luckPerms;
    private APIManager api;
    private SettingsMenu menu;
    private ChatListener listener;
    private ChatSettings settings;
    ChatPreferences preferences;
    private Set<String> badWords = Set.of();
    private Pattern filter;
    private Runnable unregister;
    private boolean papi;

    record PreferenceView(boolean mentions, int ignored) {}

    private final Map<UUID, PreferenceView> views = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        for (String resource : List.of("config.yml", "badwords.yml", "messages.yml"))
            if (!new File(getDataFolder(), resource).exists()) saveResource(resource, false);
        try {
            install(new ChatSettings(this, null));
        } catch (Exception error) {
            getLogger().severe("Cannot load EasyChat settings. " + error.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        preferences = new ChatPreferences(this);
        api = new APIManager(this);
        try {
            luckPerms = LuckPermsProvider.get();
        } catch (LinkageError | RuntimeException ignored) {
            luckPerms = null;
        }
        try {
            vaultChat = getServer().getServicesManager().load(Chat.class);
        } catch (LinkageError | RuntimeException ignored) {
            vaultChat = null;
        }
        var manager = Bukkit.getPluginManager();
        listener = new ChatListener(this);
        menu = new SettingsMenu(this);
        manager.registerEvents(listener, this);
        manager.registerEvents(menu, this);
        manager.registerEvents(api, this);
        IgnoreCommand ignore = new IgnoreCommand(this);
        Objects.requireNonNull(getCommand("ignore")).setExecutor(ignore);
        Objects.requireNonNull(getCommand("ignore")).setTabCompleter(ignore);
        Bukkit.getOnlinePlayers().forEach(this::snapshot);
        if (manager.isPluginEnabled("PlaceholderAPI")) {
            try {
                var bridge = new EasyChatExpansion(this);
                papi = true;
                if (bridge.register()) unregister = bridge::unregister;
                else getLogger().warning("PlaceholderAPI already has an easychat expansion");
            } catch (LinkageError | RuntimeException error) {
                papi = false;
                getLogger().warning("PlaceholderAPI hook unavailable");
            }
        }
        getLogger().info("EasyChat " + getPluginMeta().getVersion() + " ready. " + status());
    }

    @Override
    public void onDisable() {
        if (menu != null) menu.closeAll();
        if (unregister != null) unregister.run();
        views.clear();
    }

    private String status() {
        return "Cooldown "
                + settings.config.getDouble("chat.cooldown")
                + "s | Filter "
                + settings.mode
                + " | LuckPerms "
                + (luckPerms != null)
                + " | Vault chat "
                + (vaultChat != null)
                + " | PlaceholderAPI "
                + papi;
    }

    void snapshot(Player player) {
        views.put(
                player.getUniqueId(),
                new PreferenceView(
                        isMentionEnabled(player), preferences.getIgnoredPlayers(player).size()));
    }

    void forget(Player player) {
        views.remove(player.getUniqueId());
    }

    PreferenceView view(UUID id) {
        return views.get(id);
    }

    ChatSettings settings() {
        return settings;
    }

    @Override
    public FileConfiguration getConfig() {
        return settings == null ? super.getConfig() : settings.config;
    }

    public FileConfiguration getMessagesConfig() {
        return settings.messages;
    }

    public Chat getVaultChat() {
        return vaultChat;
    }

    public LuckPerms getLuckPerms() {
        return luckPerms;
    }

    public APIManager getApiManager() {
        return api;
    }

    public Set<String> getBadWords() {
        return badWords;
    }

    Pattern filter() {
        return filter;
    }

    private void setWords(Set<String> words) {
        Pattern compiled = ChatSettings.filter(words);
        badWords = Set.copyOf(words);
        filter = compiled;
    }

    void updateWords() {
        Set<String> active = new HashSet<>(settings.configured);
        if (api != null) active.addAll(api.extraWords());
        setWords(active);
    }

    public void addBadWord(String word) {
        if (word == null || word.isBlank()) return;
        Set<String> next = new HashSet<>(badWords);
        next.add(word.strip().toLowerCase(Locale.ROOT));
        setWords(next);
    }

    public void removeBadWord(String word) {
        if (word == null || word.isBlank()) return;
        Set<String> next = new HashSet<>(badWords);
        next.remove(word.strip().toLowerCase(Locale.ROOT));
        setWords(next);
    }

    private void install(ChatSettings candidate) {
        settings = candidate;
        if (api != null) api.recheck();
        updateWords();
        if (listener != null) listener.resetTimers();
    }

    private boolean reloadSettings() {
        try {
            ChatSettings next = new ChatSettings(this, null);
            install(next);
            menu.closeAll();
            return true;
        } catch (Exception error) {
            getLogger().warning("Rejected EasyChat configuration. " + error.getMessage());
            return false;
        }
    }

    public void reloadEverything() {
        reloadSettings();
    }

    void adjust(Player player, String key, String value) {
        if (!player.hasPermission("EasyChat.Admin")) return;
        try {
            install(settings.edit(this, key, value));
            menu.refreshOpen();
        } catch (Exception error) {
            getLogger().warning("Editor change rejected. " + error.getMessage());
            message(player, "admin.failed", "&cCheck the configuration and reload.");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        Player player = sender instanceof Player p ? p : null;
        if (command.getName().equals("mention")) {
            if (player == null) {
                sender.sendMessage("Use /mention in game.");
                return true;
            }
            if (args.length > 1 || !List.of("", "on", "off", "status").contains(sub)) {
                message(player, "mention.usage", "&7/mention [on|off|status]");
                return true;
            }
            if (sub.isEmpty()
                    || (sub.equals("on") && !isMentionEnabled(player))
                    || (sub.equals("off") && isMentionEnabled(player))) toggleMention(player);
            else mentionStatus(player);
            return true;
        }
        if (!command.getName().equals("easychat")) return false;
        boolean admin = sender.hasPermission("EasyChat.Admin");
        if (args.length > 1
                || sub.isBlank()
                || sub.equals("help")
                || !Set.of("status", "editor", "reload", "preview").contains(sub)) {
            respond(sender, "help.player", "&e/easychat preview &7| &e/mention &7| &e/ignore");
            if (admin)
                respond(
                        sender,
                        "help.admin",
                        "&e/easychat reload &7| &e/easychat editor &7| &e/easychat status");
            return true;
        }
        if (sub.equals("preview")) {
            if (player == null) sender.sendMessage("Use /easychat preview in game.");
            else
                player.sendMessage(
                        listener.render(
                                player,
                                component(settings.messages.getString("preview", "Hello!"))));
            return true;
        }
        if (!admin) {
            respond(sender, "admin.denied", "&cNo permission.");
            return true;
        }
        switch (sub) {
            case "status" -> sender.sendMessage(status());
            case "reload" -> {
                if (reloadSettings()) respond(sender, "admin.reloaded", "&aEasyChat reloaded.");
                else respond(sender, "admin.failed", "&cReload failed. Previous settings kept.");
            }
            case "editor" -> {
                if (player == null) sender.sendMessage("Use /easychat editor in game.");
                else menu.open(player);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> choices =
                cmd.getName().equals("mention")
                        ? List.of("on", "off", "status")
                        : sender.hasPermission("EasyChat.Admin")
                                ? List.of("help", "preview", "status", "reload", "editor")
                                : List.of("help", "preview");
        return choices.stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT)))
                .toList();
    }

    public void toggleMention(Player player) {
        preferences.toggleMention(player);
        mentionStatus(player);
    }

    private void mentionStatus(Player p) {
        if (isMentionEnabled(p)) message(p, "mention.enabled", "&aMentions enabled.");
        else message(p, "mention.disabled", "&cMentions disabled.");
    }

    public boolean isMentionEnabled(Player p) {
        return preferences.isMentionEnabled(p);
    }

    public boolean isIgnored(Player viewer, Player sender) {
        return preferences.isIgnored(viewer, sender);
    }

    public void ignorePlayer(Player viewer, Player target) {
        if (preferences.ignorePlayer(viewer, target))
            message(viewer, "ignore.added", "&aIgnoring {player}", "player", target.getName());
    }

    public void unignorePlayer(Player viewer, Player target) {
        if (preferences.unignorePlayer(viewer, target))
            message(viewer, "ignore.removed", "&aUnignored {player}", "player", target.getName());
    }

    private void respond(CommandSender target, String key, String fallback) {
        if (target instanceof Player p) message(p, key, fallback);
        else target.sendMessage(component(settings.messages.getString(key, fallback)));
    }

    void message(Player p, String path, String fallback, String... values) {
        String text = settings.messages.getString(path, fallback);
        for (int i = 0; i + 1 < values.length; i += 2)
            text = text.replace("{" + values[i] + "}", values[i + 1]);
        if (!text.isBlank()) p.sendMessage(component(processPlaceholders(text, p, null)));
    }

    record Rank(String group, String prefix, String suffix, String color) {}

    Rank rank(Player p) {
        String group = "default", prefix = "", suffix = "";
        try {
            if (luckPerms != null) {
                var user = luckPerms.getUserManager().getUser(p.getUniqueId());
                if (user != null) {
                    group = user.getPrimaryGroup();
                    var meta = user.getCachedData().getMetaData();
                    prefix = Objects.toString(meta.getPrefix(), "");
                    suffix = Objects.toString(meta.getSuffix(), "");
                }
            } else if (p.hasPermission("group.admin") || p.hasPermission("rank.admin"))
                group = "admin";
            else if (p.hasPermission("group.iron") || p.hasPermission("rank.iron")) group = "iron";
            if (vaultChat != null) {
                if (prefix.isEmpty()) prefix = Objects.toString(vaultChat.getPlayerPrefix(p), "");
                if (suffix.isEmpty()) suffix = Objects.toString(vaultChat.getPlayerSuffix(p), "");
            }
        } catch (LinkageError | RuntimeException ignored) {
        }
        return new Rank(
                group,
                prefix,
                suffix,
                getConfig()
                        .getString("ranks." + group, getConfig().getString("ranks.default", "&7")));
    }

    private String balance(Player p) {
        try {
            var economy =
                    Bukkit.getServicesManager().load(net.milkbowl.vault.economy.Economy.class);
            if (economy != null) return String.format(Locale.ROOT, "%.2f", economy.getBalance(p));
        } catch (LinkageError | RuntimeException ignored) {
        }
        return "0.00";
    }

    public String processPlaceholders(String text, Player p, Player killer) {
        if (text == null || p == null) return text;
        return template(text, p, killer, rank(p));
    }

    // Only server-authored strings enter PlaceholderAPI. Player chat passes individual configured
    // shortcuts.
    String template(String text, Player p, Player killer, Rank rank) {
        var tokens = settings.shortcut.matcher(text);
        String out =
                tokens.replaceAll(m ->
                        java.util.regex.Matcher.quoteReplacement(
                                settings.shortcuts.getOrDefault(m.group(), m.group())));
        if (papi && out.indexOf('%') >= 0) {
            try {
                out = EasyChatExpansion.expand(p, out);
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        if (out.contains("{balance}") || out.contains("{money}")) {
            String value = balance(p);
            out = out.replace("{balance}", value).replace("{money}", value);
        }
        String prefix = rank.prefix();
        return out.replace("{rank_color}", rank.color())
                .replace("{prefix}", prefix)
                .replace("{prefix_space}", prefix.isBlank() ? "" : prefix.stripTrailing() + " ")
                .replace("{suffix}", rank.suffix())
                .replace("{group}", rank.group())
                .replace("{player}", p.getName())
                .replace("{player_world}", p.getWorld().getName())
                .replace("{player_displayname}", p.getDisplayName())
                .replace("{player_health}", String.valueOf((int) p.getHealth()))
                .replace("{player_max_health}", String.valueOf((int) p.getMaxHealth()))
                .replace("{killer}", killer == null ? "" : killer.getName())
                .replace("{killer_displayname}", killer == null ? "" : killer.getDisplayName());
    }

    public static String color(String text) {
        return text == null ? "" : org.bukkit.ChatColor.translateAlternateColorCodes('&', text);
    }

    static Component component(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(color(text));
    }
}
