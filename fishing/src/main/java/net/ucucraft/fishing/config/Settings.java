package net.ucucraft.fishing.config;

import net.ucucraft.fishing.model.Bait;
import net.ucucraft.fishing.model.Behaviour;
import net.ucucraft.fishing.model.FishKind;
import net.ucucraft.fishing.model.Habitat;
import net.ucucraft.fishing.model.Range;
import net.ucucraft.fishing.model.Rarity;
import net.ucucraft.fishing.model.Rod;
import net.ucucraft.fishing.model.TensionGame;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Typed view of config.yml, fish.yml, gear.yml and treasure.yml. Parsing has no server
 * dependency so the bundled files are checked by unit tests. A broken fish, rod or bait is
 * reported to {@code warn} and skipped; the rest still loads.
 */
public record Settings(String language, Minigame minigame, Catching catching, Stocks stocks,
                       TreeMap<Integer, Integer> milestones, boolean announceRecords, Rarity announceFrom,
                       Worms worms, Bottles bottles, int saveMinutes,
                       List<FishKind> fish, Map<String, Rod> rods, Map<String, Bait> bait, Treasure treasure) {

    public record Minigame(boolean enabled, boolean byDefault, String input, int periodTicks, int cells,
                           TensionGame.Params base, double overmatchZone, double overmatchLoss, int snapMargin,
                           double snapChancePerPoint, int timeoutSeconds, boolean biteCue, boolean loseBaitOnEscape,
                           String winSound, String loseSound) {
    }

    public record Catching(double treasureBase, double treasurePerLuck, double treasureMax,
                           double junkBase, double junkPerLuck, double junkMin, Map<String, Double> junk,
                           double luckPerTier, double rainWait, Map<Rarity, Integer> xp, double sizeSkew,
                           int deepDepth) {

        public double treasureChance(double luck) {
            return Math.clamp(treasureBase + luck * treasurePerLuck, 0, treasureMax);
        }

        public double junkChance(double luck) {
            return Math.clamp(junkBase + luck * junkPerLuck, junkMin, 1);
        }
    }

    public record Stocks(boolean enabled, int cellSize, double perHour, Map<String, Double> seasons,
                         Map<Habitat, Double> capacity, double waitPenalty, double rarityExponent,
                         double warnBelow, double fishedOutBelow) {

        public double season(String key) {
            return key == null ? 1 : seasons.getOrDefault(key, 1.0);
        }
    }

    public record Worms(double chance, double rainMultiplier, Set<String> blocks, boolean shovelOnly) {
    }

    public record Bottles(double minDistance, double maxDistance, double spawnRadius, double expireHours,
                          int rollsMin, int rollsMax, int pointerTicks) {
    }

    /** A vanilla armor trim template or an enchanted book from fishing. */
    public record Template(String trim, String book, double weight, Set<Habitat> habitats) {
    }

    public record Treasure(Map<String, Double> categories, List<Template> templates,
                           List<String> scrolls, Map<String, List<String>> scrollsByRegion,
                           Map<String, Range> supplies, Map<String, Map<String, Range>> suppliesByRegion,
                           Map<String, Double> vanilla) {
    }

    public static Settings parse(ConfigurationSection config, ConfigurationSection fishFile,
                                 ConfigurationSection gearFile, ConfigurationSection treasureFile,
                                 Consumer<String> warn) {
        ConfigurationSection m = section(config, "minigame");
        var minigame = new Minigame(
                m.getBoolean("enabled", true),
                m.getBoolean("default", true),
                m.getString("input", "jump").toLowerCase(Locale.ROOT),
                Math.max(1, m.getInt("period-ticks", 2)),
                Math.max(8, m.getInt("track-cells", 32)),
                new TensionGame.Params(0.24, m.getDouble("lift", 3.0), m.getDouble("gravity", 2.2),
                        m.getDouble("fish-speed", 0.35), m.getDouble("fish-jumps", 0.6),
                        m.getDouble("gain", 0.18), m.getDouble("loss", 0.16), m.getDouble("start-progress", 0.35)),
                m.getDouble("overmatched-zone", 0.75),
                m.getDouble("overmatched-loss", 0.5),
                m.getInt("snap-margin", 1),
                m.getDouble("snap-chance-per-point", 0.35),
                m.getInt("timeout-seconds", 45),
                m.getBoolean("bite-cue", true),
                m.getBoolean("lose-bait-on-escape", true),
                m.getString("win-sound", ""),
                m.getString("lose-sound", ""));

        ConfigurationSection c = section(config, "catch");
        Map<Rarity, Integer> xp = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values()) xp.put(r, c.getInt("xp." + r.key(), 1 + r.ordinal() * 4));
        var catching = new Catching(
                c.getDouble("treasure.base-chance", 0.03), c.getDouble("treasure.per-luck", 0.012),
                c.getDouble("treasure.max-chance", 0.2),
                c.getDouble("junk.base-chance", 0.08), c.getDouble("junk.per-luck", -0.015),
                c.getDouble("junk.min-chance", 0.01), doubles(section(c, "junk.items")),
                c.getDouble("luck-per-tier", 0.15), c.getDouble("rain-wait", 0.8), xp,
                c.getDouble("size-skew", 2.4), c.getInt("deep-depth", 16));

        ConfigurationSection s = section(config, "stocks");
        Map<Habitat, Double> capacity = new EnumMap<>(Habitat.class);
        for (Habitat h : Habitat.values()) capacity.put(h, s.getDouble("capacity." + h.key(), 30));
        var stocks = new Stocks(s.getBoolean("enabled", true), Math.max(16, s.getInt("cell-size", 64)),
                s.getDouble("regrow-per-hour", 0.08), doubles(section(s, "seasons")), capacity,
                s.getDouble("wait-penalty", 2.0), s.getDouble("rarity-exponent", 0.6),
                s.getDouble("warn-below", 0.35), s.getDouble("fished-out-below", 0.1));

        TreeMap<Integer, Integer> milestones = new TreeMap<>();
        ConfigurationSection ms = section(config, "journal.milestones");
        for (String key : ms.getKeys(false)) {
            try {
                milestones.put(Integer.parseInt(key), ms.getInt(key));
            } catch (NumberFormatException e) {
                warn.accept("journal.milestones." + key + " is not a number");
            }
        }

        ConfigurationSection w = section(config, "worms");
        var worms = new Worms(w.getDouble("chance", 0.05), w.getDouble("rain-multiplier", 2.0),
                upper(w.getStringList("blocks")), w.getBoolean("shovel-only", true));

        ConfigurationSection b = section(config, "bottles");
        var bottles = new Bottles(b.getDouble("distance.min", 250), b.getDouble("distance.max", 900),
                b.getDouble("spawn-radius", 10), b.getDouble("expire-hours", 168),
                b.getInt("coffer-rolls.min", 3), b.getInt("coffer-rolls.max", 5),
                Math.max(5, b.getInt("pointer-period-ticks", 20)));

        List<FishKind> fish = new ArrayList<>();
        for (String id : fishFile.getKeys(false)) {
            try {
                fish.add(fishKind(id, section(fishFile, id)));
            } catch (RuntimeException e) {
                warn.accept("fish.yml " + id + ": " + e.getMessage());
            }
        }

        Map<String, Rod> rods = new LinkedHashMap<>();
        ConfigurationSection rodSection = section(gearFile, "rods");
        for (String id : rodSection.getKeys(false)) {
            ConfigurationSection r = section(rodSection, id);
            rods.put(id, new Rod(id, r.getString("era"), r.getInt("line", 2), r.getDouble("zone", 0.24),
                    r.getDouble("reel", 1), r.getDouble("lure", 1), r.getDouble("luck", 0), r.getDouble("size-bonus", 0)));
        }
        rods.putIfAbsent("vanilla", Rod.PLAIN);

        Map<String, Bait> bait = new LinkedHashMap<>();
        ConfigurationSection baitSection = section(gearFile, "bait");
        for (String id : baitSection.getKeys(false)) {
            ConfigurationSection e = section(baitSection, id);
            String material = e.getString("material");
            if (e.getString("item") == null && e.getString("fish") == null && material == null) {
                warn.accept("gear.yml bait." + id + " needs item, fish or material");
                continue;
            }
            bait.put(id, new Bait(id, e.getString("item"), e.getString("fish"),
                    material == null ? null : material.toUpperCase(Locale.ROOT), e.getDouble("lure", 1),
                    e.getDouble("luck", 0), e.getDouble("stock-cost", 1), doubles(section(e, "attracts"))));
        }

        return new Settings(config.getString("language", "en"), minigame, catching, stocks, milestones,
                config.getBoolean("records.announce", true),
                Rarity.of(config.getString("records.announce-min-rarity", "rare")),
                worms, bottles, Math.max(1, config.getInt("data.save-minutes", 5)),
                fish, rods, bait, treasure(treasureFile));
    }

    static FishKind fishKind(String id, ConfigurationSection f) {
        String item = f.getString("item");
        String material = f.getString("material");
        if (item == null && material == null) throw new IllegalArgumentException("needs item or material");
        Range size = f.contains("size") ? Range.parse(f.getString("size")) : null;
        FishKind.Cook cook = null;
        if (f.isConfigurationSection("cook")) {
            ConfigurationSection k = section(f, "cook");
            cook = new FishKind.Cook(k.getString("result", "COOKED_COD").toUpperCase(Locale.ROOT),
                    k.getDouble("kg-per-portion", 1.5), Math.max(1, k.getInt("max", 4)));
        }
        Set<Habitat> habitats = new LinkedHashSet<>();
        for (String h : f.getStringList("habitats")) habitats.add(Habitat.of(h));
        return new FishKind(id, item, material == null ? null : material.toUpperCase(Locale.ROOT),
                Rarity.of(f.getString("rarity", "common")), lower(f.getStringList("tags")),
                f.getDouble("weight", 10), size, Behaviour.of(f.getString("behaviour", "steady")),
                Math.clamp(f.getInt("difficulty", 3), 1, 10), Math.clamp(f.getInt("strength", 1), 1, 10),
                f.contains("minigame") ? f.getBoolean("minigame") : null, habitats,
                lower(f.getStringList("regions")), lower(f.getStringList("belts")), lower(f.getStringList("seasons")),
                lower(f.getStringList("times")), lower(f.getStringList("conditions")), lower(f.getStringList("events")),
                f.getInt("min-depth", 0), doubles(section(f, "boosts")), f.getDouble("stock-cost", 1), cook);
    }

    static Treasure treasure(ConfigurationSection t) {
        List<Template> templates = new ArrayList<>();
        for (Map<?, ?> map : t.getMapList("templates")) {
            Set<Habitat> habitats = new LinkedHashSet<>();
            if (map.get("habitats") instanceof List<?> list) for (Object h : list) habitats.add(Habitat.of(h.toString()));
            Object weight = map.get("weight");
            templates.add(new Template(str(map.get("trim")), str(map.get("book")),
                    weight == null ? 1 : Double.parseDouble(weight.toString()), habitats));
        }
        Map<String, List<String>> scrollsByRegion = new LinkedHashMap<>();
        ConfigurationSection sr = section(t, "scrolls.regions");
        for (String region : sr.getKeys(false)) scrollsByRegion.put(region, List.copyOf(lower(sr.getStringList(region))));
        Map<String, Map<String, Range>> suppliesByRegion = new LinkedHashMap<>();
        ConfigurationSection su = section(t, "supplies.regions");
        for (String region : su.getKeys(false)) suppliesByRegion.put(region, ranges(section(su, region)));
        return new Treasure(doubles(section(t, "categories")), templates,
                List.copyOf(lower(t.getStringList("scrolls.default"))), scrollsByRegion,
                ranges(section(t, "supplies.default")), suppliesByRegion, doubles(section(t, "vanilla")));
    }

    private static String str(Object o) {
        return o == null ? null : o.toString().toLowerCase(Locale.ROOT);
    }

    private static ConfigurationSection section(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent == null ? null : parent.getConfigurationSection(path);
        return s != null ? s : new org.bukkit.configuration.MemoryConfiguration();
    }

    private static Map<String, Double> doubles(ConfigurationSection s) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (String key : s.getKeys(false)) out.put(key, s.getDouble(key));
        return out;
    }

    private static Map<String, Range> ranges(ConfigurationSection s) {
        Map<String, Range> out = new LinkedHashMap<>();
        for (String key : s.getKeys(false)) out.put(key.toUpperCase(Locale.ROOT), Range.parse(String.valueOf(s.get(key))));
        return out;
    }

    private static Set<String> lower(List<String> list) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : list) out.add(s.toLowerCase(Locale.ROOT));
        return out;
    }

    private static Set<String> upper(List<String> list) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : list) out.add(s.toUpperCase(Locale.ROOT));
        return out;
    }
}
