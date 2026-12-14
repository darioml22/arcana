package com.arcana.mod.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.arcana.mod.card.Card;
import com.arcana.mod.card.CardDelays;
import com.arcana.mod.card.ModCard;
import com.arcana.mod.interaction.SpellWorld;

// Holds all runtime state for one spell evaluation: the cards being read, the focus (instruction
// pointer) and reading direction, mana, the modifier stack and the world the spell acts on.
//
// Focus, direction and mana are meant to be persisted on the wand between casts (see
// WandState), and so is the recharge accumulated over the loop; the modifier stack, pending cost
// and cast delay only live for one cast.
//
// The focus may temporarily sit outside [0, slotCount): that means the reading head ran
// off one end of the wand, which the engine treats as the end of the loop.
//
// The public methods are what cards may use. The lifecycle methods are package-private so that
// only SpellEngine can start, end or fail a cast, or open and close a payload capture.
public class ExecutionContext {

    //> STATE
    // Values given by the wand (slots, world, mirror, mana and position) and per-cast values that
    // beginCast() resets.

    public static final int DEFAULT_EFFECT_CREDITS = 1;

    private final List<Card> slots; // null entries are empty slots
    private final SpellWorld baseWorld;
    private SpellWorld world; // baseWorld, or a SilentSpellWorld while a payload is captured
    private final WandMirror wand; // handed to every payload captured, to read the real wand later
    private final float maxMana;
    private final boolean payloadCast;
    private final float realWandMana; // only meaningful in a payload cast

    private int focus;
    private boolean reversed;
    private float mana;

    private final List<ModCard> modStack = new ArrayList<>();
    private float pendingBaseCost = 0F; // cost of the cards read in the block, once
    private float absorbedMana = 0F; // added to the mana when the cast finishes
    private int effectCredits = DEFAULT_EFFECT_CREDITS;
    private int effectsFired = 0;
    private int castDelayTicks = 0;
    private int loopRechargeTicks;
    private boolean focusOverridden = false;
    private final List<String> trace = new ArrayList<>();

    // A wand use: the mana is the wand's own, so it is both what is spent and what wand cards read.
    // loopRechargeTicks is the recharge the cards of the current loop added in earlier casts.
    public ExecutionContext(List<Card> slots, SpellWorld world, WandMirror wand,
                            float maxMana, float mana, int focus, boolean reversed, int loopRechargeTicks) {
        this(slots, world, wand, maxMana, mana, focus, reversed, loopRechargeTicks, false, 0F);
    }

    // A payload cast (see SpellPayload.createContext): the mana is the payload's budget, and wand
    // cards read the real wand's mana, given here. Its delays reach no wand, so it starts with none.
    ExecutionContext(List<Card> slots, SpellWorld world, WandMirror wand, float maxMana, float budget,
                     int focus, boolean reversed, float realWandMana) {
        this(slots, world, wand, maxMana, budget, focus, reversed, 0, true, realWandMana);
    }

    private ExecutionContext(List<Card> slots, SpellWorld world, WandMirror wand, float maxMana, float mana,
                             int focus, boolean reversed, int loopRechargeTicks, boolean payloadCast,
                             float realWandMana) {
        this.slots = new ArrayList<>(slots);
        this.baseWorld = Objects.requireNonNull(world);
        this.world = baseWorld;
        this.wand = Objects.requireNonNull(wand);
        this.maxMana = maxMana;
        this.mana = mana;
        this.focus = focus;
        this.reversed = reversed;
        this.loopRechargeTicks = loopRechargeTicks;
        this.payloadCast = payloadCast;
        this.realWandMana = realWandMana;
    }


    //> CAST LIFECYCLE
    // Package-private: only the engine starts, advances, ends or fails a cast.

    // Resets the per-cast state. A stale focus (e.g. the loadout shrank) restarts the loop.
    void beginCast() {
        modStack.clear();
        pendingBaseCost = 0F;
        absorbedMana = 0F;
        effectCredits = DEFAULT_EFFECT_CREDITS;
        effectsFired = 0;
        castDelayTicks = 0;
        focusOverridden = false;
        trace.clear();
        dropCaptures();
        if (!isFocusInBounds()) {
            focus = 0;
            reversed = false;
        }
    }

    // End of the wand reached: discard modifiers and go back to slot 0, reading forwards. The
    // engine closes any open capture before.
    void endLoop() {
        modStack.clear();
        pendingBaseCost = 0F;
        focus = 0;
        reversed = false;
    }

