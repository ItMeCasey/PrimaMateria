package com.itmecasey.primamateria.barrel;

import com.itmecasey.primamateria.Settings;
import com.itmecasey.primamateria.blockentity.BarrelBlockEntity;
import com.itmecasey.primamateria.data.CompostValues;
import com.itmecasey.primamateria.fluid.FluidBuckets;
import com.itmecasey.primamateria.fluid.ItemFluids;
import com.itmecasey.primamateria.fluid.FluidIds;
import com.itmecasey.primamateria.machine.MachineClicks;
import com.itmecasey.primamateria.recipe.BarrelRecipes;
import com.itmecasey.primamateria.recipe.CompostingRecipe;
import com.itmecasey.primamateria.sift.Drop;
import com.itmecasey.primamateria.util.Transfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Everything that happens to a barrel when it is used: buckets, items, an empty hand. Runs on the server only. All the rules
 * themselves are in {@link BarrelState}; this class finds the right recipe for what the player holds and applies it.
 */
public final class BarrelLogic {
    private BarrelLogic() {
    }

    private static double timeMult() {
        return Settings.getDouble("barrel.time_multiplier");
    }

    /** What an offered item would do. */
    private record Action(Kind kind, Object payload) {
        enum Kind {
            COMPOST, SOAK, STEEP, GROW
        }
    }

    /** Works out what an item would do in this barrel right now, or null when it would do nothing. */
    private static Action resolve(ServerLevel level, BarrelBlockEntity be, ItemStack stack) {
        BarrelState state = be.state();
        CompostValues.Value value = CompostValues.of(stack);
        if (value != null && state.canCompost(value.boost()) && BarrelRecipes.composting(level.recipeAccess()) != null) {
            return new Action(Action.Kind.COMPOST, value);
        }
        BarrelRecipes.ForItem recipes = BarrelRecipes.forItem(level.recipeAccess(), stack);
        for (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SoakingRecipe> h : recipes.soaking()) {
            if (state.canSoak(h.recipe().rule(h.id()))) {
                return new Action(Action.Kind.SOAK, h);
            }
        }
        for (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SteepingRecipe> h : recipes.steeping()) {
            if (state.canSteep(h.recipe().rule(h.id()))) {
                return new Action(Action.Kind.STEEP, h);
            }
        }
        for (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.GrowingRecipe> h : recipes.growing()) {
            if (state.canPlant(h.recipe().rule(h.id()))) {
                return new Action(Action.Kind.GROW, h);
            }
        }
        return null;
    }

    /** Whether the barrel would take one of this item now (used by hoppers). */
    public static boolean accepts(ServerLevel level, BarrelBlockEntity be, ItemStack stack) {
        return !stack.isEmpty() && resolve(level, be, stack) != null;
    }

