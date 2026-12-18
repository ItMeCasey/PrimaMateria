package com.itmecasey.primamateria.dev;

import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.ModContent;
import com.itmecasey.primamateria.StateProps;
import com.itmecasey.primamateria.Settings;
import com.itmecasey.primamateria.barrel.BarrelLogic;
import com.itmecasey.primamateria.blockentity.AutoHammerBlockEntity;
import com.itmecasey.primamateria.blockentity.BarrelBlockEntity;
import com.itmecasey.primamateria.blockentity.CastingTrayBlockEntity;
import com.itmecasey.primamateria.blockentity.CrucibleBlockEntity;
import com.itmecasey.primamateria.blockentity.DriveBlockEntity;
import com.itmecasey.primamateria.blockentity.SieveBlockEntity;
import com.itmecasey.primamateria.data.Meshes;
import com.itmecasey.primamateria.sieve.SieveLogic;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Builds the pre-populated {@code Prima Materia Showcase} creative world when {@code PRIMAMATERIA_SHOTS=showcase}, placing live
 * sieves, drives, an auto hammer, barrels with crystals, heated crucibles pouring into casting trays, crushed blocks and stocked
 * supply chests, then saves cleanly and exits.
 */
final class ShowcaseTour {
    private ShowcaseTour() {
    }

    static void plan(int y) {
        buildCourtyard(y);

        // Equip player hotbar, set spawn point, save cleanly and quit
        ShotTour.then(8, () -> {
            ShotTour.server(
                    "item replace entity @p hotbar.0 with primamateria:diamond_hammer",
                    "item replace entity @p hotbar.1 with primamateria:copper_mesh",
                    "item replace entity @p hotbar.2 with primamateria:diamond_mesh",
                    "item replace entity @p hotbar.3 with minecraft:gravel 64",
                    "item replace entity @p hotbar.4 with primamateria:sieve 4",
                    "item replace entity @p hotbar.5 with primamateria:windup_drive 4",
                    "item replace entity @p hotbar.6 with primamateria:powered_drive 4",
                    "item replace entity @p hotbar.7 with primamateria:ingot_pattern 4",
                    "item replace entity @p hotbar.8 with primamateria:nugget_pattern 4",
                    "setworldspawn 0 " + y + " 0");
            ShotTour.moveTo(new Vec3(0.5, y + 1.62, -0.5), new Vec3(0.5, y + 0.6, 5.5));
            Minecraft.getInstance().player.getAbilities().flying = false;
            Minecraft.getInstance().player.onUpdateAbilities();
        });

        ShotTour.then(10, () -> ShotTour.server("save-all"));
        ShotTour.then(15, () -> ShotTour.quit(Minecraft.getInstance()));
    }

    static void planFps(int y) {
        buildCourtyard(y);

        ShotTour.then(6, () -> {
            Settings.set("client.animations", "full");
            ShotTour.moveTo(new Vec3(0.5, y + 5.5, -4.5), new Vec3(0.5, y + 0.8, 7.0));
            ShotTour.onServer(server -> keepMoving(server.overworld(), y));
        });
        ShotTour.shoot("showcase_fps_full", 30);
        ShotTour.then(2, () -> ShotTour.onServer(server -> keepMoving(server.overworld(), y)));
        ShotTour.measureLabel("showcase_full");

        ShotTour.then(4, () -> {
            ShotTour.onServer(server -> keepMoving(server.overworld(), y));
            Settings.set("client.animations", "reduced");
        });
        ShotTour.measureLabel("showcase_reduced");

        ShotTour.then(4, () -> {
            ShotTour.onServer(server -> keepMoving(server.overworld(), y));
            Settings.set("client.animations", "off");
        });
        ShotTour.measureLabel("showcase_off");

        ShotTour.then(4, () -> {
            Settings.set("client.animations", "full");
            ShotTour.moveTo(new Vec3(0.5, y + 5.5, -4.5), new Vec3(0.5, y + 0.8, -16.0));
        });
        ShotTour.measureLabel("empty_baseline");

        ShotTour.then(2, () -> Settings.set("client.animations", "full"));
        ShotTour.then(10, () -> ShotTour.quit(Minecraft.getInstance()));
    }

