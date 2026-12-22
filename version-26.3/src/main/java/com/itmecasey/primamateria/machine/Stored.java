package com.itmecasey.primamateria.machine;

import net.minecraft.world.item.ItemStack;

/** A machine a sneaking player can empty by hand, one stack per click. */
public interface Stored {
    /** Whether a click would take something out. Also asked on the client, which knows what the server last sent. */
    boolean hasStored();

    /** Takes one stack out: what is stored first, then the fitted part. Empty when there is nothing left. */
    ItemStack takeStored();
}
