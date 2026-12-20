package com.itmecasey.primamateria.view;

import java.util.List;

/**
 * What the renderer needs to draw one barrel. Filled by workstream A, read by workstream C.
 *
 * @param heatproof     true for the clay barrel
 * @param contents      what is inside
 * @param contentId     fluid id for {@link Contents#FLUID}, empty otherwise
 * @param amount        mB of fluid or units of compost, 0 to 1000
 * @param color         tint of the surface as 0xRRGGBB
 * @param stage         what the barrel is doing
 * @param stageProgress 0 to 1 within the stage
 * @param soakItem      the item or block in the soak slot, or empty
 * @param result        the finished block or item waiting to be taken, or empty
 * @param crystals      seeds growing, at most {@link #GROW_SLOTS}
 * @param pending       every finished item waiting to be taken, in the order it will come out (the first is {@code result})
 */
public record BarrelView(boolean heatproof, Contents contents, String contentId, int amount, int color, Stage stage,
                         float stageProgress, String soakItem, String result, List<Crystal> crystals, List<Pending> pending) {
    public BarrelView(boolean heatproof, Contents contents, String contentId, int amount, int color, Stage stage,
                      float stageProgress, String soakItem, String result, List<Crystal> crystals) {
        this(heatproof, contents, contentId, amount, color, stage, stageProgress, soakItem, result, crystals,
                result.isEmpty() ? List.of() : List.of(new Pending(result, 1)));
    }

    /** A finished item and how many of it are waiting. */
    public record Pending(String item, int count) {
    }

    public static final int CAPACITY = 1000;
    public static final int GROW_SLOTS = 4;
    public static final BarrelView EMPTY = new BarrelView(false, Contents.EMPTY, "", 0, 0xFFFFFF, Stage.IDLE, 0F, "", "", List.of());

    public enum Contents {
        EMPTY, FLUID, COMPOST
    }

    public enum Stage {
        IDLE, COMPOSTING, MATURING, SOAKING, MIXING, STEEPING, GROWING, DONE
    }

    /**
     * One growing seed.
     *
     * @param texture  crystal texture from the growing recipe
     * @param progress 0 to 1
     * @param slot     0 to {@link #GROW_SLOTS} - 1
     */
    public record Crystal(String texture, float progress, int slot) {
    }

    public BarrelView {
        crystals = List.copyOf(crystals);
        pending = List.copyOf(pending);
    }
}
