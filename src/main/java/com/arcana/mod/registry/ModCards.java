package com.arcana.mod.registry;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.card.Card;
import com.arcana.mod.card.EffectCard;
import com.arcana.mod.card.LogicCard;
import com.arcana.mod.card.ModCard;
import com.arcana.mod.card.SpellStat;
import com.arcana.mod.card.SpellTag;
import com.arcana.mod.card.StatChange;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileStats;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registers every card. Each card is a single declaration: its metadata (name, description,
// texture index, mana cost) plus its behaviour as a lambda, so adding a card never needs a new class.
public final class ModCards {

    //> REGISTER
    // Cards have their own item register, so they can be listed apart from other items.

    public static final DeferredRegister.Items CARDS = DeferredRegister.createItems(Arcanamod.MODID);

    // Max cards of one type per inventory slot.
    private static final int CARD_STACK_SIZE = 16;

    private ModCards() {}


    //> EFFECT CARDS
    // Cards that act on the world, always through ctx.world(). Each declares the stats its
    // modifiers may change and the tags they may give it.

    public static final DeferredItem<EffectCard> PROJECTILE = CARDS.registerItem(
        "projectile_card",
        props -> new EffectCard(props, "Projectile", "Launches a projectile", 0, 5F,
                "Deals damage on impact",
                Set.of(SpellStat.DAMAGE, SpellStat.SPEED, SpellStat.FIRE_SECONDS, SpellStat.GRAVITY, SpellStat.LIFETIME),
                Set.of(SpellTag.TRIGGER),
                (ctx, mods) -> {
                    ProjectileStats stats = ProjectileStats.from(mods);
                    if (mods.hasTag(SpellTag.TRIGGER)) {
                        // Launched once the next block is captured, carrying it as its payload
                        ctx.capturePayload((world, payload) -> world.launchProjectile(stats, payload));
                    } else {
                        ctx.world().launchProjectile(stats, Optional.empty());
                    }
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> EXPLOSION = CARDS.registerItem(
        "explosion_card",
        props -> new EffectCard(props, "Explosion", "Creates an explosion", 1, 25F,
                "Explodes at the caster's position, also hitting the caster",
                Set.of(SpellStat.RADIUS, SpellStat.FIRE_SECONDS),
                Set.of(),
                (ctx, mods) -> ctx.world().explode(ExplosionStats.from(mods))),
        p -> p.stacksTo(CARD_STACK_SIZE));


    //> MODIFIER CARDS
    // Cards that change the stats of the next effect or give it a tag.

    public static final DeferredItem<ModCard> FIRE = CARDS.registerItem(
            "fire_card",
            props -> new ModCard(props, "Fire", "Sets the target on fire", 2, 10F,
                    List.of(StatChange.add(SpellStat.FIRE_SECONDS, 5F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HEAVY = CARDS.registerItem(
            "heavy_card",
            props -> new ModCard(props, "Heavy", "Slower but harder hitting", 3, 15F,
                    List.of(StatChange.multiply(SpellStat.SPEED, 0.5F),
                            StatChange.multiply(SpellStat.DAMAGE, 2.0F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> TRIGGER = CARDS.registerItem(
            "trigger_card",
            props -> new ModCard(props, "Trigger", "The projectile casts the next spell block when it expires", 9, 10F,
                    List.of(), Set.of(SpellTag.TRIGGER)),
            p -> p.stacksTo(CARD_STACK_SIZE));


    //> LOGIC CARDS
    // Cards that change how the wand reads its cards, through the ExecutionContext API.

    // Share of the wand's max mana the pending cost must reach for Cast if high cost. Its card
    // description states it as a percentage, so both must be changed together.
    private static final float HIGH_COST_THRESHOLD = 0.5F;

    public static final DeferredItem<LogicCard> SKIP = CARDS.registerItem(
            "skip_card",
            props -> new LogicCard(props, "Skip", "The wand skips the next card", 4, 0F,
                    ctx -> {
                        ctx.skipNextCard();
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> RESTART = CARDS.registerItem(
            "restart_card",
            props -> new LogicCard(props, "Restart", "The wand continues reading from the first slot", 5, 5F,
                    ctx -> {
                        ctx.trace("  -> focus back to slot 0");
                        ctx.restart();
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> BACKWARDS = CARDS.registerItem(
            "backwards_card",
            props -> new LogicCard(props, "Backwards",
                    "The wand continues reading in the opposite direction, ending the loop at the other side", 6, 5F,
                    ctx -> {
                        boolean reversed = ctx.reverseExecution();
                        ctx.trace("  -> now reading " + (reversed ? "backwards" : "forwards"));
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> CAST_IF_HIGH_COST = CARDS.registerItem(
            "cast_if_high_cost_card",
            props -> new LogicCard(props, "Cast if high cost",
                    "The next card is only cast if the current mana cost is at least 50% of the wand's total mana", 7, 0F,
                    ctx -> skipUnless(ctx, ctx.getPendingManaCost() >= ctx.getMaxMana() * HIGH_COST_THRESHOLD)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> CAST_IF_ON_FIRE = CARDS.registerItem(
            "cast_if_on_fire_card",
            props -> new LogicCard(props, "Cast if on fire",
                    "The next card is only cast if the caster is on fire", 8, 0F,
                    ctx -> skipUnless(ctx, ctx.world().isCasterOnFire())),
            p -> p.stacksTo(CARD_STACK_SIZE));

    // Shared behaviour of the "Cast if ..." cards: skip the next card when the condition is false.
    private static boolean skipUnless(ExecutionContext ctx, boolean condition) {
        ctx.trace("  -> condition is " + condition);
        if (!condition) {
            ctx.skipNextCard();
        }
        return true;
    }


    //> QUERIES
    // Access to the registered cards as a list.

    // Every registered card, in registration order.
    public static List<Card> all() {
        return CARDS.getEntries().stream()
                .map(h -> h.get())
                .filter(i -> i instanceof Card)
                .map(i -> (Card) i)
                .toList();
    }
}
