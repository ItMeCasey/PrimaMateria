package com.itmecasey.primamateria.blockentity;

import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.Settings;
import com.itmecasey.primamateria.barrel.BarrelLogic;
import com.itmecasey.primamateria.barrel.BarrelState;
import com.itmecasey.primamateria.block.BarrelBlock;
import com.itmecasey.primamateria.event.GameEvents;
import com.itmecasey.primamateria.machine.LiveStacks;
import com.itmecasey.primamateria.machine.Stored;
import com.itmecasey.primamateria.sift.Drop;
import com.itmecasey.primamateria.util.Transfer;
import com.itmecasey.primamateria.view.BarrelView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The data of one barrel (wooden or clay): its fluid or compost, what it is working on and what waits to be taken. It is also a
 * container: slot 0 takes one item from above or the sides and the barrel uses it on the next tick, the slots after it hold the
 * finished results, which come out at the bottom.
 */
public class BarrelBlockEntity extends BlockEntity implements com.itmecasey.primamateria.view.ViewProvider, com.itmecasey.primamateria.anim.MachineViewSource, WorldlyContainer, Stored {
    private final BarrelState state;
    private long lastTick = -1;
    private boolean dirty;
    /** How many results have a slot; more wait behind them. */
    public static final int RESULT_SLOTS = 9;
    /** An item a hopper or pipe put in that the barrel has not used yet. */
    private ItemStack waiting = ItemStack.EMPTY;
    private final LiveStacks results = new LiveStacks(RESULT_SLOTS, new LiveStacks.Slots() {
        @Override
        public String item(int slot) {
            Drop d = state.resultAt(slot);
            return d == null ? "" : d.item();
        }

        @Override
        public int count(int slot) {
            Drop d = state.resultAt(slot);
            return d == null ? 0 : d.count();
        }

        @Override
        public void set(int slot, String item, int count) {
            state.setResultAt(slot, item, count);
            lazyChanged();
        }
    });

