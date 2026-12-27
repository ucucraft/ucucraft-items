package net.ucucraft.items.shimmer;

import net.ucucraft.items.UcucraftItemsPlugin;
import net.ucucraft.items.api.ShimmerApi;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/**
 * Handles players interaction with shimmer liquid: pushing them to the top on entry,
 * placing shimmer using a Shimmer Bucket, and scooping it back into a bucket.
 */
public final class ShimmerListener implements Listener {

    private final UcucraftItemsPlugin plugin;
    private final ShimmerApi shimmer;
    private final ShimmerSprings springs;

    public ShimmerListener(UcucraftItemsPlugin plugin, ShimmerService shimmer) {
        this.plugin = plugin;
        this.shimmer = shimmer;
        this.springs = shimmer.springs();
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Block to = event.getTo().getBlock();
        if (event.getFrom().getBlock().equals(to)) {
            return; // still in the same block - nothing new to trigger
        }
        if (shimmer.isShimmer(to.getLocation())) {
            Player player = event.getPlayer();
            shimmer.applyLevitation(player);
            // Push player to the top of the pool
            Vector vel = player.getVelocity();
            vel.setY(0.8);
            player.setVelocity(vel);
        }
    }

    /** Shimmer stays where it is poured: it does not spread as ordinary water would. */
    @EventHandler(ignoreCancelled = true)
    public void onFlow(org.bukkit.event.block.BlockFromToEvent event) {
        if (shimmer.isShimmer(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        // getItemStack() is what the hand holds afterwards (an empty bucket); read the bucket being poured.
        ItemStack bucket = event.getPlayer().getInventory().getItem(event.getHand());
        String customId = plugin.items().idOf(bucket);
        if ("shimmer_bucket".equals(customId)) {
            event.setCancelled(true);
            Block block = event.getBlock();
            shimmer.addShimmer(block.getLocation());

            Player player = event.getPlayer();
            org.bukkit.inventory.EquipmentSlot hand = event.getHand();
            Bukkit.getScheduler().runTask(plugin, () -> {
                ItemStack emptyBucket = new ItemStack(Material.BUCKET);
                if (hand == org.bukkit.inventory.EquipmentSlot.HAND) {
                    player.getInventory().setItemInMainHand(emptyBucket);
                } else {
                    player.getInventory().setItemInOffHand(emptyBucket);
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Block block = event.getBlock();
        if (shimmer.isShimmer(block.getLocation())) {
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (springs.isSpring(block.getLocation())) {
                ShimmerSprings.Draw draw = springs.draw(player);
                springs.tell(player, draw);
                if (draw != ShimmerSprings.Draw.FILLED) {
                    return;
                }
            } else {
                shimmer.removeShimmer(block.getLocation());
            }

            org.bukkit.inventory.EquipmentSlot hand = event.getHand();
            Bukkit.getScheduler().runTask(plugin, () -> {
                ItemStack shimmerBucket = plugin.createItem("shimmer_bucket");
                if (shimmerBucket == null) {
                    shimmerBucket = new ItemStack(Material.WATER_BUCKET);
                }
                // One bucket of the stack is filled; the rest stay in the hand.
                ItemStack held = player.getInventory().getItem(hand);
                if (held.getType() == Material.BUCKET && held.getAmount() > 1) {
                    held.subtract();
                    player.give(shimmerBucket);
                } else {
                    player.getInventory().setItem(hand, shimmerBucket);
                }
            });
        }
    }
}