    // Wand failure: mana is reset to 0, focus to slot 0 and the modifier stack is emptied. Open
    // captures are dropped without running their actions, so nothing more is cast, and mana
    // absorbed in the cast is lost.
    void fail() {
        endLoop();
        dropCaptures();
        mana = 0F;
        absorbedMana = 0F;
    }

    // Moves one slot in the current reading direction.
    void advance() {
        focus += direction();
    }

    // Returns true if a logic card moved the focus itself this step (the engine must not advance).
    boolean consumeFocusOverride() {
        boolean overridden = focusOverridden;
        focusOverridden = false;
        return overridden;
    }


    //> READING
    // Where the reading head is and what lies around it.

    public int getFocus() { return focus; }

    public boolean isReversed() { return reversed; }

    // Step added to the focus on each advance: +1 forwards, -1 backwards.
    public int direction() { return reversed ? -1 : 1; }

    public int getSlotCount() { return slots.size(); }

    public List<Card> getSlots() { return Collections.unmodifiableList(slots); }

    public boolean isFocusInBounds() {
        return focus >= 0 && focus < slots.size();
    }

    // The card under the focus, or null for an empty slot or a focus off the wand.
    public Card getCurrentCard() {
        return isFocusInBounds() ? slots.get(focus) : null;
    }

    public boolean hasAnyCard() {
        for (Card card : slots) {
            if (card != null) return true;
        }
        return false;
    }

    // Returns true if a non-empty slot exists from the current focus (inclusive) onwards.
    public boolean hasCardsAhead() {
        for (int i = focus; i >= 0 && i < slots.size(); i += direction()) {
            if (slots.get(i) != null) return true;
        }
        return false;
    }

    // Returns index of the next non-empty slot after the focus in reading direction, or -1.
    public int nextCardIndex() {
        for (int i = focus + direction(); i >= 0 && i < slots.size(); i += direction()) {
            if (slots.get(i) != null) return i;
        }
        return -1;
    }


    //> LOGIC INSTRUCTIONS
    // The operations logic cards use to move the focus. A card that moves the focus this way
    // stops the engine from also advancing it that step.

    // Places the focus on the given slot; it will be the next one read. The index may be out of
    // bounds, which makes the engine end the loop.
    public void jumpTo(int index) {
        this.focus = index;
        this.focusOverridden = true;
    }

    // Skips the next (non-empty) card in reading direction. Does nothing if there is none.
    public void skipNextCard() {
        int next = nextCardIndex();
        if (next != -1) {
            trace("  -> skips slot " + next + " (" + slots.get(next).getCardName() + ")");
            jumpTo(next + direction());
        }
    }

    // Continues reading from slot 0, forwards.
    public void restart() {
        reversed = false;
        jumpTo(0);
    }

    // Inverts the reading direction and returns the new one (true means backwards). The focus is
    // not overridden, so the engine then advances one slot in the new direction.
    public boolean reverseExecution() {
        reversed = !reversed;
        return reversed;
    }


    //> MODIFIER STACK
    // Modifiers read since the last effect, waiting for the next one.

    public void pushModifier(ModCard card) {
        modStack.add(card);
    }

    // Removes and returns every stored modifier, in the order they were pushed.
    public List<ModCard> drainModifiers() {
        List<ModCard> drained = new ArrayList<>(modStack);
        modStack.clear();
        return drained;
    }

    public List<ModCard> getModifierStack() {
        return Collections.unmodifiableList(modStack);
    }


    //> MANA
    // The wand's mana and the cost of the spell block being read. Only the engine adds to the
    // pending cost; effects pay it, and may absorb mana that arrives when the cast finishes.

    public float getMana() { return mana; }

    public float getMaxMana() { return maxMana; }

    // Mana the wand will pay for the cards read in the current spell block, not yet paid. While
    // payloads are captured, each card costs once per copy of every open capture (see
    // capturePayload), so this is the cards' cost times those copies.
    public float getPendingManaCost() { return pendingBaseCost * captureCopies(); }

    void addPendingManaCost(float cost) {
        pendingBaseCost += cost;
    }

    public boolean canAffordPending() {
        return getPendingManaCost() <= mana;
    }

    // Pays the pending cost and returns the amount the wand paid. While payloads are being
    // captured, it also goes to the budget of every open capture: each capture gets the cards' cost
    // times the copies of the captures nested in it, which is what one of its copies pays for the
    // block when cast. So a payload's budget includes the payloads nested in it. An unpaid capture
    // gets nothing.
    public float payPendingManaCost() {
        float paid = getPendingManaCost();
        mana = Math.max(0F, mana - paid);
        float perCopy = pendingBaseCost;
        for (CaptureFrame frame : captures) {
            if (frame.copies > 0) {
                frame.budget += perCopy;
            }
            perCopy *= frame.copies;
        }
        pendingBaseCost = 0F;
        return paid;
    }