    /** Uses one of the item in the barrel (the caller takes it from the stack). Returns whether it was used. */
    public static boolean offer(ServerLevel level, BarrelBlockEntity be, ItemStack stack) {
        boolean ok = use(level, be, stack);
        if (ok) {
            if (com.itmecasey.primamateria.Settings.soundEnabled("barrel")) {
                level.playSound(null, be.getBlockPos(), SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            be.changed();
        }
        return ok;
    }

    @SuppressWarnings("unchecked")
    private static boolean use(ServerLevel level, BarrelBlockEntity be, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Action action = resolve(level, be, stack);
        if (action == null) {
            return false;
        }
        BarrelState state = be.state();
        String itemId = Transfer.itemId(stack);
        return switch (action.kind()) {
            case COMPOST -> {
                CompostValues.Value v = (CompostValues.Value) action.payload();
                BarrelRecipes.Held<CompostingRecipe> held = BarrelRecipes.composting(level.recipeAccess());
                int ticks = Math.max(1, (int) Math.round(held.recipe().time() * timeMult()));
                yield state.addCompost(v.units(), v.boost(), held.recipe().result().toString(), held.id(), ticks);
            }
            case SOAK -> {
                BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SoakingRecipe> h =
                        (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SoakingRecipe>) action.payload();
                yield state.startSoak(h.recipe().rule(h.id()), itemId, timeMult());
            }
            case STEEP -> {
                BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SteepingRecipe> h =
                        (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.SteepingRecipe>) action.payload();
                yield state.addSteepItem(h.recipe().rule(h.id()), itemId, timeMult());
            }
            case GROW -> {
                BarrelRecipes.Held<com.itmecasey.primamateria.recipe.GrowingRecipe> h =
                        (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.GrowingRecipe>) action.payload();
                yield state.plantSeed(h.recipe().rule(h.id()), timeMult());
            }
        };
    }

    /**
     * A full bucket of {@code fluid} used on the barrel: poured in when a whole bucket fits, or mixed with what is in. Returns
     * whether anything happened (the caller gives the empty bucket back).
     */
    public static boolean pour(ServerLevel level, BarrelBlockEntity be, String fluid) {
        BarrelState state = be.state();
        if (!state.fluid().isEmpty() && !state.fluid().equals(fluid)) {
            java.util.List<BarrelState.MixRule> rules = new java.util.ArrayList<>();
            for (BarrelRecipes.Held<com.itmecasey.primamateria.recipe.MixingRecipe> h : BarrelRecipes.mixing(level.recipeAccess())) {
                rules.add(h.recipe().rule(h.id()));
            }
            BarrelState.Finished done = state.mix(rules, fluid, FluidBuckets.BUCKET_AMOUNT);
            if (done != null) {
                be.fire(level, java.util.List.of(done));
                if (com.itmecasey.primamateria.Settings.soundEnabled("barrel")) {
                    level.playSound(null, be.getBlockPos(), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
                }
                be.changed();
                return true;
            }
            return false;
        }
        if (BarrelState.CAPACITY - state.amount() < FluidBuckets.BUCKET_AMOUNT || !state.canFill(fluid)) {
            return false;
        }
        state.fill(fluid, FluidBuckets.BUCKET_AMOUNT);
        if (com.itmecasey.primamateria.Settings.soundEnabled("barrel")) {
            level.playSound(null, be.getBlockPos(), BarrelState.isHot(fluid) ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY,
                    SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        be.changed();
        return true;
    }

    /**
     * An empty container (a bucket or any mod's tank item) in the player's hand used on the barrel: takes 1000 mB when the barrel
     * holds that much and nothing is working. Returns whether anything was taken.
     */
    public static boolean scoop(ServerLevel level, BarrelBlockEntity be, Player player, InteractionHand hand) {
        BarrelState state = be.state();
        String fluid = state.fluid();
        if (fluid.isEmpty() || !state.canDrain(FluidBuckets.BUCKET_AMOUNT) || !ItemFluids.canFillWith(player.getItemInHand(hand), fluid)) {
            return false;
        }
        state.drain(FluidBuckets.BUCKET_AMOUNT);
        if (!ItemFluids.fillHeld(player, hand, fluid)) {
            state.fill(fluid, FluidBuckets.BUCKET_AMOUNT);
            return false;
        }
        if (com.itmecasey.primamateria.Settings.soundEnabled("barrel")) {
            level.playSound(null, be.getBlockPos(), BarrelState.isHot(fluid) ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL,
                    SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        be.changed();
        return true;
    }

    /** The barrel at {@code pos} used by a player with {@code stack} in hand (empty for an empty hand). */
    public static InteractionResult interact(ServerLevel level, BlockPos pos, Player player, InteractionHand hand, ItemStack stack) {
        if (!(level.getBlockEntity(pos) instanceof BarrelBlockEntity be)) {
            return InteractionResult.PASS;
        }
        be.settle(level);
        if (player.isSecondaryUseActive()) {
            return MachineClicks.take(level, pos, player);
        }
        if (takeResult(level, be, player)) {
            return InteractionResult.SUCCESS;
        }
        if (stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        String itemId = Transfer.itemId(stack);
        java.util.Optional<String> carried = ItemFluids.carriedBy(stack);
        if (carried.isPresent()) {
            if (pour(level, be, carried.get())) {
                ItemFluids.drainHeld(player, hand);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.FAIL;
        }
        if (scoop(level, be, player, hand)) {
            return InteractionResult.SUCCESS;
        }
        if (offer(level, be, stack)) {
            Transfer.consume(player, stack);
            while (!stack.isEmpty() && use(level, be, stack)) {
                Transfer.consume(player, stack);
            }
            be.changed();
            return InteractionResult.SUCCESS;
        }
        if (CompostValues.of(stack) != null) {
            return InteractionResult.SUCCESS;
        }
        return MachineClicks.refuse(stack);
    }

    /** An empty hand takes the finished result (one kind at a time) into the inventory. */
    private static boolean takeResult(ServerLevel level, BarrelBlockEntity be, Player player) {
        Drop d = be.state().takeResult();
        if (d == null) {
            return false;
        }
        for (ItemStack stack : Transfer.split(d)) {
            Transfer.spawn(level, be.getBlockPos(), stack, player);
        }
        be.changed();
        return true;
    }

    /** The bucket in hand turns into another (full into empty or the other way); creative mode keeps its stack. */
}
