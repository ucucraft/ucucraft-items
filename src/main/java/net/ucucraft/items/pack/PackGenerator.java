package net.ucucraft.items.pack;

import org.bukkit.plugin.Plugin;
import net.ucucraft.items.item.ItemDef;
import net.ucucraft.items.ore.OreBlocks;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generates a self-contained resource pack for the custom items.
 * <p>
 * The art comes ready-made in the jar (pack/files.txt, exported from ucucraft-mobs art/). Any PNG put
 * in the drop-in folder {@code plugins/UcucraftItems/textures/} replaces the bundled file at the same
 * path; run {@code /items pack} after changing one. Items that declare a placeholder shape (the fishing
 * items) and have no bundled art yet are seeded there as simple drawings until they have art of their own.
 */
public final class PackGenerator {

    /**
     * SHA-256 of the placeholders earlier versions seeded into textures/ for the rose gold set, hammer,
     * lockpick and Enderstone ores. Those items now have drawn art in the jar, so these files are moved
     * aside (to textures/old-placeholders/) instead of covering it.
     */
    private static final java.util.Set<String> OLD_PLACEHOLDERS = java.util.Set.of(
            "960c89b61632880a2101dd063398597c41d9a9340eaaed842ba5ad8284411513",
            "5ea2fe21dd8ae6c97d3a11fc11c31889bffe5222d480af288bcc7054597904ee",
            "88dacf2a4499036560ef9641d046ee42ad9f058a68aefe2eeee2336b5aeb238b",
            "aa23862061197d452ba1c53ef1ffa0430537cb67ed5e8953286b3f3022ea850f",
            "8a264fe8c9cad4b46c3d05322ccad640f403983458a4262c701fa193f810a133",
            "9b6550bbb220f00e8173aafbac411cd57c7c0803a841e2be2c722c5490c8790c",
            "c7ab6f932c7ce63591d9cad1824baea7327aa88a03895d1f0341904c0376e431",
            "0c245e36059dd80695052c58719500da7f3493148f3dca93d20ce916d925bce5",
            "1db5eba87bc95304ae41e69356dd05f9ab7362b07da755daa804a25083e5efb3",
            "a6952fa3ef17181b2d68e739fa17b4dbc3af5c2a36fd6c071cd9fe4ca4a8751e",
            "e47eb4290cde40b5829c5e0368d505975889320efd79924a5c0aa34356e2fc30",
            "be5b0f675c57450bc90c3233a868a16724b909b58e79c62431833fc24c2e8444",
            "2561a6cf58595736a742745d035a7c8831353ff15a08d31a061f2770ad79a193",
            "06c34baa61658289a2e781c6013e587e5c45516d0f41badefebba0c353f41be3");

    private static final String RETIRED = "old-placeholders";

    private final Plugin plugin;
    private final String namespace;

    /** Texture path (relative to the textures/ folder) -> placeholder renderer. */
    private final Map<String, Supplier<BufferedImage>> textures = new LinkedHashMap<>();
    /** Model path -> item definition, for items that declare a placeholder shape. */
    private final Map<String, ItemDef> drawn = new LinkedHashMap<>();

    public PackGenerator(Plugin plugin, String namespace, java.util.Collection<ItemDef> defs) {
        this.plugin = plugin;
        this.namespace = namespace;
        for (ItemDef def : defs) {
            if (def.placeholderShape() == null || def.itemModel() == null
                    || !def.itemModel().getNamespace().equals(namespace)) {
                continue;
            }
            String path = def.itemModel().getKey();
            drawn.put(path, def);
            textures.put("item/" + path + ".png", () -> Placeholders.draw(def.placeholderShape(), def.placeholderColors()));
            if (isRod(def)) {
                textures.put("item/" + path + "_cast.png", () -> Placeholders.draw("rod_cast", def.placeholderColors()));
            }
        }
    }

    private static boolean isRod(ItemDef def) {
        return "rod".equals(def.placeholderShape());
    }

