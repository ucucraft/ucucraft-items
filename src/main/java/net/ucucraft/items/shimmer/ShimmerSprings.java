package net.ucucraft.items.shimmer;

import net.ucucraft.items.UcucraftItemsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.AmethystCluster;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Shimmer springs: small pools in the open that never run dry. Each is dug once, at the flattest
 * spot near its configured point, and remembered in springs.yml. Nobody can break or seal one.
 * Anyone may swim or throw items in; filling a bucket needs an era and is limited per day.
 */
public final class ShimmerSprings implements Listener {

    /** How far from the configured point the pool may settle, in blocks. */
    private static final int SEARCH = 10;
    /** Pool and rim together reach this far from the middle. */
    private static final int REACH = 5;
    /** The tallest step in the ground a spring may be dug into. */
    private static final int MAX_STEP = 3;
    /** Blocks above the water that must stay open. */
    private static final int OPEN = 3;

    private record Spring(Location centre, Set<Location> water, Set<Location> stone) {}

    /** What filling a bucket at a spring comes to. */
    enum Draw { FILLED, ERA, TOMORROW }

    private final UcucraftItemsPlugin plugin;
    private final ShimmerService shimmer;
    private final File file;
    private final NamespacedKey drawnKey;
    private final Map<String, Spring> springs = new LinkedHashMap<>();
    private final Set<Location> water = new HashSet<>();
    private final Set<Location> guarded = new HashSet<>();
    private final Map<Long, List<Spring>> byChunk = new HashMap<>();
    private String era = "diamond-age";

    ShimmerSprings(UcucraftItemsPlugin plugin, ShimmerService shimmer) {
        this.plugin = plugin;
        this.shimmer = shimmer;
        this.file = new File(plugin.getDataFolder(), "springs.yml");
        this.drawnKey = new NamespacedKey(plugin, "spring_drawn");
    }

    /** Reads the springs already dug, then digs the configured ones that are missing. */
    void start(ConfigurationSection section) {
        load();
        if (section == null) return;
        era = section.getString("era", "diamond-age");
        ConfigurationSection places = section.getConfigurationSection("places");
        if (!section.getBoolean("enabled", true) || places == null) return;
        World world = Bukkit.getWorld(section.getString("world", "world"));
        if (world == null) {
            plugin.getLogger().warning("Shimmer springs: no world called " + section.getString("world", "world"));
            return;
        }
        for (String id : places.getKeys(false)) {
            if (!springs.containsKey(id)) raise(id, world, places.getInt(id + ".x"), places.getInt(id + ".z"));
        }
    }

    /** Where every spring is, by id. */
    public Map<String, Location> places() {
        Map<String, Location> out = new LinkedHashMap<>();
        springs.forEach((id, spring) -> out.put(id, spring.centre().clone()));
        return out;
    }

    boolean isSpring(Location block) {
        return water.contains(block);
    }

    // --- Taking shimmer -------------------------------------------------------------------------

    /** Whether the player may fill a bucket now; counts it when they may. */
    Draw draw(Player player) {
        if (player.getGameMode() == GameMode.CREATIVE) return Draw.FILLED;
        if (!Eras.reached(player, era)) return Draw.ERA;
        long today = LocalDate.now().toEpochDay();
        var data = player.getPersistentDataContainer();
        if (data.getOrDefault(drawnKey, PersistentDataType.LONG, Long.MIN_VALUE) == today) return Draw.TOMORROW;
        data.set(drawnKey, PersistentDataType.LONG, today);
        return Draw.FILLED;
    }

    void tell(Player player, Draw draw) {
        switch (draw) {
            case ERA -> plugin.lang().send(player, "spring-era", Map.of("era", Eras.display(era)));
            case TOMORROW -> plugin.lang().send(player, "spring-tomorrow");
            case FILLED -> player.getWorld().playSound(player, Sound.ITEM_BUCKET_FILL, 1, 1.3f);
        }
    }

