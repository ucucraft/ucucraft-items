package net.ucucraft.items.item;

import net.ucucraft.items.util.ArmorSlots;
import net.ucucraft.items.util.Keys;
import net.ucucraft.items.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Builds and identifies custom items from the "items" config section. */
public final class ItemFactory implements net.ucucraft.items.api.ItemsApi {

    private final Plugin plugin;
    private final Keys keys;
    private final Map<String, ItemDef> defs = new LinkedHashMap<>();

    public ItemFactory(Plugin plugin, Keys keys) {
        this.plugin = plugin;
        this.keys = keys;
    }

    public void load(ConfigurationSection section) {
        load(section, null);
    }

    /** Names and lore come from the language file (item-names.<id>, item-lore.<id>) before the config. */
    public void load(ConfigurationSection section, net.ucucraft.items.config.Lang lang) {
        defs.clear();
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection s = section.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            Material material = Material.matchMaterial(s.getString("material", ""));
            if (material == null) {
                plugin.getLogger().warning("Item '" + id + "' has an invalid material, skipping.");
                continue;
            }
            Integer maxStack = s.contains("max-stack-size") ? s.getInt("max-stack-size") : null;
            EquipmentSlot slot = null;
            String slotName = s.getString("slot");
            if (slotName != null) {
                try {
                    slot = EquipmentSlot.valueOf(slotName.trim().toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Item '" + id + "' has an unknown slot '" + slotName + "'.");
                }
            }
            String name = lang != null && lang.raw("item-names." + id) != null ? lang.raw("item-names." + id) : s.getString("name");
            java.util.List<String> lore = lang != null && !lang.rawList("item-lore." + id).isEmpty()
                    ? lang.rawList("item-lore." + id) : s.getStringList("lore");
            ItemDef.Food food = food(id, s.getConfigurationSection("food"));
            Integer maxDamage = s.contains("max-damage") ? s.getInt("max-damage") : null;
            defs.put(id, new ItemDef(
                    id,
                    material,
                    name,
                    key(s.getString("item-model")),
                    key(s.getString("equippable-model")),
                    maxStack,
                    slot,
                    java.util.List.copyOf(lore),
                    food,
                    maxDamage,
                    s.getString("placeholder.shape"),
                    s.getStringList("placeholder.colors"),
                    s.contains("fuel-ticks") ? s.getInt("fuel-ticks") : null,
                    s.getBoolean("vanilla-uses", false),
                    s.getString("use-pose"),
                    s.getBoolean("boost", true),
                    s.isConfigurationSection("flight") ? new ItemDef.Flight(s.getInt("flight.ticks", 24),
                            s.getDouble("flight.lift", 0.32), (int) Math.round(s.getDouble("flight.cooldown-seconds", 10) * 20)) : null,
                    s.isConfigurationSection("weapon") ? new ItemDef.Weapon(s.getDouble("weapon.damage", 5), s.getDouble("weapon.speed", 1.1),
                            s.getDouble("weapon.thrown", 5), Material.matchMaterial(s.getString("weapon.repair", "")),
                            s.contains("weapon.mining") ? s.getDouble("weapon.mining") : null,
                            s.contains("weapon.charge") ? s.getDouble("weapon.charge") : null,
                            blocks(id, s.getStringList("weapon.harvests"))) : null,
                    (int) Math.round(s.getDouble("cooldown-seconds", 0) * 20)
            ));
        }
    }

    private java.util.Set<Material> blocks(String id, java.util.List<String> names) {
        var blocks = java.util.EnumSet.noneOf(Material.class);
        for (String name : names) {
            Material block = Material.matchMaterial(name);
            if (block != null && block.isBlock()) blocks.add(block);
            else plugin.getLogger().warning("Item '" + id + "' harvests an unknown block '" + name + "'.");
        }
        return blocks;
    }