    public File generate() throws IOException {
        Path input = seedInputTextures();
        retireSeededPlaceholders(input);

        Path root = plugin.getDataFolder().toPath().resolve("resourcepack");
        deleteRecursively(root);
        Path assets = root.resolve("assets").resolve(namespace);
        Files.createDirectories(assets);

        writeMcMeta(root);
        for (Map.Entry<String, ItemDef> entry : drawn.entrySet()) {
            String path = entry.getKey();
            if (isRod(entry.getValue())) {
                writeRod(assets, path);
                continue;
            }
            write(assets.resolve("items/" + path + ".json"), """
                    { "model": { "type": "minecraft:model", "model": "%s:item/%s" } }
                    """.formatted(namespace, path));
            write(assets.resolve("models/item/" + path + ".json"), """
                    { "parent": "minecraft:item/generated", "textures": { "layer0": "%s:item/%s" } }
                    """.formatted(namespace, path));
        }
        for (String mineral : OreBlocks.MINERALS) {
            String id = "enderstone_" + mineral + "_ore";
            write(assets.resolve("items/" + id + ".json"),
                    "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"" + namespace + ":block/" + id + "\"}}");
            // models/block/<id>.json comes bundled: vanilla end stone with the vanilla ore's veins.
        }
        writeEquipmentDefinition(assets);

        // Copy every drop-in texture into the pack; the bundled art fills in what is not there.
        Path packTextures = assets.resolve("textures");
        retireOldPlaceholders(input);
        try (Stream<Path> files = Files.walk(input)) {
            for (Path source : (Iterable<Path>) files.filter(Files::isRegularFile)
                    .filter(f -> f.toString().endsWith(".png"))
                    .filter(f -> !input.relativize(f).startsWith(RETIRED))::iterator) {
                Path target = packTextures.resolve(input.relativize(source).toString().replace('\\', '/'));
                Files.createDirectories(target.getParent());
                Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }

        copyBundled(root);

        File zip = new File(plugin.getDataFolder(), "UcucraftItems-Pack.zip");
        zip(root, zip.toPath());
        return zip;
    }

    /**
     * A rod swaps to its cast sprite while the line is out, as the vanilla one does: the game draws the
     * line and float itself then, so the sprite must not show its own.
     */
    private void writeRod(Path assets, String path) throws IOException {
        write(assets.resolve("items/" + path + ".json"), """
                { "model": { "type": "minecraft:condition", "property": "minecraft:fishing_rod/cast",
                  "on_false": { "type": "minecraft:model", "model": "%1$s:item/%2$s" },
                  "on_true": { "type": "minecraft:model", "model": "%1$s:item/%2$s_cast" } } }
                """.formatted(namespace, path));
        for (String model : List.of(path, path + "_cast")) {
            write(assets.resolve("models/item/" + model + ".json"), """
                    { "parent": "minecraft:item/handheld_rod", "textures": { "layer0": "%s:item/%s" } }
                    """.formatted(namespace, model));
        }
    }

    /** Paths in pack/files.txt, the art bundled in the jar. */
    private java.util.Set<String> bundled;

    private java.util.Set<String> bundled() throws IOException {
        if (bundled == null) {
            try (var in = plugin.getResource("pack/files.txt")) {
                bundled = in == null ? java.util.Set.of() : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                        .map(String::trim).filter(l -> !l.isEmpty()).collect(java.util.stream.Collectors.toUnmodifiableSet());
            }
        }
        return bundled;
    }

    /** Whether the jar bundles art for a texture path relative to textures/ (item/fish/sprat.png ...). */
    private boolean hasBundledArt(String texture) throws IOException {
        return bundled().contains("assets/ucucraft/textures/" + texture);
    }

    /**
     * Models drawn with the mob art kit (art/items.py in ucucraft-mobs): hats, tools, clothes and their
     * equipment layers. Listed in pack/files.txt; JSON is rewritten to the configured namespace.
     */
    private void copyBundled(Path root) throws IOException {
        List<String> files;
        try (var in = plugin.getResource("pack/files.txt")) {
            if (in == null) return;
            files = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::trim).filter(l -> !l.isEmpty()).toList();
        }
        for (String file : files) {
            try (var in = plugin.getResource("pack/" + file)) {
                if (in == null) {
                    plugin.getLogger().warning("Bundled pack file missing: " + file);
                    continue;
                }
                byte[] data = in.readAllBytes();
                String target = file.replace("assets/ucucraft/", "assets/" + namespace + "/");
                if (file.endsWith(".json") && !"ucucraft".equals(namespace)) {
                    data = new String(data, StandardCharsets.UTF_8).replace("\"ucucraft:", "\"" + namespace + ":")
                            .getBytes(StandardCharsets.UTF_8);
                }
                Path path = root.resolve(target);
                // A drop-in texture of the same path wins over the drawn one.
                if (Files.exists(path)) continue;
                Files.createDirectories(path.getParent());
                Files.write(path, data);
            }
        }
    }

