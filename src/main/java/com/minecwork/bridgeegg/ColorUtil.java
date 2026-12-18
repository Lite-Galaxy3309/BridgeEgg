package com.minecwork.bridgeegg;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

/**
 * Small helper that turns plain strings into Adventure components with a
 * consistent {@code [BridgeEgg]} prefix.
 */
public final class ColorUtil {

    private static final String PREFIX = "[BridgeEgg] ";

    private ColorUtil() {
    }

    /** {@code [BridgeEgg]} (grey) followed by the message in {@code color}. */
    public static Component prefixed(String message, NamedTextColor color) {
        return Component.text(PREFIX, NamedTextColor.GRAY)
                .append(Component.text(message, color));
    }

    /** The message in {@code color} without a prefix. */
    public static Component plain(String message, NamedTextColor color) {
        return Component.text(message, color);
    }

    /** Sends a prefixed message to a command sender. */
    public static void send(CommandSender sender, String message, NamedTextColor color) {
        sender.sendMessage(prefixed(message, color));
    }

    /** Lore-friendly line: no italic, given colour. */
    public static Component loreLine(String message, NamedTextColor color) {
        return plain(message, color).decoration(TextDecoration.ITALIC, false);
    }
}