    private ItemDef.Food food(String id, ConfigurationSection f) {
        if (f == null) {
            return null;
        }
        var effects = new java.util.ArrayList<org.bukkit.potion.PotionEffect>();
        for (var map : f.getMapList("effects")) {
            Object name = map.get("type");
            var type = name == null ? null : org.bukkit.Registry.EFFECT.get(NamespacedKey.minecraft(name.toString().toLowerCase(java.util.Locale.ROOT)));
            if (type == null) {
                plugin.getLogger().warning("Item '" + id + "' has an unknown food effect '" + name + "'.");
                continue;
            }
            int seconds = map.get("seconds") instanceof Number n ? n.intValue() : 30;
            int level = map.get("level") instanceof Number n ? n.intValue() : 1;
            effects.add(new org.bukkit.potion.PotionEffect(type, seconds * 20, Math.max(0, level - 1)));
        }
        String remainder = f.getString("remainder");
        return new ItemDef.Food(f.getInt("nutrition", 2), (float) f.getDouble("saturation", 1.2), f.getBoolean("always", false),
                (float) f.getDouble("seconds", 1.6), f.getBoolean("drink", false),
                remainder == null ? null : Material.matchMaterial(remainder), java.util.List.copyOf(effects));
    }

    private NamespacedKey key(String value) {
        return value == null || value.isBlank() ? null : NamespacedKey.fromString(value);
    }

    /** Adds a definition made elsewhere (the wardrobe's cosmetics), after {@link #load}. */
    public void register(ItemDef def) {
        defs.put(def.id(), def);
    }

    public java.util.Collection<ItemDef> defs() {
        return java.util.Collections.unmodifiableCollection(defs.values());
    }

    public Set<String> ids() {
        return defs.keySet();
    }

    /** The definition of a custom id, or null. */
    public ItemDef def(String id) {
        return id == null ? null : defs.get(id);
    }

    public boolean isKnown(String id) {
        return defs.containsKey(id);
    }

