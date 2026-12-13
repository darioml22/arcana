package com.arcana.mod.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.arcana.mod.card.Card;
import com.arcana.mod.card.ModCard;
import com.arcana.mod.interaction.SpellWorld;

// Holds all runtime state for one spell evaluation: the cards being read, the focus (instruction
// pointer) and reading direction, mana, the modifier stack and the world the spell acts on.
//
// Focus, direction and mana are meant to be persisted on the wand between casts (see
// WandState); the modifier stack and pending cost only live for one cast.
//
// The focus may temporarily sit outside [0, slotCount): that means the reading head ran
// off one end of the wand, which the engine treats as the end of the loop.
//
// The public methods are what cards may use. The lifecycle methods are package-private so that
// only SpellEngine can start, end or fail a cast, or open and close a payload capture.
public class ExecutionContext {

    //> STATE
    // Values given by the wand (slots, world, mana and position) and per-cast values that
    // beginCast() resets.

    public static final int DEFAULT_EFFECT_CREDITS = 1;

    private final List<Card> slots; // null entries are empty slots
    private final SpellWorld baseWorld;
    private SpellWorld world; // baseWorld, or a SilentSpellWorld while a payload is captured
    private final float maxMana;

    private int focus;
    private boolean reversed;
    private float mana;

    private final List<ModCard> modStack = new ArrayList<>();
    private float pendingManaCost = 0F;
    private int effectCredits = DEFAULT_EFFECT_CREDITS;
    private boolean focusOverridden = false;
    private final List<String> trace = new ArrayList<>();

    public ExecutionContext(List<Card> slots, SpellWorld world,
                            float maxMana, float mana, int focus, boolean reversed) {
        this.slots = new ArrayList<>(slots);
        this.baseWorld = Objects.requireNonNull(world);
        this.world = baseWorld;
        this.maxMana = maxMana;
        this.mana = mana;
        this.focus = focus;
        this.reversed = reversed;
    }


    //> CAST LIFECYCLE
    // Package-private: only the engine starts, advances, ends or fails a cast.

    // Resets the per-cast state. A stale focus (e.g. the loadout shrank) restarts the loop.
    void beginCast() {
        modStack.clear();
        pendingManaCost = 0F;
        effectCredits = DEFAULT_EFFECT_CREDITS;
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
        pendingManaCost = 0F;
        focus = 0;
        reversed = false;
    }

    // Wand failure: mana is reset to 0, focus to slot 0 and the modifier stack is emptied. Open
    // captures are dropped without running their actions, so nothing more is cast.
    void fail() {
        endLoop();
        dropCaptures();
        mana = 0F;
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
    // pending cost; effects pay it.

    public float getMana() { return mana; }

    public float getMaxMana() { return maxMana; }

    // Mana accumulated by the cards read in the current spell block, not yet paid.
    public float getPendingManaCost() { return pendingManaCost; }

    void addPendingManaCost(float cost) {
        pendingManaCost += cost;
    }

    public boolean canAffordPending() {
        return pendingManaCost <= mana;
    }

    // Pays the pending cost and returns the amount paid. While payloads are being captured, the
    // amount also goes to the budget of every open capture, so a payload's budget includes the
    // payloads nested in it.
    public float payPendingManaCost() {
        float paid = pendingManaCost;
        mana = Math.max(0F, mana - paid);
        pendingManaCost = 0F;
        for (CaptureFrame frame : captures) {
            frame.budget += paid;
        }
        return paid;
    }

    // Adds mana to the wand (e.g. an "Absorb mana" effect), capped at the maximum.
    public void addMana(float amount) {
        mana = Math.min(maxMana, mana + amount);
    }


    //> EFFECT CREDITS
    // How many effects may fire in one cast. The cast ends when they run out.

    // Number of effect cards that may still fire in this cast before it ends.
    public int getEffectCredits() { return effectCredits; }

    // Lets more effects fire in the same cast (e.g. a future "Double cast").
    public void addEffectCredits(int amount) {
        effectCredits += amount;
    }

    public void consumeEffectCredit() {
        effectCredits--;
    }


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

    // State of one open capture: where the block starts, what to restore when it closes and the
    // budget paid so far.
    private static final class CaptureFrame {
        private final SpellWorld outerWorld;
        private final int outerEffectCredits;
        private final int startFocus;
        private final boolean startReversed;
        private final PayloadAction action;
        private float budget = 0F;

        private CaptureFrame(SpellWorld outerWorld, int outerEffectCredits, int startFocus,
                             boolean startReversed, PayloadAction action) {
            this.outerWorld = outerWorld;
            this.outerEffectCredits = outerEffectCredits;
            this.startFocus = startFocus;
            this.startReversed = startReversed;
            this.action = action;
        }
    }

    private final Deque<CaptureFrame> captures = new ArrayDeque<>();
    private PayloadAction pendingCapture = null;

    // Asks the engine to capture the next spell block as a payload once the current card ends.
    // Meant to be called from an effect's action, at most once per effect.
    public void capturePayload(PayloadAction action) {
        Objects.requireNonNull(action);
        if (pendingCapture != null) {
            throw new IllegalStateException("A payload capture is already pending for this card");
        }
        pendingCapture = action;
    }

    boolean hasPendingCapture() {
        return pendingCapture != null;
    }

    boolean isCapturing() {
        return !captures.isEmpty();
    }

    // Opens the pending capture: the block starts at the current focus, reads with one effect
    // credit and its effects go to a silent world.
    void openCapture() {
        if (pendingCapture == null) {
            throw new IllegalStateException("No payload capture was requested");
        }
        captures.push(new CaptureFrame(world, effectCredits, focus, reversed, pendingCapture));
        pendingCapture = null;
        world = new SilentSpellWorld(world);
        effectCredits = DEFAULT_EFFECT_CREDITS;
        trace("  -> capturing the next spell block as a payload, from slot " + focus);
    }

    // Closes the innermost capture and runs its action in the world the effect was read in. The
    // payload exists only if the block fired its effect (its credit was used); otherwise the wand
    // ended first and the payload is empty.
    void closeCapture() {
        CaptureFrame frame = captures.pop();
        boolean blockFired = effectCredits <= 0;
        world = frame.outerWorld;
        effectCredits = frame.outerEffectCredits;

        Optional<SpellPayload> payload = Optional.empty();
        if (blockFired) {
            payload = Optional.of(new SpellPayload(slots, frame.startFocus, frame.startReversed, maxMana, frame.budget));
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
        world = baseWorld;
    }


    //> WORLD
    // The only way cards reach the world, for effects and conditions (see the interaction package).
    // While a payload is captured it is a silent world: effects are dropped and queries still
    // reach the caster of the cast.

    public SpellWorld world() { return world; }
}
