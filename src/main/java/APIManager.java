package local.easychat;

import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

import java.util.*;

/** EasyChat integration methods run on the server thread. */
public class APIManager implements Listener {
    private final Main plugin;
    private final Map<Plugin, Set<String>> registered = new IdentityHashMap<>();

    public APIManager(Main plugin) {
        this.plugin = plugin;
    }

    private boolean allowed(Plugin owner) {
        return owner != null
                && owner.isEnabled()
                && Bukkit.getPluginManager().getPlugin(owner.getName()) == owner
                && plugin.getConfig()
                        .getStringList("api.allowed-plugins")
                        .contains(owner.getName());
    }

    public boolean registerPlugin(Plugin owner) {
        if (!allowed(owner)) return false;
        registered.computeIfAbsent(owner, key -> new HashSet<>());
        return true;
    }

    public boolean isRegistered(Plugin owner) {
        return registered.containsKey(owner) && allowed(owner);
    }

    void recheck() {
        registered.keySet().removeIf(owner -> !allowed(owner));
    }

    @EventHandler
    public void disabled(PluginDisableEvent event) {
        if (registered.remove(event.getPlugin()) != null) plugin.updateWords();
    }

    Set<String> extraWords() {
        Set<String> result = new HashSet<>();
        registered.values().forEach(result::addAll);
        return result;
    }

    public boolean registerBadWord(String word, Plugin caller) {
        if (!isRegistered(caller) || word == null || word.isBlank()) return false;
        if (registered.get(caller).add(word.strip().toLowerCase(Locale.ROOT))) plugin.updateWords();
        return true;
    }

    public boolean unregisterBadWord(String word, Plugin caller) {
        if (!isRegistered(caller)
                || word == null
                || word.isBlank()
                || !registered.get(caller).remove(word.strip().toLowerCase(Locale.ROOT)))
            return false;
        plugin.updateWords();
        return true;
    }

    private Component external(String name, String displayPrefix, String text) {
        if (name == null
                || text == null
                || !isRegistered(Bukkit.getPluginManager().getPlugin(name))) return null;
        String prefix = displayPrefix == null || displayPrefix.isBlank() ? "" : displayPrefix + " ";
        return Main.component("&d[" + name + "] " + prefix + "&f" + text);
    }

    public void sendExternalMessage(String pluginName, String displayPrefix, String message) {
        Component line = external(pluginName, displayPrefix, message);
        if (line == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(line);
        Bukkit.getConsoleSender().sendMessage(line);
    }

    public void sendMessageToPlayer(
            Player target, String pluginName, String displayPrefix, String message) {
        Component line = external(pluginName, displayPrefix, message);
        if (target != null && line != null) target.sendMessage(line);
    }

    public void broadcastMessage(String pluginName, String message) {
        sendExternalMessage(pluginName, null, message);
    }

    public String processText(String text, Player player) {
        return processText(text, player, null);
    }

    public String processText(String text, Player player, Player killer) {
        return plugin.processPlaceholders(text, player, killer);
    }

    public boolean isMentionEnabled(Player player) {
        return player != null && plugin.isMentionEnabled(player);
    }

    public void toggleMention(Player player) {
        if (player != null) plugin.toggleMention(player);
    }

    public boolean ignorePlayer(Player viewer, Player target) {
        return viewer != null && target != null && plugin.preferences.ignorePlayer(viewer, target);
    }

    public boolean unignorePlayer(Player viewer, Player target) {
        return viewer != null
                && target != null
                && plugin.preferences.unignorePlayer(viewer, target);
    }

    public boolean isIgnored(Player viewer, Player target) {
        return viewer != null && target != null && plugin.isIgnored(viewer, target);
    }

    public Set<UUID> getIgnoredPlayers(Player viewer) {
        return viewer == null ? Set.of() : plugin.preferences.getIgnoredPlayers(viewer);
    }

    public Set<String> getRegisteredPlugins() {
        Set<String> names = new HashSet<>();
        for (Plugin owner : registered.keySet()) names.add(owner.getName());
        return Set.copyOf(names);
    }
}
