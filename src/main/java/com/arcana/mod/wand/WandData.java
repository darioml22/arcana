package com.arcana.mod.wand;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.registry.ModDataComponents;
import com.arcana.mod.card.Card;
import com.arcana.mod.registry.ModCards;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

// Helpers to read, build and describe wand item stacks.
public final class WandData {

    //> LOADOUT FORMAT
    // How card ids are stored on the wand and typed in commands.

    // Stored in the loadout for an empty slot.
    public static final String EMPTY_SLOT = "";
    // What players type in commands for an empty slot.
    public static final String EMPTY_TOKEN = "empty";
    private static final String CARD_SUFFIX = "_card";

    private WandData() {}


    //> READING
    // Loadout, stats and state of a wand stack, with defaults for missing components.

    public static List<String> getCardIds(ItemStack wand) {
        return wand.getOrDefault(ModDataComponents.SPELLS.get(), List.of());
    }

    // The wand's cards in slot order; empty slots and unknown ids are null.
    public static List<Card> getLoadout(ItemStack wand) {
        List<Card> cards = new ArrayList<>();
        for (String id : getCardIds(wand)) {
            cards.add(cardFromId(id));
        }
        return cards;
    }

    // The card with this item id, or null for an empty slot or an id that is not a card.
    public static @Nullable Card cardFromId(String id) {
        if (id == null || id.isBlank()) return null;
        Identifier key = Identifier.tryParse(id);
        if (key == null) return null;
        return BuiltInRegistries.ITEM.getOptional(key).orElse(null) instanceof Card card ? card : null;
    }

    public static WandStats getStats(ItemStack wand) {
        return wand.getOrDefault(ModDataComponents.WAND_STATS.get(), WandStats.DEFAULT);
    }

    public static WandState getState(ItemStack wand) {
        return wand.getOrDefault(ModDataComponents.WAND_STATE.get(), WandState.DEFAULT);
    }

    // The wand's id, or null if it has never been used.
    public static @Nullable UUID getId(ItemStack wand) {
        return wand.get(ModDataComponents.WAND_ID.get());
    }


    //> UPDATING
    // The only way to change the stats or state of an existing wand, so its live mirror (the
    // payloads in flight) always sees the change.

    // Gives the wand an id if it has none yet, and returns it.
    public static UUID ensureId(ItemStack wand) {
        UUID id = getId(wand);
        if (id == null) {
            id = UUID.randomUUID();
            wand.set(ModDataComponents.WAND_ID.get(), id);
        }
        return id;
    }

    // Stores new stats and state on the wand and pushes them to its live mirror.
    public static void update(ItemStack wand, WandStats stats, WandState state) {
        wand.set(ModDataComponents.WAND_STATS.get(), stats);
        wand.set(ModDataComponents.WAND_STATE.get(), state);
        UUID id = getId(wand);
        if (id != null) {
            WandMirrors.push(id, state, stats);
        }
    }

    // Stores a new state, keeping the stats, and pushes both to the wand's live mirror.
    public static void setState(ItemStack wand, WandState state) {
        update(wand, getStats(wand), state);
    }


    //> BUILDING
    // Creates wand stacks.

    // A new wand with the given loadout and stats, full mana and an optional custom name. It has
    // no id until its first use, so no mirror can need its values yet.
    public static ItemStack createWand(List<String> cardIds, WandStats stats, @Nullable String name) {
        ItemStack wand = new ItemStack(Arcanamod.WAND.get());
        wand.set(ModDataComponents.SPELLS.get(), List.copyOf(cardIds));
        wand.set(ModDataComponents.WAND_STATS.get(), stats);
        wand.set(ModDataComponents.WAND_STATE.get(), WandState.DEFAULT);
        if (name != null) {
            wand.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        }
        return wand;
    }


    //> CARD IDS AND NAMES
    // Conversions between cards, their stored ids and the short names used in commands.

