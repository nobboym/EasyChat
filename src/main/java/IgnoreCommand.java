package local.easychat;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class IgnoreCommand implements TabExecutor {

    private static final List<String> ACTIONS = List.of("add", "remove", "rm", "list", "toggle");
    private final Main plugin;

    public IgnoreCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(
                    Main.color(
                            plugin.getMessagesConfig()
                                    .getString(
                                            "ignore.players-only",
                                            "&cOnly players can use /ignore.")));
            return true;
        }

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "add" -> {
                if (args.length != 2) {
                    plugin.message(player, "ignore.usage-add", "&cUsage: /ignore add <player>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null || !player.canSee(target)) {
                    plugin.message(player, "ignore.not-found", "&cPlayer not found.");
                } else if (player.getUniqueId().equals(target.getUniqueId())) {
                    plugin.message(player, "ignore.self", "&cYou cannot ignore yourself.");
                } else if (plugin.preferences.ignorePlayer(player, target)) {
                    plugin.message(
                            player,
                            "ignore.added",
                            "&aYou are now ignoring &e{player}",
                            "player",
                            target.getName());
                } else {
                    plugin.message(
                            player,
                            "ignore.already",
                            "&c{player} is already ignored.",
                            "player",
                            target.getName());
                }
            }
            case "remove", "rm" -> {
                if (args.length != 2) {
                    plugin.message(
                            player, "ignore.usage-remove", "&cUsage: /ignore remove <player>");
                    return true;
                }
                String removed = plugin.preferences.removeByName(player, args[1]);
                if (removed == null) {
                    plugin.message(
                            player, "ignore.not-ignored", "&cYou are not ignoring that player.");
                } else {
                    plugin.message(
                            player,
                            "ignore.removed",
                            "&cYou are no longer ignoring &e{player}",
                            "player",
                            removed);
                }
            }
            case "list" -> {
                List<String> names =
                        new ArrayList<>(plugin.preferences.ignoredNames(player).values());
                if (names.isEmpty()) {
                    sendEmpty(player);
                } else {
                    names.sort(String.CASE_INSENSITIVE_ORDER);
                    plugin.message(
                            player,
                            "ignore.list",
                            "&eIgnored players: &f{players}",
                            "players",
                            String.join(", ", names));
                }
            }
            case "toggle" -> {
                if (args.length != 1) {
                    sendHelp(player);
                } else if (plugin.preferences.clearIgnored(player)) {
                    plugin.message(
                            player, "ignore.cleared", "&aYour ignore list has been cleared.");
                } else {
                    sendEmpty(player);
                }
            }
            default -> sendHelp(player);
        }

        return true;
    }

    private void sendHelp(Player player) {
        plugin.message(
                player,
                "ignore.help",
                "&e/ignore add <player> | remove <player> | list | toggle &7(clear all)");
    }

    private void sendEmpty(Player player) {
        plugin.message(player, "ignore.empty", "&eYou are not ignoring anyone.");
    }

    @Override
    public @NotNull List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0], ACTIONS, completions);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "add" -> {
                    for (Player target : Bukkit.getOnlinePlayers()) {
                        if (!player.getUniqueId().equals(target.getUniqueId())
                                && player.canSee(target)
                                && StringUtil.startsWithIgnoreCase(target.getName(), args[1])
                                && !plugin.preferences.isIgnored(player, target)) {
                            completions.add(target.getName());
                        }
                    }
                }
                case "remove", "rm" ->
                        StringUtil.copyPartialMatches(
                                args[1],
                                plugin.preferences.ignoredNames(player).values(),
                                completions);
            }
        }
        completions.sort(String.CASE_INSENSITIVE_ORDER);
        return completions;
    }
}
