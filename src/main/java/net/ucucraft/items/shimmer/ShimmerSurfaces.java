package net.ucucraft.items.shimmer;

import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Shimmer is vanilla water underneath; this lays the animated shimmer sheet (resource pack model
 * {@code <namespace>:shimmer_surface}) over every open face of a pool with item displays. The
 * displays are not saved: they are rebuilt whenever a chunk with shimmer loads.
 */
final class ShimmerSurfaces implements Listener {

    private static final BlockFace[] FACES = {
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};
    /** Height of a still water source's surface. */
    private static final float WATER_TOP = 8f / 9f;
    /** Lifts each sheet off the water's own face so the two never flicker. */
    private static final float LIFT = 0.003f;
    private static final Color[] SPARKLE = {
            Color.fromRGB(0xF6B6E6), Color.fromRGB(0xC9A4F6), Color.fromRGB(0x9EC2FB), Color.fromRGB(0xB4F0F2)};

    private final ShimmerService shimmer;
    private final NamespacedKey tag;
    private final Map<Location, List<UUID>> shown = new HashMap<>();
    private final Map<Location, Float> tops = new HashMap<>();

    private boolean enabled = true;
    private double sparkleChance = 0.35;
    private NamespacedKey model = new NamespacedKey("ucucraft", "shimmer_surface");

    ShimmerSurfaces(ShimmerService shimmer) {
        this.shimmer = shimmer;
        this.tag = new NamespacedKey(shimmer.getPlugin(), "shimmer_surface");
    }

    void configure(ConfigurationSection section, String namespace) {
        enabled = section == null || section.getBoolean("surface", true);
        sparkleChance = section == null ? 0.35 : section.getDouble("sparkle-chance", 0.35);
        model = new NamespacedKey(namespace, "shimmer_surface");
    }

    void refreshAll() {
        clearAll();
        for (Location block : shimmer.shimmerBlocks()) {
            refresh(block);
        }
    }

    /** Redraws the block and its neighbours, whose open faces may have changed with it. */
    void refreshAround(Location block) {
        refresh(block);
        for (BlockFace face : FACES) {
            Location next = block.clone().add(face.getModX(), face.getModY(), face.getModZ());
            if (shimmer.isShimmer(next)) {
                refresh(next);
            }
        }
    }

    void clearAll() {
        for (Location block : List.copyOf(shown.keySet())) {
            clear(block);
        }
    }

    /** Called every few ticks: a pastel glint now and then over each open pool surface. */
    void sparkle() {
        if (sparkleChance <= 0) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (Map.Entry<Location, Float> top : tops.entrySet()) {
            if (random.nextDouble() >= sparkleChance) {
                continue;
            }
            Location at = top.getKey().clone().add(0.15 + random.nextDouble() * 0.7, top.getValue() + 0.08,
                    0.15 + random.nextDouble() * 0.7);
            at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                    new Particle.DustOptions(SPARKLE[random.nextInt(SPARKLE.length)], 0.7f));
        }
    }

    private void refresh(Location block) {
        clear(block);
        World world = block.getWorld();
        if (!enabled || world == null || !shimmer.isShimmer(block) || !loaded(block)) {
            return;
        }
        float height = height(block);
        List<UUID> ids = new ArrayList<>();
        for (BlockFace face : FACES) {
            Location next = block.clone().add(face.getModX(), face.getModY(), face.getModZ());
            if (shimmer.isShimmer(next) || (loaded(next) && next.getBlock().getType().isOccluding())) {
                continue;
            }
            ids.add(spawn(block, face, height).getUniqueId());
            if (face == BlockFace.UP) {
                tops.put(block, height);
            }
        }
        if (!ids.isEmpty()) {
            shown.put(block, ids);
        }
    }

    /** Full height under more water or a block; otherwise a still source's surface. */
    private float height(Location block) {
        Location above = block.clone().add(0, 1, 0);
        if (shimmer.isShimmer(above) || !loaded(above)) {
            return 1f;
        }
        Block b = above.getBlock();
        return b.isLiquid() || b.getType().isOccluding() ? 1f : WATER_TOP;
    }

    private ItemDisplay spawn(Location block, BlockFace face, float height) {
        ItemStack sheet = new ItemStack(Material.PAPER);
        sheet.editMeta(meta -> meta.setItemModel(model));
        return block.getWorld().spawn(block.clone().add(0.5, 0.5, 0.5), ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
            display.setItemStack(sheet);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTransformation(placement(face, height));
        });
    }

    /**
     * The model is a flat sheet through the block's centre. Up and down move it to the surface or
     * the floor; the sides turn it upright, shorten it to the water's height and push it out.
     */
    private static Transformation placement(BlockFace face, float height) {
        float sideY = (height - 1f) / 2f;
        float out = 0.5f + LIFT;
        Vector3f translation;
        Quaternionf rotation = new Quaternionf();
        Vector3f scale = new Vector3f(1, 1, 1);
        switch (face) {
            case UP -> translation = new Vector3f(0, height - 0.5f + LIFT, 0);
            case DOWN -> translation = new Vector3f(0, -out, 0);
            case NORTH, SOUTH -> {
                rotation.rotateX((float) Math.PI / 2);
                scale.z = height;
                translation = new Vector3f(0, sideY, face == BlockFace.NORTH ? -out : out);
            }
            default -> {
                rotation.rotateZ((float) Math.PI / 2);
                scale.x = height;
                translation = new Vector3f(face == BlockFace.WEST ? -out : out, sideY, 0);
            }
        }
        return new Transformation(translation, rotation, scale, new Quaternionf());
    }

    private void clear(Location block) {
        tops.remove(block);
        List<UUID> ids = shown.remove(block);
        if (ids == null) {
            return;
        }
        for (UUID id : ids) {
            Entity entity = org.bukkit.Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
    }

    private static boolean loaded(Location location) {
        return location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    private boolean inChunk(Location block, Chunk chunk) {
        return block.getWorld().equals(chunk.getWorld())
                && block.getBlockX() >> 4 == chunk.getX() && block.getBlockZ() >> 4 == chunk.getZ();
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity.getPersistentDataContainer().has(tag, PersistentDataType.BYTE)) {
                entity.remove();
            }
        }
        if (!shimmer.hasShimmer(event.getChunk())) {
            return;
        }
        for (Location block : shimmer.shimmerBlocks()) {
            if (inChunk(block, event.getChunk())) {
                refreshAround(block);
            }
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        for (Location block : List.copyOf(shown.keySet())) {
            if (inChunk(block, event.getChunk())) {
                clear(block);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        neighboursChanged(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        neighboursChanged(event.getBlock());
    }

    /** A block set or broken beside a pool opens or closes one of its faces. */
    private void neighboursChanged(Block changed) {
        Set<Location> pools = new HashSet<>();
        for (BlockFace face : FACES) {
            Location next = changed.getRelative(face).getLocation();
            if (shimmer.isShimmer(next)) {
                pools.add(next);
            }
        }
        if (pools.isEmpty()) {
            return;
        }
        org.bukkit.Bukkit.getScheduler().runTask(shimmer.getPlugin(), () -> pools.forEach(this::refresh));
    }
}
