package local.easychat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;

import java.util.List;

final class SettingsMenu implements Listener {
    private final Main plugin;

    SettingsMenu(Main plugin) {
        this.plugin = plugin;
    }

    private Component text(String key, String value) {
        return Main.component(
                        plugin.getMessagesConfig()
                                .getString("editor." + key)
                                .replace("{value}", value))
                .decoration(TextDecoration.ITALIC, false);
    }

    private final class Panel implements InventoryHolder {
        private final Inventory inventory = Bukkit.createInventory(this, 27, text("title", ""));

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        void item(int slot, Material material, String key, Object value, String action) {
            ItemStack item = new ItemStack(material);
            item.editMeta(meta -> {
                meta.displayName(text(key, String.valueOf(value)));
                meta.lore(List.of(text(action, ""), text("save", "")));
            });
            inventory.setItem(slot, item);
        }

        void draw() {
            var cfg = plugin.getConfig();
            item(10, Material.CLOCK, "delay", cfg.get("chat.cooldown"), "step");
            item(11, Material.WRITABLE_BOOK, "caps", cfg.getBoolean("caps.enabled"), "toggle");
            item(
                    12,
                    Material.COMPARATOR,
                    "percent",
                    cfg.getInt("caps.max-percent"),
                    "percent-step");
            item(14, Material.BELL, "mentions", cfg.getBoolean("mention.enabled"), "toggle");
            item(15, Material.NAME_TAG, "at", cfg.getBoolean("mention.require-at"), "toggle");
            item(16, Material.HOPPER, "filter", plugin.settings().mode, "cycle");
        }
    }

    void open(Player player) {
        if (!player.hasPermission("EasyChat.Admin")) return;
        Panel panel = new Panel();
        panel.draw();
        player.openInventory(panel.inventory);
    }

    void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Panel)
                player.closeInventory();
    }

    void refreshOpen() {
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Panel panel)
                panel.draw();
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Panel)
            event.setCancelled(true);
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Panel)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || !player.hasPermission("EasyChat.Admin")) return;
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
        var cfg = plugin.getConfig();
        int step = event.isLeftClick() ? 1 : -1;
        switch (event.getRawSlot()) {
            case 10 -> {
                double delay = Math.clamp(cfg.getDouble("chat.cooldown") + step, 0d, 3600d);
                plugin.adjust(
                        player,
                        "chat.cooldown",
                        delay == (int) delay
                                ? Integer.toString((int) delay)
                                : Double.toString(delay));
            }
            case 11 -> toggle(player, "caps.enabled");
            case 12 ->
                    plugin.adjust(
                            player,
                            "caps.max-percent",
                            Integer.toString(
                                    Math.clamp(cfg.getInt("caps.max-percent") + step * 5, 0, 100)));
            case 14 -> toggle(player, "mention.enabled");
            case 15 -> toggle(player, "mention.require-at");
            case 16 -> {
                var modes = ChatSettings.Mode.values();
                var next =
                        modes[Math.floorMod(plugin.settings().mode.ordinal() + step, modes.length)];
                plugin.adjust(player, "badword.mode", "'" + next.name() + "'");
            }
        }
    }

    private void toggle(Player player, String key) {
        plugin.adjust(player, key, Boolean.toString(!plugin.getConfig().getBoolean(key)));
    }
}