    private static void keepMoving(ServerLevel level, int y) {
        setupWindup(level, new BlockPos(-5, y, 2));
        setupWindup(level, new BlockPos(4, y, 2));
        setupFurnace(level, new BlockPos(-2, y, 2));
        setupFurnace(level, new BlockPos(6, y, 2));
        setupPowered(level, new BlockPos(1, y, 2));
        setupPowered(level, new BlockPos(8, y, 2));
        setupPowered(level, new BlockPos(-6, y, 7));

        if (level.getBlockEntity(new BlockPos(-6, y + 1, 7)) instanceof AutoHammerBlockEntity ah) {
            for (int i = 0; i < 8; i++) {
                ah.state().offer("minecraft:cobblestone");
            }
            ah.changed();
        }
        if (level.getBlockEntity(new BlockPos(-3, y, 7)) instanceof AutoHammerBlockEntity ah) {
            ah.state().offer("minecraft:cobblestone");
            ah.changed();
        }

        setupCrucibleAndTray(level, new BlockPos(-6, y, 11), new BlockPos(-5, y, 11),
                "primamateria:molten_copper", "primamateria:copper_dust", "primamateria:ingot_pattern", "minecraft:copper_ingot", 0);
        setupCrucibleAndTray(level, new BlockPos(-2, y, 11), new BlockPos(-1, y, 11),
                "primamateria:molten_iron", "primamateria:iron_dust", "primamateria:ingot_pattern", "minecraft:iron_ingot", 25);
        setupCrucibleAndTray(level, new BlockPos(2, y, 11), new BlockPos(3, y, 11),
                "primamateria:molten_gold", "primamateria:gold_dust", "primamateria:nugget_pattern", "minecraft:gold_nugget", 25);
    }

