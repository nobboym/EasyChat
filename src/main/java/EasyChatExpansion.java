package local.easychat;

import me.clip.placeholderapi.PlaceholderAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Locale;

final class EasyChatExpansion extends PlaceholderExpansion {
    private final Main plugin;

    EasyChatExpansion(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "easychat";
    }

    @Override
    public String getAuthor() {
        return "nob_boy";
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    static String expand(Player p, String template) {
        return PlaceholderAPI.setPlaceholders(p, template);
    }

    @Override
    public String onRequest(OfflinePlayer player, String key) {
        if (player == null) return "";
        var state = plugin.view(player.getUniqueId());
        if (state == null) return "";
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "mentions" -> Boolean.toString(state.mentions());
            case "ignored_count" -> Integer.toString(state.ignored());
            default -> null;
        };
    }
}