    // Mana absorbed by an effect (Absorb mana). It never helps pay the cast it is absorbed in:
    // while a payload is captured it goes to the budget of every open capture, and otherwise it
    // is set aside and added to the mana when the cast finishes. Both are capped at the max mana.
    public void absorbMana(float amount) {
        if (isCapturing()) {
            for (CaptureFrame frame : captures) {
                frame.budget = Math.min(maxMana, frame.budget + amount);
            }
            trace("  -> absorbs " + Card.formatMana(amount) + " mana into the payload's budget");
            return;
        }
        absorbedMana += amount;
        trace("  -> absorbs " + Card.formatMana(amount) + " mana, added when the cast finishes");
    }

    // Adds the mana absorbed during the cast, capped at the max mana. A failure has already
    // discarded it.
    void finishCast() {
        if (absorbedMana > 0F) {
            trace("Absorbed mana added: " + Card.formatMana(absorbedMana));
        }
        mana = Math.min(maxMana, mana + absorbedMana);
        absorbedMana = 0F;
    }

    // The real wand's mana once the spell block being read is paid, for cards that look at the
    // wand. In a wand use that is the mana minus the pending cost. In a payload cast the block was
    // already paid by the wand during the original cast, so it is the real wand's current mana,
    // with nothing subtracted.
    public float getWandManaLeft() {
        return payloadCast ? realWandMana : mana - getPendingManaCost();
    }


    //> EFFECT CREDITS
    // How many effects may fire in one cast. The cast ends when they run out.

    // Number of effect cards that may still fire in this cast before it ends.
    public int getEffectCredits() { return effectCredits; }

    // Lets more effects fire in the same cast (the multi-cast cards).
    public void addEffectCredits(int amount) {
        effectCredits += amount;
    }

    // Uses up one credit for an effect that fires, and counts it as fired in this cast.
    public void consumeEffectCredit() {
        effectCredits--;
        effectsFired++;
    }

    // Effects fired in this cast, including those of payloads being captured.
    int getEffectsFired() { return effectsFired; }


    //> DELAYS
    // What the cards read add to the wand's cooldown: the cast delay of this cast, and the recharge
    // accumulated over the whole loop. The caller turns them into a cooldown and resets the
    // accumulated recharge once the loop ends.

    // Adds the delays of a card read by the wand. Cards read while a payload is captured belong
    // to the payload's mirror, so they add nothing to the wand.
    void addDelays(CardDelays delays) {
        if (isCapturing()) {
            return;
        }
        castDelayTicks += delays.castDelayTicks();
        loopRechargeTicks += delays.rechargeTicks();
    }

    // Cast delay the cards read in this cast added, before the wand's own.
    public int getCastDelayTicks() { return castDelayTicks; }

    // Recharge the cards read in this loop added so far, this cast included, before the wand's own.
    public int getLoopRechargeTicks() { return loopRechargeTicks; }


    //> DEBUG TRACE
    // Human-readable log of the cast, shown by /arcana trace and the game tests.

    public void trace(String line) {
        trace.add(line);
    }

    public List<String> getTrace() {
        return Collections.unmodifiableList(trace);
    }


    //> PAYLOAD CAPTURE
    // An effect with the Trigger tag asks for the next spell block to be captured as its payload.
    // The engine then keeps reading as usual, with one effect credit and a silent world, until
    // that block's effect fires; what was paid meanwhile becomes the payload's budget. Captures
    // nest as a stack, one per Trigger.

    // What an effect does once its payload is captured, typically launching the spell that
    // carries it. The world is the one the effect was read in; the payload is empty if the wand
    // ended before the block fired an effect.
    @FunctionalInterface
    public interface PayloadAction {
        void onCaptured(SpellWorld world, Optional<SpellPayload> payload);
    }

    // State of one open capture: where the block starts, how many copies of the payload will be
    // cast, what to restore when it closes, the effects fired before it opened and the budget
    // paid so far (for one copy).
    private static final class CaptureFrame {
        private final SpellWorld outerWorld;
        private final int outerEffectCredits;
        private final int effectsFiredBefore;
        private final int startFocus;
        private final boolean startReversed;
        private final int copies;
        private final PayloadAction action;
        private float budget = 0F;

