package com.itmecasey.primamateria;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The selection and collision shape of every model block, matched tightly to the block models in {@code branding/models}.
 */
public final class ModShapes {
    public static final VoxelShape SIEVE = Shapes.or(
            Block.box(0.5, 0, 0.5, 3.5, 13, 3.5), Block.box(12.5, 0, 0.5, 15.5, 13, 3.5),
            Block.box(0.5, 0, 12.5, 3.5, 13, 15.5), Block.box(12.5, 0, 12.5, 15.5, 13, 15.5),
            Block.box(1, 10, 1, 15, 13, 15), Block.box(3.5, 10, 3.5, 12.5, 15.5, 12.5));
    public static final VoxelShape WOODEN_BARREL = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 16, 14.5));
    public static final VoxelShape CLAY_BARREL = WOODEN_BARREL;
    public static final VoxelShape CRUCIBLE = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 11.5, 14.5),
            Block.box(2, 11.5, 2, 14, 14.5, 14),
            Block.box(0.5, 9.5, 6.5, 15.5, 11, 9.5),
            Block.box(6.5, 9.5, 0.5, 9.5, 11, 15.5));
    public static final VoxelShape CASTING_TRAY = Block.box(1, 0, 1, 15, 4.5, 15);
    public static final VoxelShape WINDUP_DRIVE = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 12.5, 14.5),
            Block.box(6.5, 12.5, 6.5, 9.5, 14, 9.5),
            Block.box(7.5, 14, 7.5, 8.5, 16, 8.5),
            Block.box(14.5, 4, 6, 16, 9, 10));
    public static final VoxelShape FURNACE_DRIVE = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 12, 14.5),
            Block.box(6.5, 12, 6.5, 9.5, 14.5, 9.5),
            Block.box(7.5, 14.5, 7.5, 8.5, 16, 8.5));
    public static final VoxelShape POWERED_DRIVE = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 12.5, 14.5),
            Block.box(6.5, 12.5, 6.5, 9.5, 14, 9.5),
            Block.box(7.5, 14, 7.5, 8.5, 16, 8.5));
    public static final VoxelShape AUTO_HAMMER = Shapes.or(
            Block.box(1, 0, 1, 15, 1, 15),
            Block.box(1.5, 1, 1.5, 14.5, 2, 14.5),
            Block.box(2, 2, 2, 14, 3.5, 14),
            Block.box(3, 2, 4, 11.5, 6, 9),
            Block.box(2, 2, 12.5, 14, 14.5, 14),
            Block.box(6, 8, 4.5, 10, 13, 15));

    private static final Map<Direction, VoxelShape> WINDUP_BY_FACING = horizontalSet(WINDUP_DRIVE);
    private static final Map<Direction, VoxelShape> FURNACE_BY_FACING = horizontalSet(FURNACE_DRIVE);
    private static final Map<Direction, VoxelShape> POWERED_BY_FACING = horizontalSet(POWERED_DRIVE);

    private ModShapes() {
    }

    public static VoxelShape windup(Direction facing) {
        return WINDUP_BY_FACING.getOrDefault(facing, WINDUP_DRIVE);
    }

    public static VoxelShape furnace(Direction facing) {
        return FURNACE_BY_FACING.getOrDefault(facing, FURNACE_DRIVE);
    }

    public static VoxelShape powered(Direction facing) {
        return POWERED_BY_FACING.getOrDefault(facing, POWERED_DRIVE);
    }

    private static Map<Direction, VoxelShape> horizontalSet(VoxelShape north) {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            map.put(d, rotateFromNorth(north, d));
        }
        return map;
    }

    private static VoxelShape rotateFromNorth(VoxelShape north, Direction facing) {
        if (facing == Direction.NORTH) {
            return north;
        }
        VoxelShape[] out = {Shapes.empty()};
        north.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            double rx0, rz0, rx1, rz1;
            switch (facing) {
                case EAST -> {
                    rx0 = 1.0 - z1;
                    rz0 = x0;
                    rx1 = 1.0 - z0;
                    rz1 = x1;
                }
                case SOUTH -> {
                    rx0 = 1.0 - x1;
                    rz0 = 1.0 - z1;
                    rx1 = 1.0 - x0;
                    rz1 = 1.0 - z0;
                }
                case WEST -> {
                    rx0 = z0;
                    rz0 = 1.0 - x1;
                    rx1 = z1;
                    rz1 = 1.0 - x0;
                }
                default -> {
                    rx0 = x0;
                    rz0 = z0;
                    rx1 = x1;
                    rz1 = z1;
                }
            }
            out[0] = Shapes.or(out[0], Shapes.box(rx0, y0, rz0, rx1, y1, rz1));
        });
        return out[0];
    }
}
