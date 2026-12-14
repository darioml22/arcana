package com.arcana.mod.wand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.SharedConstants;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

// Execution state persisted on the wand between casts: where the focus is, the reading
// direction, the mana and the recharge accumulated over the current loop. Mana regenerates
// lazily: it is stored together with the game tick it was last updated, and manaAt() computes the
// current value.
//
// mana: stored mana, or FULL for a wand that has never been used
// lastUpdateTick: game time at which mana was stored
// loopRechargeTicks: recharge the cards of the current loop added so far, reset when the loop ends
public record WandState(int focus, boolean reversed, float mana, long lastUpdateTick, int loopRechargeTicks) {

    //> DEFAULTS
    // State of a new wand: focus on slot 0, reading forwards, full mana, no recharge accumulated.

    public static final float FULL = -1F;
    public static final WandState DEFAULT = new WandState(0, false, FULL, 0L, 0);


    //> SERIALISATION
    // Codec for saving with the item, StreamCodec for syncing to the client. The accumulated
    // recharge is optional in the codec, so wands saved before it existed still load.

    public static final Codec<WandState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("focus").forGetter(WandState::focus),
            Codec.BOOL.fieldOf("reversed").forGetter(WandState::reversed),
            Codec.FLOAT.fieldOf("mana").forGetter(WandState::mana),
            Codec.LONG.fieldOf("last_update_tick").forGetter(WandState::lastUpdateTick),
            Codec.INT.optionalFieldOf("loop_recharge_ticks", 0).forGetter(WandState::loopRechargeTicks)
    ).apply(i, WandState::new));

    public static final StreamCodec<ByteBuf, WandState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WandState::focus,
            ByteBufCodecs.BOOL, WandState::reversed,
            ByteBufCodecs.FLOAT, WandState::mana,
            ByteBufCodecs.VAR_LONG, WandState::lastUpdateTick,
            ByteBufCodecs.VAR_INT, WandState::loopRechargeTicks,
            WandState::new);


    //> LAZY MANA
    // Mana is computed when needed instead of being updated every tick.

    // Current mana, including what regenerated since the last update.
    public float manaAt(long gameTime, WandStats stats) {
        if (mana < 0F) {
            return stats.maxMana();
        }
        long elapsedTicks = Math.max(0L, gameTime - lastUpdateTick);
        return Math.min(stats.maxMana(), mana + stats.manaRegen() * elapsedTicks / SharedConstants.TICKS_PER_SECOND);
    }
}