    /** Ensures the drop-in textures/ folder exists and has a file for every id. */
    private Path seedInputTextures() throws IOException {
        Path input = plugin.getDataFolder().toPath().resolve("textures");
        Files.createDirectories(input);
        Path readme = input.resolve("README.txt");
        if (!Files.exists(readme)) {
            Files.writeString(readme, """
                    Drop your own PNG textures in here, at the path the pack uses under
                    assets/ucucraft/textures/ (item/<id>.png ...), then run /items pack again. A file
                    here replaces the art bundled in the plugin; item icons are 16x16.
                    Rose gold, the blacksmith hammer, the shimmer bucket and the Enderstone ores are
                    built on the game's own iron, pickaxe, bucket and ore textures instead, so they
                    follow the player's resource packs and take no file from here.
                    Placeholders replaced by bundled art are moved to old-placeholders/.
                    """, StandardCharsets.UTF_8);
        }
        for (Map.Entry<String, Supplier<BufferedImage>> entry : textures.entrySet()) {
            Path file = input.resolve(entry.getKey());
            if (!Files.exists(file) && !hasBundledArt(entry.getKey())) {
                Files.createDirectories(file.getParent());
                ImageIO.write(entry.getValue().get(), "png", file.toFile());
            }
        }
        return input;
    }

    /** Moves placeholders seeded by earlier versions out of the way of the bundled art. */
    private void retireOldPlaceholders(Path input) throws IOException {
        java.util.List<Path> found;
        try (Stream<Path> files = Files.walk(input)) {
            found = files.filter(Files::isRegularFile).filter(f -> !input.relativize(f).startsWith(RETIRED)).toList();
        }
        for (Path file : found) {
            if (!OLD_PLACEHOLDERS.contains(sha256(file))) continue;
            Path target = input.resolve(RETIRED).resolve(input.relativize(file).toString());
            Files.createDirectories(target.getParent());
            Files.move(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Replaced the old placeholder " + input.relativize(file) + " with the bundled art.");
        }
    }

    /**
     * Moves aside the placeholder drawings earlier versions seeded for items that now have bundled art
     * (the fish), recognised by having exactly the pixels the placeholder would draw. A texture anyone
     * painted over stays where it is and keeps winning.
     */
    private void retireSeededPlaceholders(Path input) throws IOException {
        for (Map.Entry<String, Supplier<BufferedImage>> entry : textures.entrySet()) {
            Path file = input.resolve(entry.getKey());
            if (!Files.isRegularFile(file) || !hasBundledArt(entry.getKey())) continue;
            BufferedImage seeded = ImageIO.read(file.toFile());
            if (seeded == null || !samePixels(seeded, entry.getValue().get())) continue;
            Path target = input.resolve(RETIRED).resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            Files.move(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Replaced the placeholder " + entry.getKey() + " with the bundled art.");
        }
    }

    private static boolean samePixels(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int pa = a.getRGB(x, y), pb = b.getRGB(x, y);
                // Fully transparent pixels match whatever colour they carry.
                if (pa != pb && ((pa >>> 24) != 0 || (pb >>> 24) != 0)) return false;
            }
        }
        return true;
    }

    private static String sha256(Path file) throws IOException {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void writeMcMeta(Path root) throws IOException {
        write(root.resolve("pack.mcmeta"), """
                {
                  "pack": {
                    "description": "UcucraftItems custom item textures",
                    "min_format": [104, 0],
                    "max_format": [104, 0]
                  }
                }
                """);
    }

    /** Rose gold armour as worn: vanilla iron armour, tinted rose (ucucraft-mobs art/sprites.py TINT). */
    private static final int ROSE_GOLD_TINT = 0xEDA39A;

    private void writeEquipmentDefinition(Path assets) throws IOException {
        String layer = "[ { \"texture\": \"minecraft:iron\", \"dyeable\": { \"color_when_undyed\": %d } } ]"
                .formatted(ROSE_GOLD_TINT);
        write(assets.resolve("equipment/rose_gold.json"), """
                {
                  "layers": {
                    "humanoid": %s,
                    "humanoid_leggings": %s
                  }
                }
                """.formatted(layer, layer));
    }

    // --- io helpers ----------------------------------------------------------

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : (Iterable<Path>) paths.sorted(java.util.Comparator.reverseOrder())::iterator) {
                Files.delete(path);
            }
        }
    }

    private void zip(Path source, Path target) throws IOException {
        // Sorted entries with a fixed timestamp: identical inputs give an identical zip and hash,
        // so players only download the pack again when its contents change.
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(target.toFile()));
             Stream<Path> paths = Files.walk(source)) {
            for (Path path : (Iterable<Path>) paths.filter(Files::isRegularFile).sorted()::iterator) {
                ZipEntry entry = new ZipEntry(source.relativize(path).toString().replace('\\', '/'));
                entry.setTime(315532800000L); // 1980-01-01, the earliest time a zip can store
                zos.putNextEntry(entry);
                Files.copy(path, zos);
                zos.closeEntry();
            }
        }
    }
}
