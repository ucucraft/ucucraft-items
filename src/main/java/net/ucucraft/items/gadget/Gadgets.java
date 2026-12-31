package net.ucucraft.items.gadget;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.ucucraft.items.config.Lang;
import net.ucucraft.items.item.ItemDef;
import net.ucucraft.items.item.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Levelled;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * Tools crafted from mob drops. Each does two things: one for a click and one for a sneaking click, or
 * one held and one used. Numbers are in config.yml under gadgets, cooldowns on the items themselves.
 * The war banner's work is in Mobs, the border stone's and the path charter's in Countries.
 */
public final class Gadgets implements Listener {

    private static final Map<Material, Material> SMELTS = Map.of(Material.RAW_IRON, Material.IRON_INGOT,
            Material.RAW_COPPER, Material.COPPER_INGOT, Material.RAW_GOLD, Material.GOLD_INGOT);

    private static final java.util.Set<EntityType> BURNING = java.util.Set.of(EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.GHAST, EntityType.WITHER_SKELETON);

    private final Plugin plugin;
    private final ItemFactory items;
    private final Lang lang;
    private final List<BlockDisplay> marks = new ArrayList<>();

    public Gadgets(Plugin plugin, ItemFactory items, Lang lang) {
        this.plugin = plugin;
        this.items = items;
        this.lang = lang;
    }

    public void stop() {
        marks.forEach(BlockDisplay::remove);
        marks.clear();
    }

    private double number(String path, double fallback) {
        return plugin.getConfig().getDouble("gadgets." + path, fallback);
    }

    private String held(Player player) {
        return items.idOf(player.getInventory().getItemInMainHand());
    }

    /** The id in either hand, for tools that work while carried there. */
    private boolean holds(Player player, String id) {
        return id.equals(held(player)) || id.equals(items.idOf(player.getInventory().getItemInOffHand()));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (item == null || !event.getAction().isRightClick() || event.useItemInHand() == Event.Result.DENY) return;
        String id = items.idOf(item);
        if (id == null) return;
        Player player = event.getPlayer();
        boolean sneaking = player.isSneaking();
        if (!List.of("golem_gauntlet", "gale_horn", "tide_pearl", "miners_lamp", "bloom_staff").contains(id)) return;
        // A chest or a door still opens with the tool in hand.
        if (event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable() && !sneaking) return;
        event.setCancelled(true);
        if (player.hasCooldown(item)) return;
        boolean done = switch (id) {
            case "golem_gauntlet" -> slam(player);
            case "gale_horn" -> sneaking ? leap(player) : blast(player);
            case "tide_pearl" -> player.isUnderWater() ? dive(player) : douse(player);
            case "miners_lamp" -> sneaking ? hunt(player) : prospect(player);
            case "bloom_staff" -> sneaking ? mend(player) : grow(player);
            default -> false;
        };
        ItemDef def = items.def(id);
        if (done && def != null && def.cooldownTicks() > 0) player.setCooldown(item, def.cooldownTicks());
        if (done) player.swingHand(event.getHand() == null ? EquipmentSlot.HAND : event.getHand());
    }

    // ------------------------------------------------------------------ golem gauntlet
    private boolean slam(Player player) {
        double range = number("golem-gauntlet.range", 4);
        for (var near : player.getNearbyEntities(range, 2, range)) {
            if (!(near instanceof Enemy) || !(near instanceof LivingEntity mob)) continue;
            mob.damage(number("golem-gauntlet.damage", 7), player);
            mob.setVelocity(mob.getVelocity().add(new Vector(0, number("golem-gauntlet.lift", .75), 0)));
        }
        Location at = player.getLocation();
        Block ground = at.clone().subtract(0, .5, 0).getBlock();
        player.getWorld().spawnParticle(Particle.BLOCK, at, 90, range / 2, .1, range / 2,
                ground.isEmpty() ? Material.STONE.createBlockData() : ground.getBlockData());
        player.getWorld().playSound(at, Sound.ITEM_MACE_SMASH_GROUND, SoundCategory.PLAYERS, 1, .7f);
        return true;
    }

