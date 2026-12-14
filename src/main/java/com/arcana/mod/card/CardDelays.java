package com.arcana.mod.card;

// Delays a card adds to the wand that reads it, in ticks. Either may be 0 or negative.
//
// castDelayTicks: added to the cooldown after the cast the card is read in
// rechargeTicks: added to the recharge time of the loop the card is read in, accumulated over
// every cast of that loop
public record CardDelays(int castDelayTicks, int rechargeTicks) {

    //> DEFAULTS
    // A card that adds no delay.

    public static final CardDelays NONE = new CardDelays(0, 0);

    public boolean isNone() {
        return castDelayTicks == 0 && rechargeTicks == 0;
    }
}
