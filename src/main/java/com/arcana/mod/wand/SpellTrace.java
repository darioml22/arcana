package com.arcana.mod.wand;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

// Debug toggle: players in this set get a step-by-step trace of the engine in chat each time
// they use a wand, and each time one of their payloads is cast. Toggled with /arcana trace; not
// persisted across restarts.
public final class SpellTrace {

    //> TRACING PLAYERS
    // Thread-safe set of player ids with the trace enabled.

    private static final Set<UUID> TRACING = ConcurrentHashMap.newKeySet();

    private SpellTrace() {}

    public static boolean isTracing(UUID player) {
        return TRACING.contains(player);
    }

    // Returns the new state
    public static boolean toggle(UUID player) {
        if (TRACING.remove(player)) return false;
        TRACING.add(player);
        return true;
    }


    //> SENDING
    // How a trace is shown in chat.

    // Sends a title line and the trace lines to the player, only if it has the trace enabled.
    public static void sendIfTracing(ServerPlayer player, String title, List<String> lines) {
        if (!isTracing(player.getUUID())) return;

        player.sendSystemMessage(Component.literal("--- " + title + " ---").withStyle(ChatFormatting.GOLD));
        for (String line : lines) {
            player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }
}