    /** Stone hands stand their ground. */
    @EventHandler(ignoreCancelled = true)
    public void onKnockback(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player player && "golem_gauntlet".equals(held(player))) event.setCancelled(true);
    }

    // ------------------------------------------------------------------ venom dagger
    /** The first cut poisons. A cut into a poisoned enemy bursts the venom for more damage. */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onStab(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity target)
                || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !"venom_dagger".equals(held(player))
                || player.getAttackCooldown() < .9f) return;
        if (target.hasPotionEffect(PotionEffectType.POISON)) {
            event.setDamage(event.getDamage() + number("venom-dagger.burst", 4));
            target.removePotionEffect(PotionEffectType.POISON);
            target.getWorld().spawnParticle(Particle.ITEM_SLIME, target.getEyeLocation(), 16, .3, .3, .3);
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_BEE_STING, SoundCategory.PLAYERS, 1, .7f);
        } else {
            target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, (int) (number("venom-dagger.poison-seconds", 4) * 20), 0), true);
        }
    }

    // ------------------------------------------------------------------ gale horn
    private boolean blast(Player player) {
        double range = number("gale-horn.range", 9), force = number("gale-horn.force", 1.7);
        for (var near : player.getNearbyEntities(range, range / 2, range)) {
            if (!(near instanceof Enemy) && !(near instanceof Projectile shot && shot.getShooter() instanceof Enemy)) continue;
            Vector away = near.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            if (away.lengthSquared() < .01) away = player.getLocation().getDirection().setY(0);
            if (away.lengthSquared() < .01) continue;
            near.setVelocity(away.normalize().multiply(force).setY(.45));
        }
        gust(player);
        return true;
    }

    private boolean leap(Player player) {
        player.setVelocity(player.getLocation().getDirection().setY(0).multiply(.5).setY(number("gale-horn.leap", 1.25)));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, (int) (number("gale-horn.slow-fall-seconds", 7) * 20), 0));
        gust(player);
        return true;
    }

    private static void gust(Player player) {
        player.getWorld().spawnParticle(Particle.GUST_EMITTER_SMALL, player.getLocation().add(0, 1, 0), 1);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, SoundCategory.PLAYERS, 1.4f, .7f);
    }

    // ------------------------------------------------------------------ frost lantern and ember charm
    /** Every quarter of a second: water freezes underfoot and monsters close by slow down. */
    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isInsideVehicle() || !holds(player, "frost_lantern")) continue;
            if (!player.isSneaking() && !player.isFlying() && !player.isInWater()) freeze(player);
            double range = number("frost-lantern.range", 5);
            for (var near : player.getNearbyEntities(range, 3, range)) {
                if (near instanceof Enemy && near instanceof LivingEntity mob)
                    mob.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 1, true, false));
            }
        }
    }

    /** Frosted ice, as Frost Walker leaves: it cracks and melts by itself. */
    private void freeze(Player player) {
        Block centre = player.getLocation().subtract(0, 1, 0).getBlock();
        int r = (int) Math.clamp(number("frost-lantern.ice-radius", 2), 0, 4);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                Block water = centre.getRelative(dx, 0, dz);
                if (water.getType() != Material.WATER || !(water.getBlockData() instanceof Levelled level) || level.getLevel() != 0
                        || !water.getRelative(BlockFace.UP).isEmpty() || !water.getWorld().getNearbyEntities(water.getBoundingBox()).isEmpty()) continue;
                var state = water.getState();
                state.setType(Material.FROSTED_ICE);
                if (new org.bukkit.event.block.EntityBlockFormEvent(player, water, state).callEvent()) water.setType(Material.FROSTED_ICE);
            }
        }
    }

    /** Fire goes out on whoever carries the charm. Lava does not, but it buys time to climb out. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBurn(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !holds(player, "ember_charm")) return;
        switch (event.getCause()) {
            case FIRE, FIRE_TICK, CAMPFIRE, HOT_FLOOR -> {
                event.setCancelled(true);
                player.setFireTicks(0);
            }
            case LAVA -> {
                ItemStack charm = "ember_charm".equals(held(player)) ? player.getInventory().getItemInMainHand() : player.getInventory().getItemInOffHand();
                if (player.hasCooldown(charm)) return;
                event.setCancelled(true);
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, (int) (number("ember-charm.lava-seconds", 8) * 20), 0));
                player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, .5f, 1.6f);
                ItemDef def = items.def("ember_charm");
                if (def != null) player.setCooldown(charm, def.cooldownTicks());
            }
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMine(BlockDropItemEvent event) {
        if (!holds(event.getPlayer(), "ember_charm")) return;
        boolean smelted = false;
        for (Item drop : event.getItems()) {
            ItemStack stack = drop.getItemStack();
            Material ingot = SMELTS.get(stack.getType());
            if (ingot == null || items.idOf(stack) != null) continue;
            drop.setItemStack(new ItemStack(ingot, stack.getAmount()));
            smelted = true;
        }
        if (smelted) event.getBlock().getWorld().spawnParticle(Particle.FLAME, event.getBlock().getLocation().toCenterLocation(), 8, .25, .25, .25, .01);
    }

    // ------------------------------------------------------------------ tide pearl
    private boolean dive(Player player) {
        int ticks = (int) (number("tide-pearl.dive-seconds", 60) * 20);
        player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, ticks, 0));
        player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, ticks, 0));
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_CONDUIT_ACTIVATE, SoundCategory.PLAYERS, 1, 1.2f);
        return true;
    }

    private boolean douse(Player player) {
        int r = (int) Math.clamp(number("tide-pearl.douse-range", 8), 1, 12);
        Block centre = player.getLocation().getBlock();
        for (int dx = -r; dx <= r; dx++) for (int dy = -r / 2; dy <= r / 2; dy++) for (int dz = -r; dz <= r; dz++) {
            Block block = centre.getRelative(dx, dy, dz);
            if (Tag.FIRE.isTagged(block.getType())) block.setType(Material.AIR);
        }
        for (Player near : player.getLocation().getNearbyPlayers(r)) near.setFireTicks(0);
        for (var near : player.getNearbyEntities(r, r / 2.0, r)) {
            // Creatures of fire take the wave badly.
            if (near instanceof Enemy && near instanceof LivingEntity mob && (mob.getFireTicks() > 0 || BURNING.contains(mob.getType())))
                mob.damage(number("tide-pearl.steam-damage", 6), org.bukkit.damage.DamageSource.builder(DamageType.MAGIC)
                        .withCausingEntity(player).withDirectEntity(player).build());
        }
        player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation().add(0, 1, 0), 300, r / 2.0, 1, r / 2.0);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, SoundCategory.PLAYERS, 1, .8f);
        return true;
    }

    // ------------------------------------------------------------------ miner's lamp
    /** Outlines ores around the player through the rock, for them alone. */
    private boolean prospect(Player player) {
        int r = (int) Math.clamp(number("miners-lamp.ore-range", 7), 1, 12);
        int most = (int) number("miners-lamp.most-ores", 48);
        var found = new ArrayList<BlockDisplay>();
        Block centre = player.getLocation().getBlock();
        for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
            if (found.size() >= most) break;
            Block block = centre.getRelative(dx, dy, dz);
            String name = block.getType().name();
            if (!name.endsWith("_ORE") && block.getType() != Material.ANCIENT_DEBRIS) continue;
            found.add(block.getWorld().spawn(block.getLocation(), BlockDisplay.class, display -> {
                display.setVisibleByDefault(false);
                display.setPersistent(false);
                display.setBlock(block.getBlockData());
                display.setGlowing(true);
                display.setGlowColorOverride(colour(name));
            }));
        }
        if (found.isEmpty()) {
            player.sendActionBar(lang.component("gadget-no-ore", Map.of()));
        }
        for (BlockDisplay display : found) player.showEntity(plugin, display);
        marks.addAll(found);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            found.forEach(BlockDisplay::remove);
            marks.removeAll(found);
        }, (long) (number("miners-lamp.seconds", 8) * 20));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 1, .8f);
        return true;
    }

    private static Color colour(String ore) {
        if (ore.contains("DIAMOND")) return Color.AQUA;
        if (ore.contains("GOLD")) return Color.YELLOW;
        if (ore.contains("REDSTONE")) return Color.RED;
        if (ore.contains("LAPIS")) return Color.BLUE;
        if (ore.contains("EMERALD")) return Color.LIME;
        if (ore.contains("COPPER")) return Color.ORANGE;
        if (ore.contains("COAL")) return Color.GRAY;
        return Color.WHITE;
    }

    private boolean hunt(Player player) {
        double range = number("miners-lamp.monster-range", 20);
        int ticks = (int) (number("miners-lamp.seconds", 8) * 20);
        for (var near : player.getNearbyEntities(range, range / 2, range)) {
            if (near instanceof Enemy && near instanceof LivingEntity mob)
                mob.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false));
        }
        player.playSound(player.getLocation(), Sound.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, .6f, 1.4f);
        return true;
    }

    // ------------------------------------------------------------------ bloom staff
    private boolean grow(Player player) {
        Block target = player.getTargetBlockExact(6);
        if (target == null) return false;
        int r = (int) Math.clamp(number("bloom-staff.crop-radius", 2), 0, 4), grown = 0;
        for (int dx = -r; dx <= r; dx++) for (int dy = 0; dy <= 1; dy++) for (int dz = -r; dz <= r; dz++) {
            Block crop = target.getRelative(dx, dy, dz);
            if (!Tag.CROPS.isTagged(crop.getType()) || !(crop.getBlockData() instanceof Ageable age) || age.getAge() >= age.getMaximumAge()) continue;
            // Through the game's own bone meal, so farming and protection plugins have their say.
            if (crop.applyBoneMeal(BlockFace.UP)) grown++;
        }
        if (grown == 0) return false;
        player.getWorld().playSound(target.getLocation(), Sound.ITEM_BONE_MEAL_USE, SoundCategory.PLAYERS, 1, 1);
        return true;
    }

    private boolean mend(Player player) {
        double range = number("bloom-staff.heal-range", 6);
        var effect = new PotionEffect(PotionEffectType.REGENERATION, (int) (number("bloom-staff.heal-seconds", 6) * 20), 1);
        player.addPotionEffect(effect);
        for (var near : player.getNearbyEntities(range, range / 2, range)) {
            if (near instanceof Player || near instanceof org.bukkit.entity.Animals) ((LivingEntity) near).addPotionEffect(effect);
        }
        player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 1.4, 0), 12, range / 3, .6, range / 3);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AZALEA_LEAVES_PLACE, SoundCategory.PLAYERS, 1.2f, 1.2f);
        return true;
    }
}
