package com.itmecasey.primamateria.crush;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The queue and stroke count of one auto hammer. The block entity owns one and saves it as plain strings. Blocks wait in a
 * queue of at most {@link #CAPACITY}; the oldest is struck {@code strokesPerBlock} times and then reported as finished.
 */
public final class AutoHammerState {
    public static final int CAPACITY = 16;

    /** One block per slot, empty text for a free one. The block under the stamps (strokes above 0) is in slot 0. */
    private final String[] slots = new String[CAPACITY];
    private int strokes;
    private int needed = 1;
    private long lastStrokeTick = Long.MIN_VALUE / 2;

    public AutoHammerState() {
        Arrays.fill(slots, "");
    }

    /** Blocks waiting plus the one under the stamps. */
    public int queued() {
        return contents().size();
    }

    public boolean canAccept() {
        return queued() < CAPACITY;
    }

    /** Adds a block to the queue; false when full. */
    public boolean offer(String blockId) {
        if (blockId == null || blockId.isEmpty() || !canAccept()) {
            return false;
        }
        closeGaps();
        slots[queued()] = blockId;
        return true;
    }

    /** The block in a slot, or empty. */
    public String blockAt(int slot) {
        return slot >= 0 && slot < CAPACITY ? slots[slot] : "";
    }

    /** Puts a block in a slot, or empties it with an empty id. Taking the block under the stamps loses its strokes. */
    public void setBlock(int slot, String blockId) {
        if (slot < 0 || slot >= CAPACITY) {
            return;
        }
        String next = blockId == null ? "" : blockId;
        if (slot == 0 && !next.equals(slots[0])) {
            strokes = 0;
        }
        slots[slot] = next;
    }

    /** Moves the waiting blocks up so there is no free slot between them; their order stays. */
    private void closeGaps() {
        int to = 0;
        for (int i = 0; i < CAPACITY; i++) {
            if (!slots[i].isEmpty()) {
                String block = slots[i];
                slots[i] = "";
                slots[to++] = block;
            }
        }
    }

    /** The block that will be (or is being) struck next, or empty. */
    public String next() {
        for (String block : slots) {
            if (!block.isEmpty()) {
                return block;
            }
        }
        return "";
    }

    public boolean hasBlock() {
        return !next().isEmpty();
    }

    public long lastStrokeTick() {
        return lastStrokeTick;
    }

    /** True when a stroke would count at this game time. */
    public boolean ready(long gameTime, int minTicks) {
        return hasBlock() && gameTime - lastStrokeTick >= minTicks;
    }

    /** 0 to 1 for the block under the stamps. */
    public float progress() {
        return Math.min(1F, strokes / (float) needed);
    }

    /**
     * One stroke. Returns the id of the block that is now crushed, or null while it is still being struck (or when the queue is
     * empty). The caller rolls and delivers the results.
     */
    public String stroke(long gameTime, int strokesPerBlock) {
        if (strokes == 0) {
            closeGaps();
            needed = Math.max(1, strokesPerBlock);
        }
        if (slots[0].isEmpty()) {
            return null;
        }
        lastStrokeTick = gameTime;
        strokes++;
        if (strokes >= needed) {
            String done = slots[0];
            slots[0] = "";
            strokes = 0;
            return done;
        }
        return null;
    }

    // ---- saving ----

    public String encodeQueue() {
        List<String> waiting = contents();
        return String.join(";", strokes > 0 ? waiting.subList(1, waiting.size()) : waiting);
    }

    /** The block under the stamps, or empty. */
    public String current() {
        return strokes > 0 ? slots[0] : "";
    }

    public int strokes() {
        return strokes;
    }

    public int needed() {
        return needed;
    }

    public void restore(String queueText, String currentId, int strokes, int needed, long lastStrokeTick) {
        Arrays.fill(slots, "");
        int at = 0;
        boolean working = currentId != null && !currentId.isEmpty();
        if (working) {
            slots[at++] = currentId;
        }
        if (queueText != null && !queueText.isEmpty()) {
            for (String id : queueText.split(";")) {
                if (!id.isEmpty() && at < CAPACITY) {
                    slots[at++] = id;
                }
            }
        }
        this.strokes = working ? Math.max(0, strokes) : 0;
        this.needed = Math.max(1, needed);
        this.lastStrokeTick = lastStrokeTick;
    }

    /** Everything still inside (queue and current block), for dropping when the machine is broken. */
    public List<String> contents() {
        List<String> all = new ArrayList<>();
        for (String block : slots) {
            if (!block.isEmpty()) {
                all.add(block);
            }
        }
        return all;
    }

    public void clear() {
        Arrays.fill(slots, "");
        strokes = 0;
        needed = 1;
    }
}
