package net.ucucraft.items.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.Map;

/** MiniMessage helpers. Item/message text is authored in MiniMessage format. */
public final class Text {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Text() {
    }

    public static Component parse(String input) {
        return MM.deserialize(input == null ? "" : input)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** An item's shown name as MiniMessage, for a parsed placeholder. */
    public static String plain(org.bukkit.inventory.ItemStack item) {
        return item == null ? "" : MM.serialize(item.effectiveName());
    }

    public static Component parse(String input, Map<String, String> placeholders) {
        TagResolver[] resolvers = placeholders.entrySet().stream()
                .map(e -> Placeholder.parsed(e.getKey(), e.getValue()))
                .toArray(TagResolver[]::new);
        return MM.deserialize(input == null ? "" : input, resolvers)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
