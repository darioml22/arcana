package com.arcana.mod.registry;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.arcana.mod.Arcanamod;
import com.arcana.mod.card.Card;
import com.arcana.mod.card.CardDelays;
import com.arcana.mod.card.EffectCard;
import com.arcana.mod.card.LogicCard;
import com.arcana.mod.card.ModCard;
import com.arcana.mod.card.SpellModifier;
import com.arcana.mod.card.SpellStat;
import com.arcana.mod.card.SpellTag;
import com.arcana.mod.card.StatChange;
import com.arcana.mod.engine.ExecutionContext;
import com.arcana.mod.engine.SpellPayload;
import com.arcana.mod.effectstats.BlockStats;
import com.arcana.mod.effectstats.ExplosionStats;
import com.arcana.mod.effectstats.ProjectileKind;
import com.arcana.mod.effectstats.ProjectileStats;
import com.arcana.mod.effectstats.SummonStats;
import com.arcana.mod.interaction.SpellWorld;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registers every card. Each card is a single declaration: its metadata (name, description,
// texture index, mana cost, delays) plus its behaviour as a lambda, so adding a card never needs a new class.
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

    // Tags of the potion effects, supported by every effect that hits entities.
    private static final Set<SpellTag> POTION_TAGS =
            Set.of(SpellTag.POISON, SpellTag.SLOWNESS, SpellTag.BLINDNESS, SpellTag.REGENERATION);

    // Tags every projectile effect supports: Trigger, the trajectory tags and the potion tags.
    private static final Set<SpellTag> PROJECTILE_TAGS = Stream.concat(Stream.of(SpellTag.TRIGGER,
            SpellTag.HOMING_UNDEAD, SpellTag.HOMING_PLAYERS, SpellTag.HOMING_CASTER, SpellTag.HOMING_ANIMALS,
            SpellTag.HOMING_ALL, SpellTag.HOMING_ARMOR_STANDS, SpellTag.WAVE, SpellTag.BOOMERANG, SpellTag.ORBIT),
            POTION_TAGS.stream()).collect(Collectors.toUnmodifiableSet());

    public static final DeferredItem<EffectCard> PROJECTILE = CARDS.registerItem(
        "projectile_card",
        props -> new EffectCard(props, "Projectile", "Launches a projectile", 0, 5F, CardDelays.NONE,
                "Deals damage on impact",
                Set.of(SpellStat.DAMAGE, SpellStat.SPEED, SpellStat.FIRE_SECONDS, SpellStat.GRAVITY, SpellStat.LIFETIME,
                        SpellStat.RANGE),
                PROJECTILE_TAGS,
                (ctx, mods) -> launchProjectiles(ctx, mods, ProjectileKind.SPELL, ProjectileStats.PROJECTILE_BASE, 1)),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> SHOTGUN = CARDS.registerItem(
        "shotgun_card",
        props -> new EffectCard(props, "Shotgun", "Launches 3 short-lived pellets in a spread", 14, 15F,
                new CardDelays(5, 0),
                "With Trigger, the wand pays the next spell block once per pellet, and each pellet carries it",
                Set.of(SpellStat.DAMAGE, SpellStat.SPEED, SpellStat.FIRE_SECONDS, SpellStat.GRAVITY, SpellStat.LIFETIME,
                        SpellStat.SPREAD, SpellStat.RANGE),
                PROJECTILE_TAGS,
                (ctx, mods) -> launchProjectiles(ctx, mods, ProjectileKind.PELLET, ProjectileStats.PELLET_BASE, 3)),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> MISSILE = CARDS.registerItem(
        "missile_card",
        props -> new EffectCard(props, "Missile", "Launches a missile that accelerates forwards", 15, 20F,
                new CardDelays(10, 0),
                "Starts slow and speeds up to a high top speed, barely falling",
                Set.of(SpellStat.DAMAGE, SpellStat.SPEED, SpellStat.FIRE_SECONDS, SpellStat.GRAVITY, SpellStat.LIFETIME,
                        SpellStat.ACCELERATION, SpellStat.RANGE),
                PROJECTILE_TAGS,
                (ctx, mods) -> launchProjectiles(ctx, mods, ProjectileKind.MISSILE, ProjectileStats.MISSILE_BASE, 1)),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> EXPLOSION = CARDS.registerItem(
        "explosion_card",
        props -> new EffectCard(props, "Explosion", "Creates an explosion", 1, 25F, CardDelays.NONE,
                "Explodes at the caster's position, also hitting the caster",
                Set.of(SpellStat.RADIUS, SpellStat.FIRE_SECONDS, SpellStat.DAMAGE, SpellStat.RANGE),
                POTION_TAGS,
                (ctx, mods) -> {
                    ctx.world().explode(ExplosionStats.from(mods));
                    return true;
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    // Acts on the wand, not on the world: the mana arrives when the cast finishes, or goes to the
    // budget of the payload being captured.
    public static final DeferredItem<EffectCard> ABSORB_MANA = CARDS.registerItem(
        "absorb_mana_card",
        props -> new EffectCard(props, "Absorb mana", "Adds 25 mana to the wand when the cast finishes", 13, 0F,
                new CardDelays(20, 0),
                "Inside a Trigger payload, the mana goes to the payload's budget",
                Set.of(),
                Set.of(),
                (ctx, mods) -> {
                    ctx.absorbMana(25F);
                    return true;
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> PLACE_COBBLESTONE = CARDS.registerItem(
        "place_cobblestone_card",
        props -> new EffectCard(props, "Place cobblestone", "Places a cobblestone block", 32, 10F, CardDelays.NONE,
                "At the caster's feet, filling the block even if a creature is inside it",
                Set.of(SpellStat.RANGE),
                Set.of(),
                (ctx, mods) -> {
                    ctx.world().placeBlock(BlockStats.from(mods));
                    return true;
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<EffectCard> BREAK_BLOCK = CARDS.registerItem(
        "break_block_card",
        props -> new EffectCard(props, "Break block", "Breaks a block, dropping its items", 33, 15F, CardDelays.NONE,
                "At the caster's feet, or the block a Trigger spell hit. Not air, liquids nor unbreakable blocks",
                Set.of(SpellStat.RANGE),
                Set.of(),
                (ctx, mods) -> {
                    ctx.world().breakBlock(BlockStats.from(mods));
                    return true;
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    // Fails on purpose: the wand fails as with any failure (mana to 0, recharge), and a payload
    // stops there. While its block is captured as a payload it is only read and paid, so it fails
    // when the payload is cast, not when it is captured.
    public static final DeferredItem<EffectCard> FAILURE = CARDS.registerItem(
        "failure_card",
        props -> new EffectCard(props, "Failure", "Makes the wand fail", 34, 0F, CardDelays.NONE,
                "The wand loses its mana and recharges, as with any failure",
                Set.of(),
                Set.of(),
                (ctx, mods) -> ctx.isCapturing()),
        p -> p.stacksTo(CARD_STACK_SIZE));

    // Captures the next block like Trigger, but the wand does not pay for it: the turret pays it from
    // its own mana on every cast. That mana starts as what the wand has left when Summon is read.
    public static final DeferredItem<EffectCard> SUMMON = CARDS.registerItem(
        "summon_card",
        props -> new EffectCard(props, "Summon", "Summons a turret that casts the next spell block", 35, 30F, CardDelays.NONE,
                "Lives " + Math.round(SummonStats.LIFETIME_SECONDS) + " s or until its wand fails, with a copy of the wand"
                        + " and its mana. The wand pays only Summon and is locked while the turret lives",
                Set.of(SpellStat.RANGE),
                Set.of(),
                (ctx, mods) -> {
                    SummonStats stats = SummonStats.from(mods);
                    float mana = ctx.getWandManaLeft();
                    ctx.capturePayloadUnpaid((world, payload) ->
                            payload.ifPresent(p -> world.summonTurret(stats, p, mana)));
                    return true;
                }),
        p -> p.stacksTo(CARD_STACK_SIZE));

    // Shared behaviour of the projectile effects: launches the given number of projectiles of one
    // kind, with the stats resolved on top of that effect's base. With Trigger they are launched
    // once the next block is captured, paid once per projectile, and each one carries it.
    private static boolean launchProjectiles(ExecutionContext ctx, SpellModifier mods, ProjectileKind kind,
                                             ProjectileStats base, int count) {
        ProjectileStats stats = ProjectileStats.from(mods, base);
        if (mods.hasTag(SpellTag.TRIGGER)) {
            ctx.capturePayload(count, (world, payload) -> launchAll(world, kind, stats, payload, count));
        } else {
            launchAll(ctx.world(), kind, stats, Optional.empty(), count);
        }
        return true;
    }

    private static void launchAll(SpellWorld world, ProjectileKind kind, ProjectileStats stats,
                                  Optional<SpellPayload> payload, int count) {
        for (int i = 0; i < count; i++) {
            world.launchProjectile(kind, stats, payload);
        }
    }


    //> MODIFIER CARDS
    // Cards that change the stats of the next effect or give it a tag.

    public static final DeferredItem<ModCard> FIRE = CARDS.registerItem(
            "fire_card",
            props -> new ModCard(props, "Fire", "Sets the target on fire", 2, 10F, CardDelays.NONE,
                    List.of(StatChange.add(SpellStat.FIRE_SECONDS, 5F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HEAVY = CARDS.registerItem(
            "heavy_card",
            props -> new ModCard(props, "Heavy", "Slower but harder hitting", 3, 15F, CardDelays.NONE,
                    List.of(StatChange.multiply(SpellStat.SPEED, 0.5F),
                            StatChange.multiply(SpellStat.DAMAGE, 2.0F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> TRIGGER = CARDS.registerItem(
            "trigger_card",
            props -> new ModCard(props, "Trigger", "The projectile casts the next spell block when it expires", 9, 10F, CardDelays.NONE,
                    List.of(), Set.of(SpellTag.TRIGGER)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> NARROW_SHOT = CARDS.registerItem(
            "narrow_shot_card",
            props -> new ModCard(props, "Narrow shot", "Halves the spread of the next volley", 16, 5F, CardDelays.NONE,
                    List.of(StatChange.multiply(SpellStat.SPREAD, 0.5F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_UNDEAD = CARDS.registerItem(
            "homing_undead_card",
            props -> new ModCard(props, "Homing (undead)", "The projectile turns towards undead", 17, 10F, CardDelays.NONE,
                    List.of(), Set.of(SpellTag.HOMING_UNDEAD)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_PLAYERS = CARDS.registerItem(
            "homing_players_card",
            props -> new ModCard(props, "Homing (players)", "The projectile turns towards players other than you", 18, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.HOMING_PLAYERS)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_CASTER = CARDS.registerItem(
            "homing_caster_card",
            props -> new ModCard(props, "Homing (caster)", "The projectile turns towards its caster", 19, 10F, CardDelays.NONE,
                    List.of(), Set.of(SpellTag.HOMING_CASTER)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_ANIMALS = CARDS.registerItem(
            "homing_animals_card",
            props -> new ModCard(props, "Homing (animals)", "The projectile turns towards animals", 20, 10F, CardDelays.NONE,
                    List.of(), Set.of(SpellTag.HOMING_ANIMALS)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_ALL = CARDS.registerItem(
            "homing_all_card",
            props -> new ModCard(props, "Homing (all)", "The projectile turns towards any creature other than you", 21, 15F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.HOMING_ALL)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HOMING_ARMOR_STANDS = CARDS.registerItem(
            "homing_armor_stands_card",
            props -> new ModCard(props, "Homing (armor stands)", "The projectile turns towards armor stands", 22, 5F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.HOMING_ARMOR_STANDS)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> WAVE = CARDS.registerItem(
            "wave_card",
            props -> new ModCard(props, "Wave", "The projectile sways from side to side", 23, 5F, CardDelays.NONE,
                    List.of(), Set.of(SpellTag.WAVE)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> BOOMERANG = CARDS.registerItem(
            "boomerang_card",
            props -> new ModCard(props, "Boomerang", "After 3 seconds, the projectile turns back towards its caster", 24, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.BOOMERANG)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> ORBIT = CARDS.registerItem(
            "orbit_card",
            props -> new ModCard(props, "Orbit", "The projectile circles its caster for 10 seconds, then flies off", 25, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.ORBIT)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> POISON = CARDS.registerItem(
            "poison_card",
            props -> new ModCard(props, "Poison", "Poisons what the effect hits for 5 seconds, one level per copy", 26, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.POISON)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> SLOWNESS = CARDS.registerItem(
            "slowness_card",
            props -> new ModCard(props, "Slowness", "Slows what the effect hits for 5 seconds, one level per copy", 27, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.SLOWNESS)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> BLINDNESS = CARDS.registerItem(
            "blindness_card",
            props -> new ModCard(props, "Blindness", "Blinds what the effect hits for 5 seconds", 28, 10F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.BLINDNESS)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> REGENERATION = CARDS.registerItem(
            "regeneration_card",
            props -> new ModCard(props, "Regeneration", "Heals what the effect hits for 5 seconds, one level per copy", 29, 15F,
                    CardDelays.NONE, List.of(), Set.of(SpellTag.REGENERATION)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> HARMLESS = CARDS.registerItem(
            "harmless_card",
            props -> new ModCard(props, "Harmless", "The next effect deals no damage", 30, 5F, CardDelays.NONE,
                    List.of(StatChange.set(SpellStat.DAMAGE, 0F))),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<ModCard> REACH = CARDS.registerItem(
            "reach_card",
            props -> new ModCard(props, "Reach", "The next effect happens 1 block further ahead, even through walls", 31, 5F,
                    CardDelays.NONE, List.of(StatChange.add(SpellStat.RANGE, 1F))),
            p -> p.stacksTo(CARD_STACK_SIZE));


    //> LOGIC CARDS
    // Cards that change how the wand reads its cards, through the ExecutionContext API.

    // Share of the wand's max mana that must be left, once the current spell block is paid, for
    // Cast if high mana. Its card description states it as a percentage, so both must be changed
    // together.
    private static final float HIGH_MANA_THRESHOLD = 0.5F;

    public static final DeferredItem<LogicCard> SKIP = CARDS.registerItem(
            "skip_card",
            props -> new LogicCard(props, "Skip", "The wand skips the next card", 4, 0F, CardDelays.NONE,
                    ctx -> {
                        ctx.skipNextCard();
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> RESTART = CARDS.registerItem(
            "restart_card",
            props -> new LogicCard(props, "Restart", "The wand continues reading from the first slot", 5, 5F, CardDelays.NONE,
                    ctx -> {
                        ctx.trace("  -> focus back to slot 0");
                        ctx.restart();
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> BACKWARDS = CARDS.registerItem(
            "backwards_card",
            props -> new LogicCard(props, "Backwards",
                    "The wand continues reading in the opposite direction, ending the loop at the other side", 6, 5F, CardDelays.NONE,
                    ctx -> {
                        boolean reversed = ctx.reverseExecution();
                        ctx.trace("  -> now reading " + (reversed ? "backwards" : "forwards"));
                        return true;
                    }),
            p -> p.stacksTo(CARD_STACK_SIZE));

    // Reads the wand, not the caster: in a payload it looks at the real wand (see getWandManaLeft).
    public static final DeferredItem<LogicCard> CAST_IF_HIGH_MANA = CARDS.registerItem(
            "cast_if_high_mana_card",
            props -> new LogicCard(props, "Cast if high mana",
                    "The next card is only cast if the wand keeps at least 50% of its max mana after paying the current spell block", 7, 0F, CardDelays.NONE,
                    ctx -> skipUnless(ctx, ctx.getWandManaLeft() >= ctx.getMaxMana() * HIGH_MANA_THRESHOLD)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> CAST_IF_ON_FIRE = CARDS.registerItem(
            "cast_if_on_fire_card",
            props -> new LogicCard(props, "Cast if on fire",
                    "The next card is only cast if the caster is on fire", 8, 0F, CardDelays.NONE,
                    ctx -> skipUnless(ctx, ctx.world().isCasterOnFire())),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> DOUBLE_CAST = CARDS.registerItem(
            "double_cast_card",
            props -> new LogicCard(props, "Double cast", "One more effect fires in this use of the wand", 10, 5F,
                    new CardDelays(3, 10),
                    ctx -> addEffects(ctx, 1)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> TRIPLE_CAST = CARDS.registerItem(
            "triple_cast_card",
            props -> new LogicCard(props, "Triple cast", "Two more effects fire in this use of the wand", 11, 10F,
                    new CardDelays(6, 20),
                    ctx -> addEffects(ctx, 2)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    public static final DeferredItem<LogicCard> QUAD_CAST = CARDS.registerItem(
            "quad_cast_card",
            props -> new LogicCard(props, "Quad cast", "Three more effects fire in this use of the wand", 12, 15F,
                    new CardDelays(10, 30),
                    ctx -> addEffects(ctx, 3)),
            p -> p.stacksTo(CARD_STACK_SIZE));

    // Shared behaviour of the "Cast if ..." cards: skip the next card when the condition is false.
    private static boolean skipUnless(ExecutionContext ctx, boolean condition) {
        ctx.trace("  -> condition is " + condition);
        if (!condition) {
            ctx.skipNextCard();
        }
        return true;
    }

    // Shared behaviour of the multi-cast cards: more effects may fire before the cast ends. Credits
    // left when the wand ends are lost.
    private static boolean addEffects(ExecutionContext ctx, int effects) {
        ctx.addEffectCredits(effects);
        ctx.trace("  -> " + effects + " more effect(s) this cast, " + ctx.getEffectCredits() + " left");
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