    /** Builds a fresh copy of the item; returns null for unknown ids. */
    public ItemStack build(String id) {
        ItemDef def = defs.get(id);
        if (def == null) {
            return null;
        }
        ItemStack item = new ItemStack(def.material());
        ItemMeta meta = item.getItemMeta();
        if (def.name() != null) {
            meta.itemName(Text.parse(def.name()));
        }
        if (def.itemModel() != null) {
            meta.setItemModel(def.itemModel());
        }
        if (def.maxStackSize() != null) {
            meta.setMaxStackSize(def.maxStackSize());
        }
        if (def.maxDamage() != null && meta instanceof org.bukkit.inventory.meta.Damageable damageable) {
            damageable.setMaxDamage(def.maxDamage());
        }
        if (def.equippableModel() != null) {
            EquippableComponent equippable = meta.getEquippable();
            EquipmentSlot slot = def.slot() != null ? def.slot() : ArmorSlots.slotOf(def.material());
            if (equippable != null && slot != null) {
                equippable.setSlot(slot);
                equippable.setModel(def.equippableModel());
                meta.setEquippable(equippable);
            }
        } else if (def.slot() != null) {
            // Worn, and drawn on the body by its item model (like a carved pumpkin): no armour layer, no overlay.
            EquippableComponent equippable = meta.getEquippable();
            equippable.setSlot(def.slot());
            equippable.setModel(null);
            equippable.setCameraOverlay(null);
            meta.setEquippable(equippable);
        }
        if (!def.lore().isEmpty()) {
            meta.lore(def.lore().stream()
                    .map(line -> Text.parse(line).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false))
                    .toList());
        }
        meta.getPersistentDataContainer().set(keys.itemId, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        if (def.flight() != null || def.cooldownTicks() > 0) {
            // Its own cooldown group, so the recharge sweep shows on this item and no other of its material.
            item.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_COOLDOWN,
                    io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(0.05f).cooldownGroup(cooldownGroup(def.id())).build());
        }
        if (def.weapon() != null) {
            applyWeapon(item, def.weapon());
            if (def.weapon().charge() != null) applyCharge(item, def.weapon().charge().floatValue());
            if (def.weapon().mining() != null) applyMining(item, def.weapon().mining().floatValue());
            applyHarvests(item, def.weapon().harvests());
        }
        if (def.food() != null) {
            applyFood(item, def.food());
        } else if (def.usePose() != null) {
            applyUsePose(item, def);
        }
        return item;
    }

    /** Melee numbers on the vanilla modifier keys, so the tooltip reads like any weapon's. A bare hand has 1 and 4. */
    @SuppressWarnings("UnstableApiUsage")
    private static void applyWeapon(ItemStack item, ItemDef.Weapon weapon) {
        var hand = org.bukkit.inventory.EquipmentSlotGroup.MAINHAND;
        var add = org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER;
        item.setData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS,
                io.papermc.paper.datacomponent.item.ItemAttributeModifiers.itemAttributes()
                        .addModifier(org.bukkit.attribute.Attribute.ATTACK_DAMAGE, new org.bukkit.attribute.AttributeModifier(
                                NamespacedKey.minecraft("base_attack_damage"), weapon.damage() - 1, add, hand))
                        .addModifier(org.bukkit.attribute.Attribute.ATTACK_SPEED, new org.bukkit.attribute.AttributeModifier(
                                NamespacedKey.minecraft("base_attack_speed"), weapon.speed() - 4, add, hand))
                        .build());
        if (weapon.repair() != null) {
            item.setData(io.papermc.paper.datacomponent.DataComponentTypes.REPAIRABLE,
                    io.papermc.paper.datacomponent.item.Repairable.repairable(io.papermc.paper.registry.set.RegistrySet.keySet(
                            io.papermc.paper.registry.RegistryKey.ITEM,
                            io.papermc.paper.registry.TypedKey.create(io.papermc.paper.registry.RegistryKey.ITEM, weapon.repair().getKey()))));
        }
    }

    /** A spear's charge damage: the game takes it from this component, not from attack damage. */
    @SuppressWarnings("UnstableApiUsage")
    private static void applyCharge(ItemStack item, float multiplier) {
        var type = io.papermc.paper.datacomponent.DataComponentTypes.KINETIC_WEAPON;
        var k = item.getData(type);
        if (k == null) return;
        item.setData(type, io.papermc.paper.datacomponent.item.KineticWeapon.kineticWeapon().contactCooldownTicks(k.contactCooldownTicks())
                .delayTicks(k.delayTicks()).dismountConditions(k.dismountConditions()).knockbackConditions(k.knockbackConditions())
                .damageConditions(k.damageConditions()).forwardMovement(k.forwardMovement()).damageMultiplier(multiplier)
                .sound(k.sound()).hitSound(k.hitSound()).build());
    }

    /** The base tool with its fastest rule, the one for its own blocks, at another speed. What it can harvest stays. */
    @SuppressWarnings("UnstableApiUsage")
    private static void applyMining(ItemStack item, float speed) {
        var type = io.papermc.paper.datacomponent.DataComponentTypes.TOOL;
        var tool = item.getData(type);
        if (tool == null) return;
        float own = 0;
        for (var rule : tool.rules()) if (rule.speed() != null) own = Math.max(own, rule.speed());
        var changed = io.papermc.paper.datacomponent.item.Tool.tool().defaultMiningSpeed(tool.defaultMiningSpeed())
                .damagePerBlock(tool.damagePerBlock()).canDestroyBlocksInCreative(tool.canDestroyBlocksInCreative());
        for (var rule : tool.rules()) {
            changed.addRule(io.papermc.paper.datacomponent.item.Tool.rule(rule.blocks(),
                    rule.speed() != null && rule.speed() == own ? Float.valueOf(speed) : rule.speed(), rule.correctForDrops()));
        }
        item.setData(type, changed.build());
    }

    /** Lets the tool dig and collect these blocks: the first rule that names a block wins, so this one goes on top. */
    @SuppressWarnings("UnstableApiUsage")
    private static void applyHarvests(ItemStack item, java.util.Set<Material> blocks) {
        var type = io.papermc.paper.datacomponent.DataComponentTypes.TOOL;
        var tool = item.getData(type);
        if (tool == null || blocks.isEmpty()) return;
        float own = tool.defaultMiningSpeed();
        for (var rule : tool.rules()) if (rule.speed() != null) own = Math.max(own, rule.speed());
        var registry = io.papermc.paper.registry.RegistryKey.BLOCK;
        var keys = blocks.stream().map(b -> io.papermc.paper.registry.TypedKey.create(registry, b.getKey())).toList();
        var changed = io.papermc.paper.datacomponent.item.Tool.tool().defaultMiningSpeed(tool.defaultMiningSpeed())
                .damagePerBlock(tool.damagePerBlock()).canDestroyBlocksInCreative(tool.canDestroyBlocksInCreative())
                .addRule(io.papermc.paper.datacomponent.item.Tool.rule(
                        io.papermc.paper.registry.set.RegistrySet.keySet(registry, keys), own, net.kyori.adventure.util.TriState.TRUE));
        for (var rule : tool.rules()) changed.addRule(rule);
        item.setData(type, changed.build());
    }

    /** Teaches a tool made before its harvests were set to collect the block. True if the item changed. */
    @SuppressWarnings("UnstableApiUsage")
    public boolean updateHarvests(ItemStack item, Material block) {
        String id = idOf(item);
        ItemDef def = id == null ? null : defs.get(id);
        if (def == null || def.weapon() == null || !def.weapon().harvests().contains(block)
                || block.createBlockData().isPreferredTool(item)) return false;
        applyHarvests(item, def.weapon().harvests());
        return true;
    }

    /**
     * Right-click held plays an arm pose, such as the trident pose that holds the umbrella overhead.
     * Vanilla has no pose for merely holding an item, so this is the way to raise the arm. The use never
     * completes (a day of holding) and does not slow the player down.
     */
    @SuppressWarnings("UnstableApiUsage")
    private void applyUsePose(ItemStack item, ItemDef def) {
        io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation animation;
        try {
            animation = io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.valueOf(def.usePose().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Item '" + def.id() + "' has an unknown use-pose '" + def.usePose() + "'.");
            return;
        }
        var consumable = io.papermc.paper.datacomponent.item.Consumable.consumable().consumeSeconds(86_400f).animation(animation)
                .hasConsumeParticles(false);
        var silent = org.bukkit.Registry.SOUNDS.get(NamespacedKey.minecraft("intentionally_empty"));
        if (silent != null) consumable.sound(silent);
        item.setData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE, consumable.build());
        item.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_EFFECTS,
                io.papermc.paper.datacomponent.item.UseEffects.useEffects().canSprint(true).speedMultiplier(1f).build());
    }

    /** The cooldown group that flying wings recharge in. */
    public NamespacedKey cooldownGroup(String id) {
        return keys.of("cooldown_" + id);
    }

    @Override
    public ItemStack create(String id, int amount) {
        ItemStack item = build(id);
        if (item != null) item.setAmount(Math.max(1, Math.min(amount, item.getMaxStackSize())));
        return item;
    }

    @Override
    public String id(ItemStack item) {
        return idOf(item);
    }

    /** Returns the custom id stored on the item, or null if it is not one of ours. */
    public String idOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .get(keys.itemId, PersistentDataType.STRING);
    }

    @SuppressWarnings("UnstableApiUsage")
    private static void applyFood(ItemStack item, ItemDef.Food food) {
        item.setData(io.papermc.paper.datacomponent.DataComponentTypes.FOOD,
                io.papermc.paper.datacomponent.item.FoodProperties.food()
                        .nutrition(food.nutrition()).saturation(food.saturation()).canAlwaysEat(food.always()).build());
        var consumable = io.papermc.paper.datacomponent.item.Consumable.consumable()
                .consumeSeconds(food.seconds())
                .animation(food.drink() ? io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.DRINK
                        : io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.EAT)
                .sound(food.drink() ? org.bukkit.Sound.ENTITY_GENERIC_DRINK : org.bukkit.Sound.ENTITY_GENERIC_EAT)
                .hasConsumeParticles(!food.drink());
        if (!food.effects().isEmpty()) {
            consumable.addEffect(io.papermc.paper.datacomponent.item.consumable.ConsumeEffect.applyStatusEffects(food.effects(), 1f));
        }
        item.setData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE, consumable.build());
        if (food.remainder() != null) {
            item.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_REMAINDER,
                    io.papermc.paper.datacomponent.item.UseRemainder.useRemainder(new ItemStack(food.remainder())));
        }
    }
}
