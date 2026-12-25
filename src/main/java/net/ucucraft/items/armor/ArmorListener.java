package net.ucucraft.items.armor;

import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/** Stamps rebalanced armor values as soon as gear is equipped. */
public final class ArmorListener implements Listener {

    private final Plugin plugin;
    private final ArmorService service;

    public ArmorListener(Plugin plugin, ArmorService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler
    public void onEquipmentChanged(EntityEquipmentChangedEvent event) {
        if (event.getEntity() instanceof Player player) {
            // A tick later: the game is still adding the piece's old values here and would never take
            // them off again if the piece changed under its hands.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) service.stampWorn(player);
            });
            service.refreshSetEffects(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        service.stampWorn(event.getPlayer());
    }
}
