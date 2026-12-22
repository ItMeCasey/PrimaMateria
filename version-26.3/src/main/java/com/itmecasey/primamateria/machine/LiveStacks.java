package com.itmecasey.primamateria.machine;

import com.itmecasey.primamateria.util.Transfer;
import java.util.Arrays;
import net.minecraft.world.item.ItemStack;

/**
 * The stacks a machine hands out for its result slots. A hopper changes the count of the stack it was given instead of calling the
 * container again (it puts an item back that way when it turns out to be full), so the stack handed out for a slot is kept and
 * {@link #absorb} copies such a change into the machine.
 */
public final class LiveStacks {
    /** Where the counts really live. */
    public interface Slots {
        /** The item id in a slot, or empty. */
        String item(int slot);

        int count(int slot);

        void set(int slot, String item, int count);
    }

    private final Slots slots;
    private final ItemStack[] given;
    private final String[] items;
    private final int[] counts;

    public LiveStacks(int size, Slots slots) {
        this.slots = slots;
        this.given = new ItemStack[size];
        this.items = new String[size];
        this.counts = new int[size];
        Arrays.fill(given, ItemStack.EMPTY);
    }

    /** Copies count changes made to the stacks handed out into the machine. */
    public void absorb() {
        for (int i = 0; i < given.length; i++) {
            if (given[i] != ItemStack.EMPTY && given[i].getCount() != counts[i]) {
                int diff = given[i].getCount() - counts[i];
                counts[i] = given[i].getCount();
                slots.set(i, items[i], slots.count(i) + diff);
            }
        }
    }

    /** The stack in a slot. */
    public ItemStack get(int slot) {
        if (slot < 0 || slot >= given.length) {
            return ItemStack.EMPTY;
        }
        absorb();
        String item = slots.item(slot);
        ItemStack fresh = item.isEmpty() ? ItemStack.EMPTY : Transfer.stackOf(item, 1);
        if (fresh.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int count = Math.min(slots.count(slot), fresh.getMaxStackSize());
        if (given[slot] == ItemStack.EMPTY || !item.equals(items[slot]) || count != counts[slot]) {
            fresh.setCount(count);
            given[slot] = fresh;
            items[slot] = item;
            counts[slot] = count;
        }
        return given[slot];
    }

    /** Takes up to {@code amount} out of a slot. */
    public ItemStack take(int slot, int amount) {
        ItemStack live = get(slot);
        if (live.isEmpty() || amount < 1) {
            return ItemStack.EMPTY;
        }
        ItemStack out = live.split(amount);
        absorb();
        return out;
    }

    /** Sets a slot to exactly this stack; what a slot holds beyond one stack stays. */
    public void set(int slot, ItemStack stack) {
        if (slot < 0 || slot >= given.length) {
            return;
        }
        absorb();
        ItemStack shown = get(slot);
        int beyond = slots.count(slot) - shown.getCount();
        String item = stack.isEmpty() ? slots.item(slot) : Transfer.itemId(stack);
        slots.set(slot, item, beyond + stack.getCount());
        forget();
    }

    /** Lets go of every stack handed out; call after the slots moved. */
    public void forget() {
        Arrays.fill(given, ItemStack.EMPTY);
    }
}
