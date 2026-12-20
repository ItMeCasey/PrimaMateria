package com.itmecasey.primamateria.client;

import com.itmecasey.barelycore.api.client.overlay.BlockOverlays;
import com.itmecasey.primamateria.Ids;
import com.itmecasey.primamateria.block.BarrelBlock;
import com.itmecasey.primamateria.block.CrucibleBlock;
import com.itmecasey.primamateria.view.BarrelView;
import com.itmecasey.primamateria.view.CrucibleView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Registers barrel and crucible fluid/compost fill surfaces through Barely Core's {@link BlockOverlays} so static liquid levels
 * render as lightweight world overlays instead of per-frame BER quads.
 */
final class MachineOverlays {
    static final Identifier WATER_SURFACE = MachineAssets.file(Ids.MODID, "block/fluid_water_surface");
    static final Identifier LAVA_SURFACE = MachineAssets.file(Ids.MODID, "block/fluid_lava_surface");

    private static final double RANGE = 64.0;
    private static final double BARREL_WIDTH = 12.0 / 16.0;
    /** The compost layer is half a texel wider on each side than the fluid layer. */
    private static final double COMPOST_WIDTH = 13.0 / 16.0;
    private static final double BARREL_FLOOR = 2.0;
    private static final double BARREL_TOP = 14.5;
    private static final double CRUCIBLE_WIDTH = 9.0 / 16.0;
    private static final double CRUCIBLE_FLOOR = 8.0;
    private static final double CRUCIBLE_TOP = 13.4;

    private record Spec(Identifier tex, int yCentis, double width, int argb, boolean crucible) {
    }

    private static final Map<ClientLevel, Map<BlockPos, Spec>> CACHE = new WeakHashMap<>();

    private MachineOverlays() {
    }

    private static Identifier keyOf(BlockPos pos) {
        return Identifier.fromNamespaceAndPath(Ids.MODID, "level/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ());
    }

    static void clearCache() {
        CACHE.clear();
        synchronized (MachineOverlays.class) {
            RESULT_TEX.clear();
        }
    }

    private static Identifier fluidOverlayTexture(String contentId) {
        if ("minecraft:lava".equals(contentId)) {
            return LAVA_SURFACE;
        }
        Identifier tex = MachineAssets.fluid(contentId);
        if (tex != MachineAssets.WATER && tex != MachineAssets.LAVA && MachineAssets.frame(tex) == 1F) {
            return tex;
        }
        return WATER_SURFACE;
    }

    private static final Map<String, java.util.Optional<Identifier>> RESULT_TEX = new HashMap<>();

    /** The flat item texture of a finished result, shown as a top overlay; null when the item has none (it is then drawn as a model). */
    static synchronized Identifier resultTexture(String itemId) {
        return RESULT_TEX.computeIfAbsent(itemId, k -> {
            Identifier id = Identifier.tryParse(k);
            if (id == null) {
                return java.util.Optional.empty();
            }
            for (String dir : new String[] {"item/", "block/"}) {
                Identifier f = MachineAssets.file(id.getNamespace(), dir + id.getPath());
                if (net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(f).isPresent() && MachineAssets.frame(f) == 1F) {
                    return java.util.Optional.of(f);
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }

    private static void putIfChanged(ClientLevel level, BlockPos pos, Spec spec) {
        Map<BlockPos, Spec> map = CACHE.computeIfAbsent(level, ignored -> new HashMap<>());
        Spec prev = map.get(pos);
        if (spec.equals(prev)) {
            return;
        }
        BlockPos imm = pos.immutable();
        map.put(imm, spec);
        double yTexels = spec.yCentis() / 100.0;
        Vec3 offset = new Vec3(0.0, (yTexels / 16.0) - 1.002, 0.0);
        List<BlockOverlays.Element> elements = List.of(new BlockOverlays.Texture(spec.tex(), spec.width(), spec.width(), spec.argb()));
        java.util.function.Predicate<BlockState> selector = spec.crucible()
                ? state -> state.getBlock() instanceof CrucibleBlock
                : state -> state.getBlock() instanceof BarrelBlock;
        BlockOverlays.put(level, keyOf(imm), new BlockOverlays.Definition(imm, Direction.UP, offset, RANGE, selector, (lvl, p) -> elements));
    }

    static void remove(Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel clientLevel)) {
            return;
        }
        Map<BlockPos, Spec> map = CACHE.get(clientLevel);
        if (map != null) {
            map.remove(pos);
        }
        BlockOverlays.remove(clientLevel, keyOf(pos));
    }

    static void syncBarrel(Level level, BlockPos pos, BarrelView v) {
        if (!(level instanceof ClientLevel clientLevel)) {
            return;
        }
        Identifier resultTex = v == null || v.result().isEmpty() ? null : resultTexture(v.result());
        if (resultTex != null) {
            putIfChanged(clientLevel, pos, new Spec(resultTex, (int) Math.round(BARREL_TOP * 100.0), BARREL_WIDTH, 0xFFFFFFFF, false));
            return;
        }
        if (v == null || v.amount() <= 0 || (v.contents() != BarrelView.Contents.FLUID && v.contents() != BarrelView.Contents.COMPOST)) {
            remove(level, pos);
            return;
        }
        double yTexels = BARREL_FLOOR + (BARREL_TOP - BARREL_FLOOR) * Math.min(1.0, v.amount() / (double) BarrelView.CAPACITY);
        int yCentis = (int) Math.round(yTexels * 100.0);
        Identifier tex;
        int argb;
        if (v.contents() == BarrelView.Contents.COMPOST) {
            tex = MachineAssets.COMPOST;
            argb = 0xFF000000 | (v.color() & 0xFFFFFF);
        } else {
            tex = fluidOverlayTexture(v.contentId());
            boolean ownColor = !WATER_SURFACE.equals(tex);
            int alpha = LAVA_SURFACE.equals(tex) ? 255 : (v.crystals().isEmpty() ? 215 : 140);
            int rgb = ownColor ? 0xFFFFFF : (v.color() & 0xFFFFFF);
            argb = (alpha << 24) | rgb;
        }
        double width = v.contents() == BarrelView.Contents.COMPOST ? COMPOST_WIDTH : BARREL_WIDTH;
        putIfChanged(clientLevel, pos, new Spec(tex, yCentis, width, argb, false));
    }

    static void syncCrucible(Level level, BlockPos pos, CrucibleView v) {
        if (!(level instanceof ClientLevel clientLevel)) {
            return;
        }
        if (v == null || v.amount() <= 0) {
            remove(level, pos);
            return;
        }
        double yTexels = CRUCIBLE_FLOOR + (CRUCIBLE_TOP - CRUCIBLE_FLOOR) * Math.min(1.0, v.amount() / (double) CrucibleView.CAPACITY);
        int yCentis = (int) Math.round(yTexels * 100.0);
        Identifier tex;
        int argb;
        if (v.contentId().startsWith("primamateria:molten_") || com.itmecasey.primamateria.fluid.FluidLook.isMolten(v.contentId())) {
            tex = MachineAssets.MELT;
            argb = 0xFF000000 | (v.color() & 0xFFFFFF);
        } else {
            tex = fluidOverlayTexture(v.contentId());
            boolean ownColor = !WATER_SURFACE.equals(tex);
            int alpha = LAVA_SURFACE.equals(tex) ? 255 : 215;
            int rgb = ownColor ? 0xFFFFFF : (v.color() & 0xFFFFFF);
            argb = (alpha << 24) | rgb;
        }
        putIfChanged(clientLevel, pos, new Spec(tex, yCentis, CRUCIBLE_WIDTH, argb, true));
    }
}
