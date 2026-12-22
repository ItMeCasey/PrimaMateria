package com.itmecasey.primamateria.fluid;

import com.itmecasey.barelycore.api.compat.BarelyCoreFluidStack;
import com.itmecasey.barelycore.api.compat.BarelyCoreFluidStorage;
import com.itmecasey.barelycore.api.compat.BarelyCoreTransfers;
import com.itmecasey.primamateria.item.ClayBucketItem;
import java.util.Optional;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * How the machines fill and empty the item in a player's hand: through {@link BarelyCoreTransfers}, so a bucket, a tank item
 * or any other fluid container of any mod works with the barrels, the crucible and the casting tray. There is no bucket table here.
 */
public final class ItemFluids {
    /** What a full container holds: a fluid registry id and an amount in mB. */
    public record Held(String fluid, int amount) {
    }

    private ItemFluids() {
    }

    public static Optional<Held> contents(ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        if (stack.getItem() instanceof ClayBucketItem clay) {
            return clay.content() == Fluids.EMPTY ? Optional.empty() : Optional.of(new Held(FluidIds.idOf(clay.content()), FluidBuckets.BUCKET_AMOUNT));
        }
        BarelyCoreFluidStorage storage = BarelyCoreTransfers.fluids(stack.copyWithCount(1));
        if (storage == null) {
            return Optional.empty();
        }
        for (int i = 0; i < storage.size(); i++) {
            BarelyCoreFluidStack held = storage.getStack(i);
            if (!held.isEmpty()) {
                String id = FluidIds.idOf(held.fluid());
                if (!id.isEmpty()) {
                    return Optional.of(new Held(id, held.amount()));
                }
            }
        }
        return Optional.empty();
    }

    /** The fluid a full bucket-sized container holds (1000 mB or more), or empty. */
    public static Optional<String> carriedBy(ItemStack stack) {
        return contents(stack).filter(h -> h.amount() >= FluidBuckets.BUCKET_AMOUNT).map(Held::fluid);
    }

    /** Whether the stack is a container that takes 1000 mB of the fluid. */
    public static boolean canFillWith(ItemStack stack, String fluid) {
        Optional<Fluid> f = fluid == null || fluid.isEmpty() ? Optional.empty() : FluidIds.fluidOf(fluid);
        if (stack.isEmpty() || f.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof ClayBucketItem clay) {
            return clay.content() == Fluids.EMPTY && !ClayBucketItem.holding(f.get()).isEmpty();
        }
        BarelyCoreFluidStorage storage = BarelyCoreTransfers.fluids(stack.copyWithCount(1));
        return storage != null && storage.insert(new BarelyCoreFluidStack(f.get(), FluidBuckets.BUCKET_AMOUNT), true) >= FluidBuckets.BUCKET_AMOUNT;
    }

    /** Fills the hand item with 1000 mB of the fluid. */
    public static boolean fillHeld(Player player, InteractionHand hand, String fluid) {
        Optional<Fluid> f = fluid == null || fluid.isEmpty() ? Optional.empty() : FluidIds.fluidOf(fluid);
        if (f.isEmpty() || player.getItemInHand(hand).isEmpty()) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof ClayBucketItem) {
            if (!canFillWith(held, fluid)) {
                return false;
            }
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, ClayBucketItem.holding(f.get())));
            return true;
        }
        BarelyCoreFluidStorage storage = BarelyCoreTransfers.fluids(player, hand);
        if (storage == null) {
            return false;
        }
        BarelyCoreFluidStack offer = new BarelyCoreFluidStack(f.get(), FluidBuckets.BUCKET_AMOUNT);
        return storage.insert(offer, true) >= FluidBuckets.BUCKET_AMOUNT
                && storage.insert(offer, false) >= FluidBuckets.BUCKET_AMOUNT;
    }

    /** Pours 1000 mB out of the hand item. */
    public static boolean drainHeld(Player player, InteractionHand hand) {
        ItemStack inHand = player.getItemInHand(hand);
        if (inHand.isEmpty()) {
            return false;
        }
        if (inHand.getItem() instanceof ClayBucketItem clay) {
            if (clay.content() == Fluids.EMPTY) {
                return false;
            }
            if (!player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, ClayBucketItem.holding(Fluids.EMPTY));
            }
            return true;
        }
        BarelyCoreFluidStorage storage = BarelyCoreTransfers.fluids(player, hand);
        if (storage == null) {
            return false;
        }
        for (int i = 0; i < storage.size(); i++) {
            BarelyCoreFluidStack held = storage.getStack(i);
            if (!held.isEmpty() && held.amount() >= FluidBuckets.BUCKET_AMOUNT) {
                if (storage.extract(i, FluidBuckets.BUCKET_AMOUNT, true).amount() < FluidBuckets.BUCKET_AMOUNT) {
                    return false;
                }
                return storage.extract(i, FluidBuckets.BUCKET_AMOUNT, false).amount() >= FluidBuckets.BUCKET_AMOUNT;
            }
        }
        return false;
    }
}
