package com.itmecasey.primamateria.blockentity;

import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.crucible.TrayState;
import com.itmecasey.primamateria.event.GameEvents;
import com.itmecasey.primamateria.fluid.FluidLook;
import com.itmecasey.primamateria.machine.LiveStacks;
import com.itmecasey.primamateria.machine.Stored;
import com.itmecasey.primamateria.recipe.CrucibleRecipes;
import com.itmecasey.primamateria.util.Transfer;
import com.itmecasey.primamateria.view.TrayView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One casting tray. A crucible against its side (or a bucket in a hand) pours into it, it cools, and then it holds the cast
 * item until a hand or a hopper takes it. It is a one-slot container that only gives items out.
 */
public class CastingTrayBlockEntity extends BlockEntity implements com.itmecasey.primamateria.view.ViewProvider, com.itmecasey.primamateria.anim.MachineViewSource, WorldlyContainer, Stored {
    private final TrayState state = new TrayState();
    private boolean dirty;
    private final LiveStacks results = new LiveStacks(1, new LiveStacks.Slots() {
        @Override
        public String item(int slot) {
            return state.done() ? state.result() : "";
        }

        @Override
        public int count(int slot) {
            return state.done() ? state.count() : 0;
        }

        @Override
        public void set(int slot, String item, int count) {
            // The fluid stays with the result, so putting a stack back leaves the tray as it was.
            state.restore(TrayView.Stage.DONE.ordinal(), state.fluid(), item, count, Math.max(1, state.cool()), state.ticks(), state.pattern());
            dirty = true;
            setChanged();
        }
    });

    public CastingTrayBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModContent.TRAY_BE, pos, blockState);
    }

    public TrayState state() {
        results.absorb();
        return state;
    }

    /** The picture the renderer and the viewers need. */
    public TrayView view() {
        return new TrayView(state.fluid(), FluidLook.color(state.fluid()), state.stage(), state.progress(), state.result(), state.pattern());
    }

    public void changed() {
        dirty = false;
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState now = getBlockState();
            level.sendBlockUpdated(worldPosition, now, now, Block.UPDATE_ALL);
        }
    }

    /** Starts a cast of {@code count} items (a crucible pours one, a bucket pours as many as it holds). */
    public boolean pour(String fluid, CrucibleRecipes.Cast cast, int count) {
        boolean ok = state.fill(fluid, cast.result(), count, cast.time(), cast.consumePattern());
        if (ok) {
            changed();
        }
        return ok;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, CastingTrayBlockEntity be) {
        if (level instanceof ServerLevel serverLevel) {
            be.tick(serverLevel);
        }
    }

    /** One server tick of cooling. Public so tests can run it directly. */
    public void tick(ServerLevel serverLevel) {
        results.absorb();
        if (dirty) {
            changed();
        }
        if (state.stage() == TrayView.Stage.EMPTY || state.done()) {
            return;
        }
        TrayView.Stage before = state.stage();
        TrayState.Cast cast = state.tick();
        if (cast != null) {
            GameEvents.CAST.fire(new GameEvents.Cast(
                    new GameEvents.Where(serverLevel, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), null),
                    cast.fluid(), cast.result(), cast.count()));
            changed();
        } else if (state.stage() != before) {
            changed();
        }
    }

    /** What breaking the tray drops besides itself: the finished cast and any fitted pattern. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState blockState) {
        super.preRemoveSideEffects(pos, blockState);
        if (level instanceof ServerLevel serverLevel) {
            if (state.done()) {
                ItemStack stack = Transfer.stackOf(state.result(), state.count());
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                }
                state.reset();
            }
            if (state.hasPattern()) {
                ItemStack pat = Transfer.stackOf(state.clearPattern(), 1);
                if (!pat.isEmpty()) {
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, pat);
                }
            }
        }
    }

    // ---- saving ----

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        results.absorb();
        output.putInt("Stage", state.stage().ordinal());
        output.putString("Fluid", state.fluid());
        output.putString("Result", state.result());
        output.putInt("Count", state.count());
        output.putInt("Cool", state.cool());
        output.putInt("Ticks", state.ticks());
        output.putString("Pattern", state.pattern());
        output.putBoolean("UsesPattern", state.usesPattern());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        state.restore(input.getIntOr("Stage", 0), input.getStringOr("Fluid", ""), input.getStringOr("Result", ""), input.getIntOr("Count", 0),
                input.getIntOr("Cool", 1), input.getIntOr("Ticks", 0), input.getStringOr("Pattern", ""));
        state.restoreUsesPattern(input.getBooleanOr("UsesPattern", false));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- hoppers: items come out, nothing goes in ----

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean hasStored() {
        return state().done() || (state.stage() == TrayView.Stage.EMPTY && state.hasPattern());
    }

    @Override
    public ItemStack takeStored() {
        ItemStack out = ItemStack.EMPTY;
        if (state().done()) {
            String item = state.result();
            out = Transfer.stackOf(item, state.removeCount(state.count()));
        } else if (state.stage() == TrayView.Stage.EMPTY && state.hasPattern()) {
            out = Transfer.stackOf(state.clearPattern(), 1);
        }
        changed();
        return out;
    }

    @Override
    public boolean isEmpty() {
        return !state().done();
    }

    @Override
    public ItemStack getItem(int slot) {
        return results.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return results.take(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return results.take(slot, Integer.MAX_VALUE);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        results.set(slot, stack);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public void clearContent() {
        state.reset();
    }

    @Override
    public boolean stillValid(Player player) {
        return false;
    }

    @Override
    public int[] getSlotsForFace(Direction face) {
        return new int[] {0};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
        return slot == 0 && state().done();
    }

    // ---- renderer access ----

    private Object machineViewCache;
    private long machineViewTick = Long.MIN_VALUE;
    private Object renderCacheField;

    /** The view record the machine renderer reads: rebuilt at most once per game tick, never per frame. */
    public Object machineView() {
        long now = level == null ? 0L : level.getGameTime();
        if (machineViewCache == null || now != machineViewTick) {
            machineViewCache = view();
            machineViewTick = now;
        }
        return machineViewCache;
    }

    public Object renderCache() {
        return renderCacheField;
    }

    public void renderCache(Object cache) {
        this.renderCacheField = cache;
    }
}