        private CaptureFrame(SpellWorld outerWorld, int outerEffectCredits, int effectsFiredBefore,
                             int startFocus, boolean startReversed, int copies, PayloadAction action) {
            this.outerWorld = outerWorld;
            this.outerEffectCredits = outerEffectCredits;
            this.effectsFiredBefore = effectsFiredBefore;
            this.startFocus = startFocus;
            this.startReversed = startReversed;
            this.copies = copies;
            this.action = action;
        }
    }

    private final Deque<CaptureFrame> captures = new ArrayDeque<>();
    private PayloadAction pendingCapture = null;
    private int pendingCaptureCopies = 1;

    // Asks the engine to capture the next spell block as a payload once the current card ends.
    // Meant to be called from an effect's action, at most once per effect.
    public void capturePayload(PayloadAction action) {
        capturePayload(1, action);
    }

    // Same, for an effect that casts the payload several times (one per projectile of a volley).
    // The wand pays the block once per copy, card by card, and each copy carries the budget of one.
    public void capturePayload(int copies, PayloadAction action) {
        if (copies < 1) {
            throw new IllegalArgumentException("A payload needs at least one copy, got " + copies);
        }
        requestCapture(copies, action);
    }

    // Same, for an effect whose payload is paid later by someone else (Summon: the turret pays each
    // cast from its own mana). The block is read as usual, but costs the wand nothing, nor do the
    // blocks nested in it, and its budget stays 0.
    public void capturePayloadUnpaid(PayloadAction action) {
        requestCapture(0, action);
    }

    private void requestCapture(int copies, PayloadAction action) {
        Objects.requireNonNull(action);
        if (pendingCapture != null) {
            throw new IllegalStateException("A payload capture is already pending for this card");
        }
        pendingCapture = action;
        pendingCaptureCopies = copies;
    }

    // Copies of the block being read that the wand pays for: the product of the copies of every
    // open capture (1 outside captures, 0 inside an unpaid one).
    private int captureCopies() {
        int copies = 1;
        for (CaptureFrame frame : captures) {
            copies *= frame.copies;
        }
        return copies;
    }

    boolean hasPendingCapture() {
        return pendingCapture != null;
    }

    // True while a payload is being captured: its block is only read and paid, its effects are not
    // cast yet. Public so an effect can tell a capture from a real cast (Failure).
    public boolean isCapturing() {
        return !captures.isEmpty();
    }

    // Opens the pending capture: the block starts at the current focus, reads with one effect
    // credit and its effects go to a silent world.
    void openCapture() {
        if (pendingCapture == null) {
            throw new IllegalStateException("No payload capture was requested");
        }
        captures.push(new CaptureFrame(world, effectCredits, effectsFired, focus, reversed,
                pendingCaptureCopies, pendingCapture));
        trace("  -> capturing the next spell block as a payload, from slot " + focus
                + (pendingCaptureCopies > 1 ? ", paid for " + pendingCaptureCopies + " copies" : "")
                + (pendingCaptureCopies == 0 ? ", not paid by the wand" : ""));
        pendingCapture = null;
        pendingCaptureCopies = 1;
        world = new SilentSpellWorld(world);
        effectCredits = DEFAULT_EFFECT_CREDITS;
    }

    // Closes the innermost capture and runs its action in the world the effect was read in. The
    // payload exists only if the block fired at least one effect; otherwise the wand ended first
    // and the payload is empty. With multi-cast in the block, the wand may end after some of its
    // effects: those were paid, so the payload keeps them.
    void closeCapture() {
        CaptureFrame frame = captures.pop();
        boolean blockFired = effectsFired > frame.effectsFiredBefore;
        world = frame.outerWorld;
        effectCredits = frame.outerEffectCredits;

        Optional<SpellPayload> payload = Optional.empty();
        if (blockFired) {
            payload = Optional.of(new SpellPayload(slots, frame.startFocus, frame.startReversed, maxMana, frame.budget, wand));
            trace("  -> payload captured from slot " + frame.startFocus + ", budget " + Card.formatMana(frame.budget));
        } else {
            trace("  -> no spell block to capture: no payload");
        }
        frame.action.onCaptured(world, payload);
    }

    // Forgets every capture without running its action and goes back to the wand's world.
    private void dropCaptures() {
        captures.clear();
        pendingCapture = null;
        pendingCaptureCopies = 1;
        world = baseWorld;
    }


    //> WORLD
    // The only way cards reach the world, for effects and conditions (see the interaction package).
    // While a payload is captured it is a silent world: effects are dropped and queries still
    // reach the caster of the cast.

    public SpellWorld world() { return world; }
}