    private static void buildCourtyard(int y) {
        ShotTour.then(0, () -> {
            ShotTour.server(
                    "gamerule advance_time false",
                    "gamerule advance_weather false",
                    "gamerule spawn_mobs false",
                    "gamerule spawn_monsters false",
                    "gamerule fire_spread_radius_around_player 0",
                    "difficulty peaceful",
                    "time set noon",
                    "weather clear",
                    "kill @e[type=!player,type=!item]",
                    "clear @p");
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        });

        // Clean workshop courtyard pad
        ShotTour.then(4, () -> ShotTour.server(
                "fill -12 " + (y - 1) + " -7 12 " + (y - 1) + " 15 minecraft:smooth_stone",
                "fill -12 " + y + " -7 12 " + (y + 6) + " 15 minecraft:air",
                "fill -11 " + (y - 1) + " -6 11 " + (y - 1) + " -6 minecraft:stone_bricks",
                "fill -11 " + (y - 1) + " 14 11 " + (y - 1) + " 14 minecraft:stone_bricks",
                "fill -11 " + (y - 1) + " -6 -11 " + (y - 1) + " 14 minecraft:stone_bricks",
                "fill 11 " + (y - 1) + " -6 11 " + (y - 1) + " 14 minecraft:stone_bricks"));

        // Place station blocks
        ShotTour.then(6, () -> {
            // Station 1: Sieves & Drives (z = 2)
            ShotTour.server(
                    "setblock -8 " + y + " 2 primamateria:sieve",
                    "setblock -5 " + y + " 2 primamateria:windup_drive",
                    "setblock -5 " + (y + 1) + " 2 primamateria:sieve",
                    "setblock -6 " + (y + 1) + " 2 minecraft:hopper[facing=east]",
                    "setblock -2 " + y + " 2 primamateria:furnace_drive[lit=true]",
                    "setblock -2 " + (y + 1) + " 2 primamateria:sieve",
                    "setblock -3 " + (y + 1) + " 2 minecraft:hopper[facing=east]",
                    "setblock 1 " + y + " 2 primamateria:powered_drive[charge=4]",
                    "setblock 1 " + (y + 1) + " 2 primamateria:sieve",
                    "setblock 0 " + (y + 1) + " 2 minecraft:hopper[facing=east]",
                    "setblock 4 " + y + " 2 primamateria:windup_drive",
                    "setblock 6 " + y + " 2 primamateria:furnace_drive[lit=true]",
                    "setblock 8 " + y + " 2 primamateria:powered_drive[charge=4]");

            // Station 2: Auto Hammer (z = 7)
            ShotTour.server(
                    "setblock -6 " + y + " 7 primamateria:powered_drive[charge=4]",
                    "setblock -6 " + (y + 1) + " 7 primamateria:auto_hammer",
                    "setblock -7 " + (y + 1) + " 7 minecraft:hopper[facing=east]",
                    "setblock -3 " + y + " 7 primamateria:auto_hammer");

            // Station 3: Barrels & Crystals (z = 7)
            ShotTour.server(
                    "setblock 1 " + y + " 7 primamateria:wooden_barrel",
                    "setblock 3 " + y + " 7 primamateria:wooden_barrel",
                    "setblock 5 " + y + " 7 primamateria:clay_barrel",
                    "setblock 7 " + y + " 7 primamateria:clay_barrel");

            // Station 4: Crucibles over heat & Casting Trays (z = 11)
            ShotTour.server(
                    "setblock -6 " + (y - 1) + " 11 minecraft:magma_block",
                    "setblock -6 " + y + " 11 primamateria:crucible",
                    "setblock -5 " + y + " 11 primamateria:casting_tray",
                    "setblock -2 " + (y - 1) + " 11 minecraft:magma_block",
                    "setblock -2 " + y + " 11 primamateria:crucible",
                    "setblock -1 " + y + " 11 primamateria:casting_tray",
                    "setblock 2 " + (y - 1) + " 11 minecraft:magma_block",
                    "setblock 2 " + y + " 11 primamateria:crucible",
                    "setblock 3 " + y + " 11 primamateria:casting_tray",
                    "setblock 6 " + y + " 11 primamateria:casting_tray");

            // Station 5: Crushed blocks & Supply Chests (z = -3)
            ShotTour.server(
                    "setblock -6 " + y + " -3 primamateria:stone_meal",
                    "setblock -4 " + y + " -3 primamateria:scoria",
                    "setblock -2 " + y + " -3 primamateria:pale_sand",
                    "setblock 1 " + y + " -3 minecraft:chest[facing=south]",
                    "setblock 3 " + y + " -3 minecraft:chest[facing=south]",
                    "setblock 5 " + y + " -3 minecraft:chest[facing=south]");
        });

        // Stock block entities on the server thread
        ShotTour.then(8, () -> ShotTour.onServer(server -> {
            ServerLevel level = server.overworld();

            // Station 1 sieves & drives
            setupSieve(level, new BlockPos(-8, y, 2), "cloth_mesh", new ItemStack(Items.GRAVEL));
            setupWindup(level, new BlockPos(-5, y, 2));
            setupSieve(level, new BlockPos(-5, y + 1, 2), "copper_mesh", new ItemStack(Items.GRAVEL));
            stockHopper(level, new BlockPos(-6, y + 1, 2), Items.GRAVEL);

            setupFurnace(level, new BlockPos(-2, y, 2));
            setupSieve(level, new BlockPos(-2, y + 1, 2), "iron_mesh", new ItemStack(Items.GRAVEL));
            stockHopper(level, new BlockPos(-3, y + 1, 2), Items.GRAVEL);

            setupPowered(level, new BlockPos(1, y, 2));
            setupSieve(level, new BlockPos(1, y + 1, 2), "diamond_mesh", new ItemStack(ModContent.item(Ids.SCORIA)));
            stockHopper(level, new BlockPos(0, y + 1, 2), ModContent.item(Ids.SCORIA));

            setupWindup(level, new BlockPos(4, y, 2));
            setupFurnace(level, new BlockPos(6, y, 2));
            setupPowered(level, new BlockPos(8, y, 2));

            // Station 2 auto hammers
            setupPowered(level, new BlockPos(-6, y, 7));
            if (level.getBlockEntity(new BlockPos(-6, y + 1, 7)) instanceof AutoHammerBlockEntity ah) {
                ah.swapHammer(new ItemStack(ModContent.item("diamond_hammer")));
                for (int i = 0; i < 16; i++) {
                    ah.state().offer("minecraft:cobblestone");
                }
                ah.changed();
            }
            stockHopper(level, new BlockPos(-7, y + 1, 7), Items.COBBLESTONE);
            if (level.getBlockEntity(new BlockPos(-3, y, 7)) instanceof AutoHammerBlockEntity ah) {
                ah.swapHammer(new ItemStack(ModContent.item("iron_hammer")));
                ah.state().offer("minecraft:cobblestone");
                ah.changed();
            }

            // Station 3 barrels & crystals
            if (level.getBlockEntity(new BlockPos(1, y, 7)) instanceof BarrelBlockEntity b) {
                BarrelLogic.pour(level, b, "minecraft:water");
            }
            if (level.getBlockEntity(new BlockPos(3, y, 7)) instanceof BarrelBlockEntity b) {
                for (int i = 0; i < 8; i++) {
                    BarrelLogic.offer(level, b, new ItemStack(Items.APPLE));
                }
            }
            if (level.getBlockEntity(new BlockPos(5, y, 7)) instanceof BarrelBlockEntity b) {
                BarrelLogic.pour(level, b, "primamateria:brine");
                BarrelLogic.offer(level, b, new ItemStack(ModContent.item("quartz_seed")));
                BarrelLogic.offer(level, b, new ItemStack(ModContent.item("amethyst_seed")));
                BarrelLogic.offer(level, b, new ItemStack(ModContent.item("diamond_seed")));
                b.state().tick(300);
                b.changed();
            }
            if (level.getBlockEntity(new BlockPos(7, y, 7)) instanceof BarrelBlockEntity b) {
                BarrelLogic.pour(level, b, "minecraft:lava");
            }

            // Station 4 crucibles & casting trays
            setupCrucibleAndTray(level, new BlockPos(-6, y, 11), new BlockPos(-5, y, 11),
                    "primamateria:molten_copper", "primamateria:copper_dust", "primamateria:ingot_pattern", "minecraft:copper_ingot", 0);
            setupCrucibleAndTray(level, new BlockPos(-2, y, 11), new BlockPos(-1, y, 11),
                    "primamateria:molten_iron", "primamateria:iron_dust", "primamateria:ingot_pattern", "minecraft:iron_ingot", 25);
            setupCrucibleAndTray(level, new BlockPos(2, y, 11), new BlockPos(3, y, 11),
                    "primamateria:molten_gold", "primamateria:gold_dust", "primamateria:nugget_pattern", "minecraft:gold_nugget", 25);
            if (level.getBlockEntity(new BlockPos(6, y, 11)) instanceof CastingTrayBlockEntity tr) {
                tr.state().setPattern("primamateria:ingot_pattern");
                tr.changed();
            }

            // Station 5 supply chests
            fillChest(level, new BlockPos(1, y, -3), List.of(
                    stack("wooden_hammer", 1), stack("stone_hammer", 1), stack("copper_hammer", 1),
                    stack("iron_hammer", 1), stack("diamond_hammer", 1), stack("netherite_hammer", 1),
                    stack("cloth_mesh", 4), stack("copper_mesh", 4), stack("iron_mesh", 4),
                    stack("diamond_mesh", 4), stack("netherite_mesh", 4),
                    stack(Ids.INGOT_PATTERN, 8), stack(Ids.NUGGET_PATTERN, 8)));
            fillChest(level, new BlockPos(3, y, -3), List.of(
                    stack("quartz_seed", 8), stack("amethyst_seed", 8), stack("lapis_seed", 8),
                    stack("diamond_seed", 8), stack("emerald_seed", 8),
                    stack(Ids.COPPER_DUST, 32), stack(Ids.IRON_DUST, 32), stack(Ids.GOLD_DUST, 32), stack(Ids.SALT_DUST, 32),
                    stack(Ids.PLANT_FIBER, 32), stack(Ids.ROCK_CHIP, 32),
                    stack(Ids.RAW_CRUCIBLE, 8), stack(Ids.RAW_CASTING_TRAY, 8), stack(Ids.RAW_CLAY_BARREL, 8),
                    stack(Ids.BRINE_BUCKET, 1), stack("molten_copper_bucket", 1),
                    stack("molten_iron_bucket", 1), stack("molten_gold_bucket", 1)));
            fillChest(level, new BlockPos(5, y, -3), List.of(
                    stack(Ids.SIEVE, 4), stack(Ids.WINDUP_DRIVE, 4), stack(Ids.FURNACE_DRIVE, 4),
                    stack(Ids.POWERED_DRIVE, 4), stack(Ids.AUTO_HAMMER, 4), stack(Ids.WOODEN_BARREL, 4),
                    stack(Ids.CLAY_BARREL, 4), stack(Ids.CRUCIBLE, 4), stack(Ids.CASTING_TRAY, 4),
                    stack(Ids.STONE_MEAL, 64), stack(Ids.SCORIA, 64), stack(Ids.PALE_SAND, 64),
                    new ItemStack(Items.GRAVEL, 64), new ItemStack(Items.SAND, 64),
                    new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COAL_BLOCK, 64)));
        }));
    }

    private static void setupSieve(ServerLevel level, BlockPos pos, String meshKey, ItemStack input) {
        if (level.getBlockEntity(pos) instanceof SieveBlockEntity sieve) {
            Meshes.Mesh mesh = Meshes.get("primamateria:" + meshKey);
            if (mesh != null) {
                sieve.state().setMesh(mesh.item(), mesh.tier(), mesh.speed());
            } else {
                sieve.state().setMesh("primamateria:" + meshKey, 1, 1.0);
            }
            sieve.changed();
            SieveLogic.insert(level, sieve, input, null);
        }
    }

    private static void setupWindup(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DriveBlockEntity drive) {
            drive.state().wind(48);
            sync(level, pos, drive);
        }
    }

    private static void setupFurnace(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DriveBlockEntity drive) {
            drive.insertFuel(new ItemStack(Items.COAL_BLOCK, 64));
            drive.state().ignite(16000);
            BlockState now = level.getBlockState(pos);
            if (now.hasProperty(StateProps.LIT)) {
                level.setBlock(pos, now.setValue(StateProps.LIT, true), Block.UPDATE_ALL);
            }
            sync(level, pos, drive);
        }
    }

    private static void setupPowered(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DriveBlockEntity drive) {
            drive.receiveEnergy(10000, false);
            sync(level, pos, drive);
        }
    }

    private static void sync(ServerLevel level, BlockPos pos, DriveBlockEntity drive) {
        drive.setChanged();
        BlockState now = level.getBlockState(pos);
        level.sendBlockUpdated(pos, now, now, Block.UPDATE_ALL);
    }

    private static void stockHopper(ServerLevel level, BlockPos pos, Item item) {
        if (level.getBlockEntity(pos) instanceof HopperBlockEntity hopper) {
            for (int i = 0; i < hopper.getContainerSize(); i++) {
                hopper.setItem(i, new ItemStack(item, 64));
            }
            hopper.setChanged();
        }
    }

    private static void setupCrucibleAndTray(ServerLevel level, BlockPos cruciblePos, BlockPos trayPos, String fluid,
            String dustId, String patternId, String resultId, int coolTicks) {
        if (level.getBlockEntity(cruciblePos) instanceof CrucibleBlockEntity c) {
            c.state().fill(fluid, 2500);
            c.state().addSolid(dustId);
            c.changed();
        }
        if (level.getBlockEntity(trayPos) instanceof CastingTrayBlockEntity tr) {
            tr.state().setPattern(patternId);
            tr.state().fill(fluid, resultId, 1, 60);
            for (int i = 0; i < coolTicks; i++) {
                tr.state().tick();
            }
            tr.changed();
        }
    }

    private static void fillChest(ServerLevel level, BlockPos pos, List<ItemStack> items) {
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            for (int i = 0; i < items.size() && i < chest.getContainerSize(); i++) {
                chest.setItem(i, items.get(i));
            }
            chest.setChanged();
        }
    }

    private static ItemStack stack(String id, int count) {
        Item item = ModContent.item(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }
}
