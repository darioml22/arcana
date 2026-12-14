package com.arcana.mod.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import com.arcana.mod.card.Card;
import com.arcana.mod.interaction.SpellWorld;

// A spell block captured during a cast to be cast later, when a spell with the Trigger tag expires.
// It is a mirror of the wand: its cards, where the block starts, its max mana and, as its mana,
// the budget the cast already paid for the block. Casting it later is a normal cast of that
// mirror, so it follows the same rules as any wand. Wand cards read the real wand through the
// WandMirror, wherever the wand is by then.
public record SpellPayload(List<Card> slots, int focus, boolean reversed, float maxMana, float budget,
                           WandMirror wand) {

    //> CREATION
    // The slots are copied so later changes to the wand do not reach the payload. Empty slots are
    // null, which List.copyOf would reject.

    public SpellPayload {
        slots = Collections.unmodifiableList(new ArrayList<>(slots));
        Objects.requireNonNull(wand);
    }


    //> CASTING
    // Context for casting the payload from wherever the spell expired.

    // A context reading the mirror from the start of the block, with the budget as its mana, the
    // given world as its caster's side and the real wand's mana at the given game time for wand
    // cards. Cast it with SpellEngine.cast.
    public ExecutionContext createContext(SpellWorld world, long gameTime) {
        return new ExecutionContext(slots, world, wand, maxMana, budget, focus, reversed, wand.manaAt(gameTime));
    }
}
