package com.itmecasey.primamateria.dev;

import com.itmecasey.barelycore.api.compat.BarelyCoreItemStorage;
import com.itmecasey.barelycore.api.compat.BarelyCoreTransfers;
import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.barrel.BarrelLogic;
import com.itmecasey.primamateria.blockentity.AutoHammerBlockEntity;
import com.itmecasey.primamateria.blockentity.BarrelBlockEntity;
import com.itmecasey.primamateria.blockentity.CrucibleBlockEntity;
import com.itmecasey.primamateria.blockentity.DriveBlockEntity;
import com.itmecasey.primamateria.blockentity.SieveBlockEntity;
import com.itmecasey.primamateria.machine.Stored;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Server checks of the machines as storage: what other mods see through the loader, real hoppers, and the clicks. */
final class StorageSelfTest {
    private StorageSelfTest() {
    }

    private static BlockEntity place(ServerLevel level, BlockPos pos, String id) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, ModContent.block(id).defaultBlockState());
        return level.getBlockEntity(pos);
    }

    private static int held(BarelyCoreItemStorage storage, Item item) {
        int n = 0;
        for (int i = 0; storage != null && i < storage.size(); i++) {
            if (storage.getStack(i).is(item)) {
                n += storage.getStack(i).getCount();
            }
        }
        return n;
    }

    private static int held(Container c, Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (c.getItem(i).is(item)) {
                n += c.getItem(i).getCount();
            }
        }
        return n;
    }

    /** What a pipe does: ask, put 64 in, look, and be refused more. Returns a text that starts with "ok" when all of it works. */
    private static String pipe(ServerLevel level, BlockPos pos, Item item, int room) {
        BarelyCoreItemStorage side = BarelyCoreTransfers.items(level, pos, Direction.NORTH);
        if (side == null) {
            return "no storage";
        }
        int asked = 64 - side.insert(new ItemStack(item, 64), true).getCount();
        int before = held(side, item);
        int put = 64 - side.insert(new ItemStack(item, 64), false).getCount();
        int after = held(side, item);
        int more = 64 - side.insert(new ItemStack(item, 64), true).getCount();
        int wrong = 64 - side.insert(new ItemStack(Items.STICK, 64), true).getCount();
        boolean ok = asked == room && before == 0 && put == room && after == room && more == 0 && wrong == 0;
        return (ok ? "ok" : "wrong") + ": asked " + asked + ", before " + before + ", put " + put + ", after " + after + ", more " + more + ", sticks " + wrong;
    }

    private static InteractionResult use(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, hit);
    }

    /** A sneaking use click through the game's own click code, with whatever is in the hand. */
    private static void sneak(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setShiftKeyDown(true);
        try {
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        } catch (NullPointerException e) {
            // the stack leaves the machine before it reaches the player, whose inventory needs a connection
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    private static boolean full(ItemStack stack, Item item, int count) {
        return stack.is(item) && stack.getCount() == count;
    }

    /** The clay bucket on the ground and in the machines, a cast that uses up its pattern, and where sifted leftovers land. */
    private static void packFixes(ServerLevel level, ServerPlayer player, BlockPos base) {
        Item clay = ModContent.item(Ids.CLAY_BUCKET);
        Item clayWater = ModContent.item(Ids.CLAY_WATER_BUCKET);
        Item clayLava = ModContent.item(Ids.CLAY_LAVA_BUCKET);
        BlockPos barrelPos = base.offset(0, 0, 6);
        BarrelBlockEntity barrel = (BarrelBlockEntity) place(level, barrelPos, Ids.CLAY_BARREL);
        use(level, barrelPos, player, new ItemStack(clayWater));
        boolean poured = barrel.state().amount() == 1000 && player.getMainHandItem().is(clay);
        use(level, barrelPos, player, player.getMainHandItem());
        SelfTest.verdict("clay_bucket_fills_and_empties_a_barrel", poured && barrel.state().amount() == 0 && player.getMainHandItem().is(clayWater),
                "hand " + player.getMainHandItem() + ", barrel " + barrel.state().amount());
        SelfTest.verdict("clay_bucket_refuses_molten_metal", !com.itmecasey.primamateria.fluid.ItemFluids.canFillWith(new ItemStack(clay), "primamateria:molten_iron")
                && com.itmecasey.primamateria.fluid.ItemFluids.canFillWith(new ItemStack(clay), "minecraft:lava"), "water and lava only");

        BlockPos floor = base.offset(4, -1, 6);
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        player.setPos(floor.getX() + 0.5, floor.getY() + 2, floor.getZ() + 0.5);
        player.setXRot(90F);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(clayLava));
        InteractionResult out = clayLava.use(level, player, InteractionHand.MAIN_HAND);
        boolean lava = level.getBlockState(floor.above()).is(Blocks.LAVA);
        ItemStack empty = out instanceof InteractionResult.Success s && s.heldItemTransformedTo() != null ? s.heldItemTransformedTo() : ItemStack.EMPTY;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(clay));
        InteractionResult in = clay.use(level, player, InteractionHand.MAIN_HAND);
        ItemStack back = in instanceof InteractionResult.Success s && s.heldItemTransformedTo() != null ? s.heldItemTransformedTo() : ItemStack.EMPTY;
        SelfTest.verdict("clay_bucket_pours_and_scoops_in_the_world", lava && empty.is(clay) && back.is(clayLava) && level.getBlockState(floor.above()).isAir(),
                "lava " + lava + ", then " + empty + ", then " + back);

        BlockPos trayPos = base.offset(8, 0, 6);
        var tray = (com.itmecasey.primamateria.blockentity.CastingTrayBlockEntity) place(level, trayPos, Ids.CASTING_TRAY);
        tray.state().setPattern("primamateria:copper_mesh");
        tray.pour("primamateria:molten_iron", new com.itmecasey.primamateria.recipe.CrucibleRecipes.Cast("primamateria:iron_mesh", 500, 5, true), 1);
        for (int i = 0; i < 60; i++) {
            tray.tick(level);
        }
        SelfTest.verdict("a_cast_can_use_up_its_pattern", tray.getItem(0).is(ModContent.item("iron_mesh")) && !tray.state().hasPattern(), String.valueOf(tray.getItem(0)));

        BlockPos sievePos = base.offset(12, 0, 6);
        level.setBlockAndUpdate(sievePos.below(), Blocks.STONE.defaultBlockState());
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(sievePos).inflate(2);
        level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around).forEach(net.minecraft.world.entity.Entity::discard);
        com.itmecasey.primamateria.util.Transfer.spawn(level, sievePos, new ItemStack(Items.SAND), null);
        var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around);
        SelfTest.verdict("leftovers_never_land_inside_the_floor", items.size() == 1 && items.get(0).getY() > sievePos.getY() + 1, items.toString());
        items.forEach(net.minecraft.world.entity.Entity::discard);

        var gravel = com.itmecasey.primamateria.recipe.PrimaRecipes.siftsFor(level.recipeAccess(), new ItemStack(Items.GRAVEL)).drops();
        java.util.List<String> early = gravel.stream().filter(d -> d.meshMin() < 3)
                .map(d -> d.item()).filter(i -> i.equals("minecraft:diamond") || i.equals("minecraft:emerald") || i.equals("minecraft:amethyst_shard")
                        || i.equals("primamateria:gold_dust")).toList();
        SelfTest.verdict("coarse_meshes_find_no_gems_or_gold", early.isEmpty() && gravel.size() > 20, early.toString());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    static void run(MinecraftServer server, ServerLevel level) {
        ServerPlayer player = SelfTest.testPlayer(server, level, "storagetest");
        BlockPos base = SelfTest.area(level, 9);
        packFixes(level, player, base);

        // ---- what a pipe sees and does ----
        BlockPos sievePos = base;
        SieveBlockEntity sieve = (SieveBlockEntity) place(level, sievePos, Ids.SIEVE);
        use(level, sievePos, player, new ItemStack(ModContent.item("iron_mesh")));
        String text = pipe(level, sievePos, Items.GRAVEL, 1);
        SelfTest.verdict("a_pipe_fills_a_sieve", text.startsWith("ok"), text);
        sieve.settle(level);
        SelfTest.verdict("the_sieve_uses_what_the_pipe_put_in", sieve.state().filled() && held(sieve, Items.GRAVEL) == 1, sieve.state().block());

        BlockPos hammerPos = base.offset(4, 0, 0);
        AutoHammerBlockEntity hammer = (AutoHammerBlockEntity) place(level, hammerPos, Ids.AUTO_HAMMER);
        text = pipe(level, hammerPos, Items.COBBLESTONE, 16);
        SelfTest.verdict("a_pipe_fills_an_auto_hammer", text.startsWith("ok") && hammer.state().queued() == 16, text);

        BlockPos cruciblePos = base.offset(8, 0, 0);
        CrucibleBlockEntity crucible = (CrucibleBlockEntity) place(level, cruciblePos, Ids.CRUCIBLE);
        text = pipe(level, cruciblePos, Items.COBBLESTONE, 4);
        SelfTest.verdict("a_pipe_fills_a_crucible", text.startsWith("ok") && crucible.state().solidCount() == 4, text);

        BlockPos barrelPos = base.offset(12, 0, 0);
        BarrelBlockEntity barrel = (BarrelBlockEntity) place(level, barrelPos, Ids.WOODEN_BARREL);
        text = pipe(level, barrelPos, Items.APPLE, 1);
        barrel.settle(level);
        SelfTest.verdict("a_pipe_feeds_a_barrel", text.startsWith("ok") && barrel.state().compost() == 100 && barrel.isEmpty(),
                text + ", compost " + barrel.state().compost());

        BlockPos drivePos = base.offset(16, 0, 0);
        DriveBlockEntity drive = (DriveBlockEntity) place(level, drivePos, Ids.FURNACE_DRIVE);
        text = pipe(level, drivePos, Items.COAL, 64);
        SelfTest.verdict("a_pipe_fuels_a_furnace_drive", text.startsWith("ok"), text);

        // ---- trying is not doing: an insert put back leaves the machine as it was ----
        BlockPos trialPos = base.offset(20, 0, 0);
        SieveBlockEntity trial = (SieveBlockEntity) place(level, trialPos, Ids.SIEVE);
        use(level, trialPos, player, new ItemStack(ModContent.item("iron_mesh")));
        trial.setItem(0, new ItemStack(Items.GRAVEL));
        trial.setItem(0, ItemStack.EMPTY);
        trial.settle(level);
        SelfTest.verdict("an_insert_that_is_taken_back_leaves_nothing", trial.isEmpty() && !trial.state().filled(), "empty");

        // ---- results leave through the bottom, to a pipe and to a hopper ----
        BlockPos resultPos = base.offset(24, 1, 0);
        level.setBlockAndUpdate(resultPos.below(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(resultPos.below(), Blocks.HOPPER.defaultBlockState());
        BarrelBlockEntity results = (BarrelBlockEntity) place(level, resultPos, Ids.WOODEN_BARREL);
        results.state().setResultAt(0, "minecraft:clay", 3);
        results.state().setResultAt(1, "minecraft:diamond", 2);
        BarelyCoreItemStorage bottom = BarelyCoreTransfers.items(level, resultPos, Direction.DOWN);
        int seen = held(bottom, Items.CLAY) * 10 + held(bottom, Items.DIAMOND);
        int clayAt = -1;
        for (int i = 0; bottom != null && i < bottom.size(); i++) {
            clayAt = bottom.getStack(i).is(Items.CLAY) ? i : clayAt;
        }
        ItemStack tried = bottom == null ? ItemStack.EMPTY : bottom.extract(clayAt, 2, true).copy();
        int kept = held(results, Items.CLAY);
        ItemStack taken = bottom == null ? ItemStack.EMPTY : bottom.extract(clayAt, 2, false).copy();
        SelfTest.verdict("a_pipe_takes_results_from_below", seen == 32 && full(tried, Items.CLAY, 2) && kept == 3 && full(taken, Items.CLAY, 2)
                && held(results, Items.CLAY) == 1, "seen " + seen + ", took " + taken + ", left " + held(results, Items.CLAY));
        HopperBlockEntity hopper = (HopperBlockEntity) level.getBlockEntity(resultPos.below());
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            hopper.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        boolean moved = HopperBlockEntity.suckInItems(level, hopper);
        SelfTest.verdict("a_full_hopper_loses_and_copies_nothing", !moved && held(results, Items.CLAY) == 1 && held(results, Items.DIAMOND) == 2,
                "clay " + held(results, Items.CLAY) + ", diamonds " + held(results, Items.DIAMOND));
        hopper.clearContent();
        for (int i = 0; i < 5; i++) {
            HopperBlockEntity.suckInItems(level, hopper);
            results.settle(level);
        }
        SelfTest.verdict("a_hopper_empties_the_results", held(hopper, Items.CLAY) == 1 && held(hopper, Items.DIAMOND) == 2 && results.isEmpty()
                && !results.state().hasResult(), "clay " + held(hopper, Items.CLAY) + ", diamonds " + held(hopper, Items.DIAMOND));

        // ---- a use click puts in as many as fit and never places a block the machine refuses ----
        hammer = (AutoHammerBlockEntity) place(level, hammerPos, Ids.AUTO_HAMMER);
        ItemStack cobble = new ItemStack(Items.COBBLESTONE, 64);
        use(level, hammerPos, player, cobble);
        SelfTest.verdict("a_click_fills_the_auto_hammer", hammer.state().queued() == 16 && cobble.getCount() == 48, "left " + cobble.getCount());
        crucible = (CrucibleBlockEntity) place(level, cruciblePos, Ids.CRUCIBLE);
        cobble = new ItemStack(Items.COBBLESTONE, 64);
        use(level, cruciblePos, player, cobble);
        SelfTest.verdict("a_click_fills_the_crucible", crucible.state().solidCount() == 4 && cobble.getCount() == 60, "left " + cobble.getCount());
        barrel = (BarrelBlockEntity) place(level, barrelPos, Ids.WOODEN_BARREL);
        ItemStack apples = new ItemStack(Items.APPLE, 64);
        use(level, barrelPos, player, apples);
        SelfTest.verdict("a_click_fills_the_barrel", barrel.state().maturing() && apples.getCount() == 54, "left " + apples.getCount());

        StringBuilder wrong = new StringBuilder();
        String[] ids = {Ids.SIEVE, Ids.AUTO_HAMMER, Ids.CRUCIBLE, Ids.CASTING_TRAY, Ids.WOODEN_BARREL, Ids.CLAY_BARREL, Ids.FURNACE_DRIVE};
        for (String id : ids) {
            BlockPos pos = base.offset(28, 0, 0);
            place(level, pos, id);
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
            for (ItemStack refused : new ItemStack[] {new ItemStack(Items.BEDROCK), new ItemStack(Items.HOPPER)}) {
                boolean hopperItem = refused.is(Items.HOPPER);
                InteractionResult result = use(level, pos, player, refused);
                // PASS lets the game place the block, anything else stops it
                if ((result == InteractionResult.PASS) != hopperItem) {
                    wrong.append(id).append(' ').append(refused).append(' ').append(result).append("; ");
                }
            }
        }
        SelfTest.verdict("a_refused_block_is_not_placed_but_a_hopper_is", wrong.isEmpty(), wrong.isEmpty() ? ids.length + " machines" : wrong.toString());

        // ---- a sneaking click takes one stack at a time until the machine is empty ----
        hammer.swapHammer(new ItemStack(ModContent.item("stone_hammer")));
        hammer.state().setBlock(15, "minecraft:gravel");
        ItemStack first = hammer.takeStored();
        ItemStack second = hammer.takeStored();
        ItemStack third = hammer.takeStored();
        SelfTest.verdict("the_auto_hammer_empties_stack_by_stack", full(first, Items.GRAVEL, 1) && full(second, Items.COBBLESTONE, 15)
                && full(third, ModContent.item("stone_hammer"), 1) && !hammer.hasStored(), first + ", " + second + ", " + third);
        SelfTest.verdict("the_crucible_empties_in_one", full(crucible.takeStored(), Items.COBBLESTONE, 4) && !crucible.hasStored(), "4 cobblestone");
        sneak(level, sievePos, player, ItemStack.EMPTY);
        boolean blockOut = !sieve.state().filled() && sieve.state().hasMesh();
        sneak(level, sievePos, player, new ItemStack(Items.COBBLESTONE, 5));
        SelfTest.verdict("sneaking_takes_the_block_and_then_the_mesh", blockOut && !sieve.state().hasMesh() && !sieve.hasStored()
                && level.getBlockState(sievePos.above()).isAir(), "block first " + blockOut);
        drive.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        SelfTest.verdict("a_drive_gives_its_buffer_and_then_its_fuel", full(((Stored) drive).takeStored(), Items.IRON_INGOT, 7)
                && full(drive.takeStored(), Items.COAL, 64) && !drive.hasStored(), "7 iron, 64 coal");

        // ---- taking a block back out does not roll new finds ----
        SieveBlockEntity again = (SieveBlockEntity) place(level, sievePos, Ids.SIEVE);
        use(level, sievePos, player, new ItemStack(ModContent.item("iron_mesh")));
        use(level, sievePos, player, new ItemStack(Items.GRAVEL));
        String drops = again.state().drops().toString();
        again.takeStored();
        use(level, sievePos, player, new ItemStack(Items.GRAVEL));
        SelfTest.verdict("a_block_put_back_gives_the_same_finds", again.state().filled() && drops.equals(again.state().drops().toString()), drops);
    }
}