    // --- Digging --------------------------------------------------------------------------------

    private void raise(String id, World world, int x, int z) {
        int reach = SEARCH + REACH + 1;
        List<CompletableFuture<?>> chunks = new ArrayList<>();
        for (int cx = x - reach >> 4; cx <= x + reach >> 4; cx++) {
            for (int cz = z - reach >> 4; cz <= z + reach >> 4; cz++) chunks.add(world.getChunkAtAsync(cx, cz));
        }
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!plugin.isEnabled() || springs.containsKey(id)) return;
            Block middle = flattest(world, x, z);
            if (middle == null) {
                plugin.getLogger().warning("Shimmer spring '" + id + "': no dry, flat, unclaimed ground near " + x + " " + z);
                return;
            }
            Spring spring = dig(middle, new Random(id.hashCode()));
            springs.put(id, spring);
            index(spring);
            save();
            shimmer.addAll(spring.water());
            plugin.getLogger().info("Shimmer spring '" + id + "' rises at " + middle.getX() + " " + middle.getY() + " " + middle.getZ());
        }));
    }

    /** The middle of the most level spot near the point, at the height the water should have. */
    private Block flattest(World world, int x, int z) {
        Block best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -SEARCH; dx <= SEARCH; dx += 2) {
            for (int dz = -SEARCH; dz <= SEARCH; dz += 2) {
                List<Integer> heights = new ArrayList<>();
                boolean dry = true;
                for (int ox = -REACH; dry && ox <= REACH; ox++) {
                    for (int oz = -REACH; dry && oz <= REACH; oz++) {
                        if (ox * ox + oz * oz > REACH * REACH) continue;
                        Block ground = ground(world, x + dx + ox, z + dz + oz);
                        dry = ground != null;
                        if (dry) heights.add(ground.getY());
                    }
                }
                if (!dry || Eras.claimed(new Location(world, x + dx, 0, z + dz))) continue;
                int[] sorted = heights.stream().mapToInt(Integer::intValue).sorted().toArray();
                int step = sorted[sorted.length - 1] - sorted[0];
                int level = sorted[sorted.length / 2];
                if (step > MAX_STEP) continue;
                double score = Arrays.stream(sorted).map(h -> Math.abs(h - level)).sum() + Math.hypot(dx, dz) * .1;
                if (score < bestScore) {
                    bestScore = score;
                    best = world.getBlockAt(x + dx, level, z + dz);
                }
            }
        }
        return best;
    }

    /** The top solid natural block of a column, or null under water, trees and anything built. */
    private static Block ground(World world, int x, int z) {
        Block b = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING);
        // Snow layers and the like lie on the ground without being it.
        for (int i = 0; i < 3 && !b.getType().isOccluding(); i++) {
            if (b.isLiquid() || Tag.LEAVES.isTagged(b.getType())) return null;
            b = b.getRelative(BlockFace.DOWN);
        }
        Material m = b.getType();
        boolean natural = Tag.DIRT.isTagged(m) || Tag.SAND.isTagged(m) || Tag.BASE_STONE_OVERWORLD.isTagged(m)
                || Tag.TERRACOTTA.isTagged(m) || Tag.SNOW.isTagged(m) || Tag.ICE.isTagged(m) || Tag.GRASS_BLOCKS.isTagged(m)
                || switch (m) {
                    case GRASS_BLOCK, DIRT, COARSE_DIRT, PODZOL, MYCELIUM, ROOTED_DIRT, MOSS_BLOCK, PALE_MOSS_BLOCK, MUD, GRAVEL,
                         CLAY, SANDSTONE, RED_SANDSTONE, CALCITE, BASALT, SMOOTH_BASALT, BLACKSTONE, DRIPSTONE_BLOCK, SNOW_BLOCK,
                         PACKED_ICE -> true;
                    default -> false;
                };
        return natural ? b : null;
    }

    /** A rounded, uneven basin: water two deep in the middle, a stone bed, a rim with amethyst. */
    private Spring dig(Block middle, Random random) {
        World world = middle.getWorld();
        int y = middle.getY();
        double a = random.nextDouble() * Math.PI * 2, b = random.nextDouble() * Math.PI * 2;
        Set<Location> pool = new HashSet<>();
        Set<Location> stone = new HashSet<>();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                double angle = Math.atan2(dz, dx);
                double edge = 2.9 + .45 * Math.sin(2 * angle + a) + .3 * Math.sin(3 * angle + b);
                double away = Math.hypot(dx, dz);
                if (away <= edge) {
                    pool.add(at(world, middle.getX() + dx, y, middle.getZ() + dz));
                    if (away <= edge - 1.4) pool.add(at(world, middle.getX() + dx, y - 1, middle.getZ() + dz));
                }
            }
        }
        for (Location cell : pool) {
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    for (int oy = -1; oy <= 0; oy++) {
                        Location next = cell.clone().add(ox, oy, oz);
                        if (!pool.contains(next)) stone.add(next);
                    }
                }
            }
        }
        Set<Long> columns = new HashSet<>();
        for (Location block : stone) columns.add(column(block));
        for (Location block : pool) columns.add(column(block));
        for (long column : columns) {
            for (int up = 1; up <= OPEN; up++) world.getBlockAt((int) (column >> 32), y + up, (int) column).setType(Material.AIR, false);
        }
        List<Block> rim = new ArrayList<>();
        for (Location location : stone) {
            Block block = location.getBlock();
            double roll = random.nextDouble();
            block.setType(roll < .5 ? Material.CALCITE : roll < .8 ? Material.SMOOTH_BASALT : Material.AMETHYST_BLOCK, false);
            if (location.getBlockY() == y) {
                rim.add(block);
                // Where the ground falls away, the rim stands on stone instead of hanging in the air.
                Block under = block.getRelative(BlockFace.DOWN);
                for (int i = 0; i < MAX_STEP + 1 && !under.getType().isOccluding(); i++, under = under.getRelative(BlockFace.DOWN)) {
                    under.setType(Material.CALCITE, false);
                }
            }
        }
        for (Location location : pool) location.getBlock().setType(shimmer.liquid(), false);
        Material[] buds = {Material.AMETHYST_CLUSTER, Material.LARGE_AMETHYST_BUD, Material.MEDIUM_AMETHYST_BUD};
        for (Block block : rim) {
            if (random.nextDouble() > .3) continue;
            Block above = block.getRelative(BlockFace.UP);
            above.setType(buds[random.nextInt(buds.length)], false);
            if (above.getBlockData() instanceof AmethystCluster cluster) {
                cluster.setFacing(BlockFace.UP);
                above.setBlockData(cluster, false);
            }
            stone.add(above.getLocation());
        }
        return new Spring(middle.getLocation(), pool, stone);
    }

    private static Location at(World world, int x, int y, int z) {
        return new Location(world, x, y, z);
    }

    private static long column(Location l) {
        return (long) l.getBlockX() << 32 | l.getBlockZ() & 0xffffffffL;
    }

    // --- Remembering ----------------------------------------------------------------------------

    private void index(Spring spring) {
        water.addAll(spring.water());
        guarded.addAll(spring.water());
        guarded.addAll(spring.stone());
        for (Location cell : spring.water()) {
            for (int up = 1; up <= OPEN; up++) {
                Location open = cell.clone().add(0, up, 0);
                if (!water.contains(open)) guarded.add(open);
            }
            List<Spring> here = byChunk.computeIfAbsent(ShimmerService.chunkKey(cell), k -> new ArrayList<>());
            if (!here.contains(spring)) here.add(spring);
        }
    }

    private void load() {
        springs.clear();
        water.clear();
        guarded.clear();
        byChunk.clear();
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String id : yaml.getKeys(false)) {
            World world = Bukkit.getWorld(yaml.getString(id + ".world", ""));
            List<Integer> c = yaml.getIntegerList(id + ".centre");
            if (world == null || c.size() != 3) continue;
            Spring spring = new Spring(at(world, c.get(0), c.get(1), c.get(2)),
                    blocks(world, yaml.getStringList(id + ".water")), blocks(world, yaml.getStringList(id + ".stone")));
            springs.put(id, spring);
            index(spring);
        }
        shimmer.addAll(water);
        // Chunks that were already loaded before this plugin was.
        for (Spring spring : springs.values()) {
            if (spring.centre().isChunkLoaded()) heal(spring);
        }
    }

    private static Set<Location> blocks(World world, List<String> raw) {
        Set<Location> out = new HashSet<>();
        for (String line : raw) {
            String[] p = line.split(" ");
            out.add(at(world, Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
        }
        return out;
    }

    private static List<String> lines(Set<Location> blocks) {
        return blocks.stream().map(l -> l.getBlockX() + " " + l.getBlockY() + " " + l.getBlockZ()).sorted().toList();
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        springs.forEach((id, spring) -> {
            Location c = spring.centre();
            yaml.set(id + ".world", c.getWorld().getName());
            yaml.set(id + ".centre", List.of(c.getBlockX(), c.getBlockY(), c.getBlockZ()));
            yaml.set(id + ".water", lines(spring.water()));
            yaml.set(id + ".stone", lines(spring.stone()));
        });
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save shimmer springs: " + e.getMessage());
        }
    }

    /** Puts back water that something got rid of after all. */
    private void heal(Spring spring) {
        for (Location cell : spring.water()) {
            if (cell.isChunkLoaded() && cell.getBlock().getType() != shimmer.liquid()) cell.getBlock().setType(shimmer.liquid(), false);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (byChunk.isEmpty()) return;
        for (Spring spring : byChunk.getOrDefault(event.getChunk().getChunkKey(), List.of())) {
            if (spring.centre().getWorld().equals(event.getWorld())) heal(spring);
        }
    }

    // --- Guarding -------------------------------------------------------------------------------

    private void guard(Block block, Cancellable event) {
        if (!guarded.isEmpty() && guarded.contains(block.getLocation())) event.setCancelled(true);
    }

    private void guardFor(Player player, Block block, Cancellable event) {
        if (guarded.isEmpty() || !guarded.contains(block.getLocation())) return;
        event.setCancelled(true);
        plugin.lang().send(player, "spring-guarded");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        guardFor(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        guardFor(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        guardFor(event.getPlayer(), event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (!guarded.isEmpty()) event.blockList().removeIf(b -> guarded.contains(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) {
        if (!guarded.isEmpty()) event.blockList().removeIf(b -> guarded.contains(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPush(BlockPistonExtendEvent event) {
        guard(event.getBlock().getRelative(event.getDirection()), event);
        for (Block block : event.getBlocks()) {
            guard(block, event);
            guard(block.getRelative(event.getDirection()), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPull(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) {
            guard(block, event);
            guard(block.getRelative(event.getDirection()), event);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        guard(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlowInto(BlockFromToEvent event) {
        guard(event.getToBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        guard(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        guard(event.getBlock(), event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSponge(SpongeAbsorbEvent event) {
        if (!guarded.isEmpty()) event.getBlocks().removeIf(b -> guarded.contains(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        if (!guarded.isEmpty()) event.getBlocks().removeIf(b -> guarded.contains(b.getLocation()));
    }

    /** A dispenser would scoop the pool up as plain water, or pour lava into it. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (guarded.isEmpty() || !event.getItem().getType().name().endsWith("BUCKET")) return;
        if (event.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional facing) {
            guard(event.getBlock().getRelative(facing.getFacing()), event);
        }
    }
}
