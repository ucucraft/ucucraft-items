package net.ucucraft.fishing.bottle;

import net.kyori.adventure.text.format.TextDecoration;
import net.ucucraft.fishing.ActionBars;
import net.ucucraft.fishing.FishingPlugin;
import net.ucucraft.fishing.data.Coffers;
import net.ucucraft.fishing.model.CatchContext;
import net.ucucraft.fishing.model.Habitat;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A message in a bottle, read with a right-click, becomes a sea chart that marks a sunken coffer
 * out at sea. Holding the chart points the way on the action bar; arriving within reach places
 * the coffer on the sea floor. An emptied coffer disappears, and so does an expired one when its
 * chunk is next loaded.
 */
public final class Bottles implements Listener {

    private final FishingPlugin plugin;
    private final NamespacedKey cofferKey;
    private BukkitTask pointer;

    public Bottles(FishingPlugin plugin) {
        this.plugin = plugin;
        this.cofferKey = new NamespacedKey(plugin, "coffer");
    }

    public void start() {
        stop();
        int period = plugin.settings().bottles().pointerTicks();
        pointer = Bukkit.getScheduler().runTaskTimer(plugin, this::point, period, period);
        for (World world : Bukkit.getWorlds()) {
            for (var chunk : world.getLoadedChunks()) clearExpired(chunk.getWorld(), chunk.getX(), chunk.getZ());
        }
    }

    public void stop() {
        if (pointer != null) pointer.cancel();
        pointer = null;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        ItemStack held = event.getItem();
        if (!"message_bottle".equals(plugin.items().idOf(held))) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        Location target = pickTarget(player.getLocation());
        ItemStack chart = plugin.items().create("sea_chart");
        if (chart == null) return;
        var b = plugin.settings().bottles();
        String id = UUID.randomUUID().toString().substring(0, 8);
        plugin.coffers().add(new Coffers.Coffer(id, target.getWorld().getName(), target.getBlockX(), target.getBlockZ(),
                System.currentTimeMillis() + (long) (b.expireHours() * 3_600_000)));
        chart.editMeta(meta -> {
            meta.getPersistentDataContainer().set(cofferKey, PersistentDataType.STRING, id);
            meta.lore(List.of(
                    plugin.lang().plain("bottle.chart-lore", "x", String.valueOf(target.getBlockX()), "z", String.valueOf(target.getBlockZ()))
                            .decoration(TextDecoration.ITALIC, false),
                    plugin.lang().plain("bottle.chart-hint").decoration(TextDecoration.ITALIC, false)));
        });
        held.setAmount(held.getAmount() - 1);
        plugin.catches().give(player, chart);
        plugin.lang().send(player, "bottle.read", "x", String.valueOf(target.getBlockX()), "z", String.valueOf(target.getBlockZ()),
                "distance", String.valueOf((int) target.distance(player.getLocation())));
    }

    /** Open water, inside the border and unclaimed. Without Natural Resources any spot is accepted. */
    private Location pickTarget(Location from) {
        var b = plugin.settings().bottles();
        var random = ThreadLocalRandom.current();
        World world = from.getWorld();
        Location fallback = null;
        for (int attempt = 0; attempt < 40; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = b.minDistance() + random.nextDouble() * Math.max(0, b.maxDistance() - b.minDistance());
            Location at = from.clone().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            if (!world.getWorldBorder().isInside(at)) continue;
            if (fallback == null) fallback = at;
            var column = plugin.climate().column(world, at.getBlockX(), at.getBlockZ());
            boolean water = column == null || column.surfaceY() < world.getSeaLevel() - 3;
            if (water && !plugin.countries().claimed(at)) return at;
        }
        return fallback != null ? fallback : from.clone();
    }