    public BarrelBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModContent.BARREL_BE, pos, blockState);
        this.state = new BarrelState(blockState.getBlock() instanceof BarrelBlock b && b.heatproof());
    }

    public BarrelState state() {
        results.absorb();
        return state;
    }

    /** The picture the renderer and the viewers need. */
    public BarrelView view() {
        Drop result = state.peekResult();
        boolean compost = state.contents() == BarrelView.Contents.COMPOST;
        return new BarrelView(state.heatproof(), state.contents(), state.fluid(), compost ? state.compost() : state.amount(),
                state.color(), state.stage(), state.stageProgress(), state.soakItem(), result == null ? "" : result.item(),
                state.crystalViews(), pendingViews());
    }

    /** Every finished item waiting, with the same kinds added together. */
    private java.util.List<BarrelView.Pending> pendingViews() {
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (Drop d : state.pending()) {
            counts.merge(d.item(), d.count(), Integer::sum);
        }
        java.util.List<BarrelView.Pending> out = new java.util.ArrayList<>();
        counts.forEach((item, count) -> out.add(new BarrelView.Pending(item, count)));
        return out;
    }

    /** Saves and sends the new data to nearby players. */
    public void changed() {
        setChanged();
        dirty = false;
        if (level != null && !level.isClientSide()) {
            BlockState now = getBlockState();
            level.sendBlockUpdated(worldPosition, now, now, 3);
            level.updateNeighbourForOutputSignal(worldPosition, now.getBlock());
        }
    }

    /** A change that need not reach players at once (dew, a hopper taking a result): sent with the next periodic update. */
    private void lazyChanged() {
        setChanged();
        dirty = true;
    }

    /** Fires the finished-recipe event for each recipe that just finished. */
    public void fire(ServerLevel serverLevel, java.util.List<BarrelState.Finished> done) {
        for (BarrelState.Finished f : done) {
            BlockPos p = getBlockPos();
            if ("composting".equals(f.family()) && com.itmecasey.primamateria.Settings.soundEnabled("barrel")) {
                serverLevel.playSound(null, p, net.minecraft.sounds.SoundEvents.GRAVEL_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            GameEvents.BARREL_FINISHED.fire(new GameEvents.BarrelFinished(new GameEvents.Where(serverLevel, p.getX(), p.getY(), p.getZ(), null),
                    f.family(), f.recipeId(), f.result(), f.count()));
        }
    }

    /** Server tick. A working barrel ticks every tick; an idle one only looks for dew every 8 ticks. */
    public static void serverTick(Level level, BlockPos pos, BlockState blockState, BarrelBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        be.settle(serverLevel);
        long now = level.getGameTime();
        boolean busy = be.state.busy();
        if (!busy && (now & 7L) != 0L) {
            return;
        }
        int dt = be.lastTick < 0 ? 1 : (int) Math.max(1, Math.min(now - be.lastTick, 1000));
        be.lastTick = now;
        boolean changed = false;
        if (busy) {
            java.util.List<BarrelState.Finished> done = be.state.tick(dt);
            if (!done.isEmpty()) {
                be.fire(serverLevel, done);
                changed = true;
            }
        }
        be.dewTick(serverLevel, dt);
        if (changed) {
            be.changed();
        } else if (be.dirty && (now % 20L == 0L || (now & 7L) == 0L && !busy)) {
            be.changed();
        } else if (busy && now % 20L == 0L) {
            be.changed();
        }
    }

    /** Rain and dew for {@code dt} ticks: a barrel with open sky above it gains water. Returns the mB that came in. */
    public int dewTick(ServerLevel serverLevel, int dt) {
        int perMb = Settings.getInt("barrel.dew_ticks_per_mb");
        BlockPos above = worldPosition.above();
        if (perMb <= 0 || state.amount() >= BarrelState.CAPACITY || !openSky(serverLevel, above)) {
            return 0;
        }
        int added = state.dew(dt, perMb, serverLevel.isRainingAt(above), Settings.getInt("barrel.rain_multiplier"));
        if (added > 0) {
            lazyChanged();
        }
        return added;
    }

    /** True when nothing stops rain and dew from reaching {@code above} (a roof, a ceiling, a dimension without sky). */
    private static boolean openSky(ServerLevel serverLevel, BlockPos above) {
        return serverLevel.dimensionType().hasSkyLight()
                && serverLevel.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, above.getX(), above.getZ()) <= above.getY();
    }

    /** What breaking the barrel drops: the finished results (the contents are lost, like a broken cauldron). */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState blockState) {
        super.preRemoveSideEffects(pos, blockState);
        if (level instanceof ServerLevel serverLevel) {
            if (!waiting.isEmpty()) {
                Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, waiting);
                waiting = ItemStack.EMPTY;
            }
            results.absorb();
            Drop d;
            while ((d = state.takeResult()) != null) {
                for (ItemStack stack : Transfer.split(d)) {
                    Containers.dropItemStack(serverLevel, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                }
            }
        }
    }

    // ---- saving ----

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Barrel", state().save());
        output.store("Waiting", ItemStack.OPTIONAL_CODEC, waiting);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        state.load(input.getStringOr("Barrel", ""));
        results.forget();
        waiting = input.read("Waiting", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- the item slots ----

    private static final int[] ALL = java.util.stream.IntStream.rangeClosed(0, RESULT_SLOTS).toArray();
    private static final int[] OUTPUT = java.util.stream.IntStream.rangeClosed(1, RESULT_SLOTS).toArray();

    /** Uses the item a hopper or pipe put in, and moves the results up when a slot was emptied. */
    public void settle(ServerLevel serverLevel) {
        results.absorb();
        results.forget();
        state.closeGaps();
        if (!waiting.isEmpty() && BarrelLogic.offer(serverLevel, this, waiting)) {
            waiting.shrink(1);
            setChanged();
        }
    }

    @Override
    public boolean hasStored() {
        return !waiting.isEmpty() || state().hasResult();
    }

    @Override
    public ItemStack takeStored() {
        ItemStack out = waiting;
        waiting = ItemStack.EMPTY;
        Drop first = out.isEmpty() ? state().peekResult() : null;
        if (first != null) {
            Drop taken = state.takeResult(Math.max(1, Transfer.stackOf(first.item(), 1).getMaxStackSize()));
            out = Transfer.stackOf(taken.item(), taken.count());
        }
        changed();
        return out;
    }

    @Override
    public int getContainerSize() {
        return 1 + RESULT_SLOTS;
    }

    @Override
    public boolean isEmpty() {
        return waiting.isEmpty() && !state().hasResult();
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot == 0 ? waiting : results.get(slot - 1);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot > 0) {
            return results.take(slot - 1, amount);
        }
        return amount < 1 ? ItemStack.EMPTY : removeItemNoUpdate(0);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (slot > 0) {
            return results.take(slot - 1, Integer.MAX_VALUE);
        }
        ItemStack out = waiting;
        waiting = ItemStack.EMPTY;
        return out;
    }

    /** Only stored here: a pipe may be trying the move out and put the old stack back. The next tick uses it. */
    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot == 0) {
            waiting = stack;
            setChanged();
        } else {
            results.set(slot - 1, stack);
        }
    }

    /** How much goes in at a time; a result slot can hold more. */
    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && waiting.isEmpty() && level instanceof ServerLevel serverLevel && BarrelLogic.accepts(serverLevel, this, stack);
    }

    @Override
    public void clearContent() {
        waiting = ItemStack.EMPTY;
        for (int i = 0; i < RESULT_SLOTS; i++) {
            results.set(i, ItemStack.EMPTY);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return false;
    }

    @Override
    public int[] getSlotsForFace(Direction face) {
        return face == Direction.DOWN ? OUTPUT : ALL;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
        return slot == 0 && face != Direction.DOWN && canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
        return slot >= 1;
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

    public static volatile java.util.function.BiConsumer<Level, BlockPos> onClientRemove;

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide() && onClientRemove != null) {
            onClientRemove.accept(level, worldPosition);
        }
    }
}
