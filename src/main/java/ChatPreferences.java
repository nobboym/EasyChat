package local.easychat;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-thread access to preferences saved by Paper with each player's data. */
final class ChatPreferences {
    private static final String IGNORE_PREFIX = "ignore/";
    private final Main plugin;
    private final NamespacedKey mentionsDisabled;

    ChatPreferences(Main plugin) {
        this.plugin = plugin;
        mentionsDisabled = new NamespacedKey(plugin, "mentions_disabled");
    }

    boolean isMentionEnabled(Player player) {
        return !player.getPersistentDataContainer().has(mentionsDisabled, PersistentDataType.BYTE);
    }

    boolean toggleMention(Player player) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        boolean enabled = !isMentionEnabled(player);
        if (enabled) data.remove(mentionsDisabled);
        else data.set(mentionsDisabled, PersistentDataType.BYTE, (byte) 1);
        plugin.snapshot(player);
        return enabled;
    }

    private NamespacedKey ignoreKey(UUID id) {
        return new NamespacedKey(plugin, IGNORE_PREFIX + id);
    }

    boolean isIgnored(Player viewer, Player sender) {
        return viewer.getPersistentDataContainer()
                .has(ignoreKey(sender.getUniqueId()), PersistentDataType.STRING);
    }

    boolean ignorePlayer(Player viewer, Player target) {
        if (viewer.getUniqueId().equals(target.getUniqueId()) || isIgnored(viewer, target))
            return false;
        viewer.getPersistentDataContainer()
                .set(ignoreKey(target.getUniqueId()), PersistentDataType.STRING, target.getName());
        plugin.snapshot(viewer);
        return true;
    }

    boolean unignorePlayer(Player viewer, Player target) {
        if (!isIgnored(viewer, target)) return false;
        viewer.getPersistentDataContainer().remove(ignoreKey(target.getUniqueId()));
        plugin.snapshot(viewer);
        return true;
    }

    // Only enumeration needs a scan. Chat delivery checks a single UUID key.
    private Map<UUID, String> ignoredEntries(Player viewer) {
        PersistentDataContainer data = viewer.getPersistentDataContainer();
        Map<UUID, String> entries = new HashMap<>();
        for (NamespacedKey key : data.getKeys()) {
            if (!key.getNamespace().equals(mentionsDisabled.getNamespace())
                    || !key.getKey().startsWith(IGNORE_PREFIX)
                    || !data.has(key, PersistentDataType.STRING)) continue;
            try {
                String suffix = key.getKey().substring(IGNORE_PREFIX.length());
                UUID id = UUID.fromString(suffix);
                if (!id.toString().equals(suffix)) continue;
                String name = data.get(key, PersistentDataType.STRING);
                if (name != null && !name.isBlank()) entries.put(id, name);
            } catch (IllegalArgumentException ignored) {
                // Skip malformed entries without touching any other player data.
            }
        }
        return entries;
    }

    Set<UUID> getIgnoredPlayers(Player viewer) {
        return Set.copyOf(ignoredEntries(viewer).keySet());
    }

    Map<UUID, String> ignoredNames(Player viewer) {
        Map<UUID, String> names = ignoredEntries(viewer);
        names.replaceAll((id, savedName) -> {
            Player online = Bukkit.getPlayer(id);
            return online != null && viewer.canSee(online) ? online.getName() : savedName;
        });
        return names;
    }

    String removeByName(Player viewer, String name) {
        // A current player may have taken an offline player's old name.
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && viewer.canSee(online) && unignorePlayer(viewer, online)) {
            return online.getName();
        }
        for (var entry : ignoredEntries(viewer).entrySet()) {
            if (entry.getValue().equalsIgnoreCase(name)) {
                viewer.getPersistentDataContainer().remove(ignoreKey(entry.getKey()));
                plugin.snapshot(viewer);
                return entry.getValue();
            }
        }
        return null;
    }

    boolean clearIgnored(Player viewer) {
        Set<UUID> ids = getIgnoredPlayers(viewer);
        for (UUID id : ids) viewer.getPersistentDataContainer().remove(ignoreKey(id));
        if (!ids.isEmpty()) plugin.snapshot(viewer);
        return !ids.isEmpty();
    }
}
