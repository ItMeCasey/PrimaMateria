package com.itmecasey.primamateria.machine;

import com.itmecasey.barelycore.api.event.BarelyCoreEvents;
import com.itmecasey.barelycore.api.event.BarelyCorePermissions;
import com.itmecasey.primamateria.util.Transfer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.BlockHitResult;

/** The click rules every machine shares. */
public final class MachineClicks {
    private MachineClicks() {
    }

    /** Sneaking takes one stack out, whatever is in the hand. The game skips the block itself then, so this listens earlier. */
    public static void register() {
        BarelyCoreEvents.rightClickBlock(MachineClicks::sneakClick);
    }

    private static InteractionResult sneakClick(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive() || player.isSpectator() || placesBesideMachines(player.getMainHandItem())
                || !BarelyCorePermissions.mayUse(player, hit.getBlockPos())) {
            return InteractionResult.PASS;
        }
        return take(level, hit.getBlockPos(), player);
    }

    /** Gives the player one stack out of the machine at {@code pos}. Passes when it holds nothing. */
    public static InteractionResult take(Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof Stored machine) || !machine.hasStored()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            Transfer.giveBack(player, machine.takeStored());
        }
        return InteractionResult.SUCCESS;
    }

    /** Hoppers, chests, pipes and other machines are still placed against a machine as usual. */
    public static boolean placesBesideMachines(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof EntityBlock;
    }

    /** The answer for an item the machine does not take: a plain block is not placed against it either. */
    public static InteractionResult refuse(ItemStack stack) {
        return stack.getItem() instanceof BlockItem && !placesBesideMachines(stack) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** The client's answer while the server decides. */
    public static InteractionResult client(ItemStack stack) {
        return placesBesideMachines(stack) ? InteractionResult.PASS : InteractionResult.SUCCESS;
    }
}