    private void point() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!"sea_chart".equals(plugin.items().idOf(held))) continue;
            String id = held.getItemMeta().getPersistentDataContainer().get(cofferKey, PersistentDataType.STRING);
            Coffers.Coffer coffer = plugin.coffers().get(id);
            if (coffer == null || coffer.expires < now) {
                held.setAmount(0);
                if (coffer != null && !coffer.placed()) plugin.coffers().remove(coffer.id);
                plugin.lang().send(player, "bottle.faded");
                continue;
            }
            if (!player.getWorld().getName().equals(coffer.world)) {
                ActionBars.send(plugin, player, plugin.lang().plain("bottle.other-world"));
                continue;
            }
            Location here = player.getLocation();
            double dx = coffer.x + 0.5 - here.getX();
            double dz = coffer.z + 0.5 - here.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance <= plugin.settings().bottles().spawnRadius() && player.getWorld().isChunkLoaded(coffer.x >> 4, coffer.z >> 4)) {
                if (!coffer.placed() && place(coffer, player)) {
                    held.setAmount(0);
                    plugin.lang().send(player, "bottle.found");
                }
                continue;
            }
            ActionBars.send(plugin, player, plugin.lang().plain("bottle.pointer", "distance", String.valueOf((int) distance),
                    "direction", plugin.lang().raw("direction." + direction(dx, dz))), 1500);
        }
    }

    private boolean place(Coffers.Coffer coffer, Player finder) {
        World world = finder.getWorld();
        int floor = world.getHighestBlockYAt(coffer.x, coffer.z, HeightMap.OCEAN_FLOOR);
        Block block = world.getBlockAt(coffer.x, floor + 1, coffer.z);
        Material was = block.getType();
        if (!was.isAir() && was != Material.WATER && !block.isReplaceable()) return false;
        boolean water = was == Material.WATER || block.getBlockData() instanceof Waterlogged w && w.isWaterlogged()
                || was == Material.SEAGRASS || was == Material.TALL_SEAGRASS || was == Material.KELP || was == Material.KELP_PLANT;
        block.setType(Material.CHEST, false);
        if (block.getBlockData() instanceof Waterlogged w) {
            w.setWaterlogged(water);
            block.setBlockData(w, false);
        }
        if (!(block.getState() instanceof Chest chest)) return false;
        chest.getPersistentDataContainer().set(cofferKey, PersistentDataType.STRING, coffer.id);
        chest.update();
        var b = plugin.settings().bottles();
        int rolls = b.rollsMin() + ThreadLocalRandom.current().nextInt(Math.max(1, b.rollsMax() - b.rollsMin() + 1));
        var column = plugin.climate().column(world, coffer.x, coffer.z);
        CatchContext context = new CatchContext(Habitat.SEA, 0, column == null ? null : column.region(), null, null, "day",
                Set.of(), Set.of(), 1, 0, null);
        var inventory = ((Chest) block.getState()).getBlockInventory();
        for (int i = 0; i < rolls; i++) {
            int slot = ThreadLocalRandom.current().nextInt(inventory.getSize());
            if (inventory.getItem(slot) == null) inventory.setItem(slot, plugin.treasure().roll(context, false));
            else inventory.addItem(plugin.treasure().roll(context, false));
        }
        coffer.y = block.getY();
        coffer.water = water;
        plugin.coffers().save();
        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, block.getLocation().add(0.5, 1, 0.5), 40, 0.3, 2, 0.3, 0.05, 1f);
        return true;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof Chest chest)) return;
        String id = chest.getPersistentDataContainer().get(cofferKey, PersistentDataType.STRING);
        if (id == null || !event.getInventory().isEmpty()) return;
        Coffers.Coffer coffer = plugin.coffers().get(id);
        Block block = chest.getBlock();
        block.setType(coffer != null && !coffer.water ? Material.AIR : Material.WATER);
        plugin.coffers().remove(id);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (event.getBlock().getState() instanceof Chest chest) {
            String id = chest.getPersistentDataContainer().get(cofferKey, PersistentDataType.STRING);
            if (id != null) plugin.coffers().remove(id);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        clearExpired(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    private void clearExpired(World world, int chunkX, int chunkZ) {
        long now = System.currentTimeMillis();
        for (Coffers.Coffer c : plugin.coffers().all().toArray(Coffers.Coffer[]::new)) {
            if (c.expires >= now || !c.world.equals(world.getName()) || (c.x >> 4) != chunkX || (c.z >> 4) != chunkZ) continue;
            if (c.placed()) {
                Block block = world.getBlockAt(c.x, c.y, c.z);
                if (block.getState() instanceof Chest chest && c.id.equals(chest.getPersistentDataContainer().get(cofferKey, PersistentDataType.STRING))) {
                    chest.getBlockInventory().clear();
                    block.setType(c.water ? Material.WATER : Material.AIR);
                }
            }
            plugin.coffers().remove(c.id);
        }
    }

    /** Eight-way compass point of a horizontal offset; north is negative z. */
    static String direction(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        if (degrees < 0) degrees += 360;
        String[] points = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return points[(int) Math.round(degrees / 45) % 8];
    }
}
