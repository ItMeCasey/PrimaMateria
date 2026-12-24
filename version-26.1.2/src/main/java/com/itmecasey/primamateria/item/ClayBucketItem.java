package com.itmecasey.primamateria.item;

import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.fluid.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * The fired clay bucket: empty, or full of water or lava, used on the world like the iron one. The game's own bucket class always
 * hands back the iron bucket, so this is an item of its own that lets the iron bucket do the pouring.
 */
public class ClayBucketItem extends Item {
    private final Fluid content;

    /** {@code content} is {@link Fluids#EMPTY}, water or lava. */
    public ClayBucketItem(Fluid content, Properties properties) {
        super(properties);
        this.content = content;
    }

    public Fluid content() {
        return content;
    }

    /** The clay bucket holding this fluid, or an empty stack when clay cannot hold it. */
    public static ItemStack holding(Fluid fluid) {
        if (fluid == Fluids.EMPTY) {
            return new ItemStack(ModContent.item(Ids.CLAY_BUCKET));
        }
        if (fluid == Fluids.WATER) {
            return new ItemStack(ModContent.item(Ids.CLAY_WATER_BUCKET));
        }
        return fluid == Fluids.LAVA ? new ItemStack(ModContent.item(Ids.CLAY_LAVA_BUCKET)) : ItemStack.EMPTY;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, content == Fluids.EMPTY ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        Direction face = hit.getDirection();
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos.relative(face), face, stack)) {
            return InteractionResult.FAIL;
        }
        ItemStack result = content == Fluids.EMPTY ? scoop(level, player, pos) : pour(level, player, pos, hit, stack);
        if (result.isEmpty()) {
            return InteractionResult.FAIL;
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        boolean keep = content != Fluids.EMPTY && player.hasInfiniteMaterials();
        return InteractionResult.SUCCESS.heldItemTransformedTo(keep ? stack : ItemUtils.createFilledResult(stack, player, result));
    }

    private static ItemStack scoop(Level level, Player player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        FluidState there = state.getFluidState();
        ItemStack filled = there.isSource() ? holding(there.getType()) : ItemStack.EMPTY;
        if (filled.isEmpty() || !(state.getBlock() instanceof BucketPickup pickup) || pickup.pickupBlock(player, level, pos, state).isEmpty()) {
            return ItemStack.EMPTY;
        }
        ModFluids.loader().pickupSound(pickup, state).ifPresent(sound -> player.playSound(sound, 1.0F, 1.0F));
        level.gameEvent(player, GameEvent.FLUID_PICKUP, pos);
        return filled;
    }

    private ItemStack pour(Level level, Player player, BlockPos pos, BlockHitResult hit, ItemStack held) {
        BlockState clicked = level.getBlockState(pos);
        boolean inside = content == Fluids.WATER && clicked.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, clicked, content);
        BucketItem iron = (BucketItem) (content == Fluids.WATER ? Items.WATER_BUCKET : Items.LAVA_BUCKET);
        return ModFluids.loader().pour(iron, player, level, inside ? pos : pos.relative(hit.getDirection()), hit, held) ? holding(Fluids.EMPTY) : ItemStack.EMPTY;
    }
}