    // Resolves what a player typed into a stored card id. Accepts empty, a short name
    // (fire), an item path (fire_card) or a full id (arcanamod:fire_card).
    public static Optional<String> resolveCardToken(String token) {
        if (token.equalsIgnoreCase(EMPTY_TOKEN)) return Optional.of(EMPTY_SLOT);

        List<String> candidates = token.contains(":")
                ? List.of(token)
                : List.of(Arcanamod.MODID + ":" + token, Arcanamod.MODID + ":" + token + CARD_SUFFIX);
        for (String candidate : candidates) {
            Card card = cardFromId(candidate);
            if (card != null) return Optional.of(idOf(card));
        }
        return Optional.empty();
    }

    // Short names of every registered card, plus empty, for command suggestions.
    public static List<String> cardTokens() {
        List<String> tokens = new ArrayList<>();
        for (DeferredHolder<Item, ? extends Item> holder : ModCards.CARDS.getEntries()) {
            if (holder.get() instanceof Card card) tokens.add(shortName(card));
        }
        tokens.add(EMPTY_TOKEN);
        return tokens;
    }

    // Full item id of a card, as stored in the loadout (e.g. "arcanamod:fire_card").
    public static String idOf(Item card) {
        return BuiltInRegistries.ITEM.getKey(card).toString();
    }

    // Name used in commands: the item path without the "_card" suffix (fire_card -> fire).
    public static String shortName(Card card) {
        String path = BuiltInRegistries.ITEM.getKey(card).getPath();
        return path.endsWith(CARD_SUFFIX) ? path.substring(0, path.length() - CARD_SUFFIX.length()) : path;
    }


    //> DEBUG PRESETS
    // Wands that reproduce the spell examples, shown in the creative tab and given by /arcana presets.

    public static List<ItemStack> presets() {
        String fire = idOf(ModCards.FIRE.get());
        String heavy = idOf(ModCards.HEAVY.get());
        String projectile = idOf(ModCards.PROJECTILE.get());
        String explosion = idOf(ModCards.EXPLOSION.get());
        String skip = idOf(ModCards.SKIP.get());
        String restart = idOf(ModCards.RESTART.get());
        String backwards = idOf(ModCards.BACKWARDS.get());
        String highMana = idOf(ModCards.CAST_IF_HIGH_MANA.get());
        String onFire = idOf(ModCards.CAST_IF_ON_FIRE.get());
        String trigger = idOf(ModCards.TRIGGER.get());

        return List.of(
                // Basic example: Fire and Heavy are stacked and applied to Projectile
                createWand(List.of(fire, heavy, projectile), WandStats.DEFAULT, "Debug Wand: Basic"),
                // Empty slot example: the empty slot is ignored
                createWand(List.of(fire, EMPTY_SLOT, projectile), WandStats.DEFAULT, "Debug Wand: Empty Slot"),
                // Logic example: Restart stacks Heavy while the wand keeps at least half its mana once
                // the block is paid (85, 65), and is skipped when it does not (45): Projectile fires
                // with three Heavy
                createWand(List.of(heavy, highMana, restart, fire, projectile),
                        WandStats.DEFAULT, "Debug Wand: Logic"),
                // Skip / Backwards: casts Projectile, then Projectile again reading backwards, then Explosion
                createWand(List.of(skip, explosion, heavy, projectile, backwards),
                        WandStats.DEFAULT, "Debug Wand: Backwards"),
                // Explosion only while burning, a plain projectile otherwise
                createWand(List.of(onFire, explosion, projectile), WandStats.DEFAULT, "Debug Wand: On Fire"),
                // Infinite loop: hits the execution limit (or runs out of mana) and fails
                createWand(List.of(heavy, restart), WandStats.DEFAULT, "Debug Wand: Failure"),
                // Nested triggers: the projectile casts a projectile when it expires, and that one an
                // explosion. Everything is paid in the cast: 10+5 for the first block, 10+5+25 for the payloads
                createWand(List.of(trigger, projectile, trigger, projectile, explosion),
                        WandStats.DEFAULT, "Debug Wand: Trigger")
        );
    }
}
