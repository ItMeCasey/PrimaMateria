package com.itmecasey.primamateria.client;

import com.itmecasey.primamateria.StateProps;
import com.itmecasey.primamateria.anim.AnimClip;
import com.itmecasey.primamateria.anim.AnimModel;
import com.itmecasey.primamateria.anim.MachineViewSource;
import com.itmecasey.primamateria.view.AutoHammerView;
import com.itmecasey.primamateria.view.BarrelView;
import com.itmecasey.primamateria.view.CrucibleView;
import com.itmecasey.primamateria.view.DriveView;
import com.itmecasey.primamateria.view.TrayView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Makes the state of the barrels, the crucible, the casting tray, the drives and the auto hammer readable from the world: the
 * fluid or compost surface at its level and color, growing crystals, what is soaking or finished, the molten level and pour, the
 * tray cooling, the windup key and its stored turns, the furnace fire, the powered drive's charge strip and the stamps. Everything
 * is a handful of boxes rebuilt into reusable buffers each frame; nothing is drawn for an empty machine. Beyond half of
 * {@code client.animation_distance} only the surface is drawn; {@code client.animations=off} draws the surface only.
 */
public class MachineRenderer<T extends BlockEntity & MachineViewSource> implements BlockEntityRenderer<T, MachineRenderer.State> {
    private static final int FULL_BRIGHT = 15728880;
    private static final float[] SLOT_X = {5.5F, 10.5F, 5.5F, 10.5F};
    private static final float[] SLOT_Z = {5.5F, 5.5F, 10.5F, 10.5F};

    enum Kind { WOODEN_BARREL, CLAY_BARREL, CRUCIBLE, CASTING_TRAY, WINDUP_DRIVE, FURNACE_DRIVE, POWERED_DRIVE, AUTO_HAMMER, NONE }

    /** Per block state kept between frames. */
    static final class Cache {
        final Kind kind;
        final QuadBuffer surface = new QuadBuffer();
        final QuadBuffer[] crystals = {new QuadBuffer(), new QuadBuffer(), new QuadBuffer(), new QuadBuffer()};
        final Identifier[] crystalTex = new Identifier[4];
        final QuadBuffer brass = new QuadBuffer();
        final QuadBuffer iron = new QuadBuffer();
        final QuadBuffer wood = new QuadBuffer();
        final QuadBuffer glow = new QuadBuffer();
        final StreamBuffer stream = new StreamBuffer();
        final ItemStackRenderState item = new ItemStackRenderState();
        String itemId = "";
        boolean itemFixed;
        final Matrix4f scratch = new Matrix4f();
        int generation;
        AnimModel anim;
        BoneDraw[] boneDraws;
        Identifier[] boneTextures;
        float[] pose;
        float[] mats;
        long lastNanos;
        float animClock;
        float smoothCharge;
        boolean chargeInit;

        Cache(Kind kind, int generation) {
            this.kind = kind;
            this.generation = generation;
            String animName = switch (kind) {
                case WINDUP_DRIVE -> "windup_drive";
                case FURNACE_DRIVE -> "furnace_drive";
                case POWERED_DRIVE -> "powered_drive";
                case AUTO_HAMMER -> "auto_hammer";
                default -> null;
            };
            if (animName != null) {
                this.anim = SieveModels.machine(animName);
                if (this.anim != null) {
                    this.pose = new float[anim.boneCount() * AnimModel.POSE];
                    this.mats = new float[anim.boneCount() * AnimModel.MAT];
                    System.arraycopy(anim.restPose(), 0, this.pose, 0, this.pose.length);
                    anim.computeMatrices(this.pose, this.mats);
                    java.util.LinkedHashMap<String, java.util.List<int[]>> byTex = new java.util.LinkedHashMap<>();
                    for (int b = 0; b < anim.boneCount(); b++) {
                        AnimModel.Mesh[] meshes = anim.meshes(b);
                        for (int m = 0; m < meshes.length; m++) {
                            byTex.computeIfAbsent(meshes[m].texture(), k -> new java.util.ArrayList<>()).add(new int[] {b, m});
                        }
                    }
                    this.boneDraws = new BoneDraw[byTex.size()];
                    this.boneTextures = new Identifier[byTex.size()];
                    int i = 0;
                    for (var e : byTex.entrySet()) {
                        this.boneDraws[i] = new BoneDraw(anim, this.mats, e.getKey(), e.getValue());
                        String tid = anim.textures().get(e.getKey());
                        this.boneTextures[i] = tid == null ? null : SieveModels.textureFile(tid);
                        i++;
                    }
                }
            }
        }
    }

    public static class State extends BlockEntityRenderState {
        Cache cache;
        boolean draw;
        boolean drawBones;
        boolean emberLit;
        boolean crystalLit;
        Identifier surfaceTexture;
        boolean translucent;
        boolean showItem;
        boolean itemFixed;
        float ix;
        float iy;
        float iz;
        float iscale;
        float ispin;
        float yaw;
    }

    public MachineRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    private static Kind kindOf(BlockState bs) {
        String path = BuiltInRegistries.BLOCK.getKey(bs.getBlock()).getPath();
        return switch (path) {
            case "wooden_barrel" -> Kind.WOODEN_BARREL;
            case "clay_barrel" -> Kind.CLAY_BARREL;
            case "crucible" -> Kind.CRUCIBLE;
            case "casting_tray" -> Kind.CASTING_TRAY;
            case "windup_drive" -> Kind.WINDUP_DRIVE;
            case "furnace_drive" -> Kind.FURNACE_DRIVE;
            case "powered_drive" -> Kind.POWERED_DRIVE;
            case "auto_hammer" -> Kind.AUTO_HAMMER;
            default -> Kind.NONE;
        };
    }

    @Override
    public void extractRenderState(T be, State s, float partial, Vec3 cam, ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, s, partial, cam, crumbling);
        s.draw = false;
        Level level = be.getLevel();
        Object forced = DevOverrides.get(be.getBlockPos());
        Object view = forced != null ? forced : be.machineView();
        if (level == null || view == null) {
            return;
        }
        BlockState bs = be.getBlockState();
        Cache c = (Cache) be.renderCache();
        int gen = SieveModels.generation();
        if (c == null || c.generation != gen) {
            c = new Cache(kindOf(bs), gen);
            be.renderCache(c);
        }
        if (c.kind == Kind.NONE) {
            return;
        }
        int mode = ClientConfig.mode();
        double distSq = be.getBlockPos().distToCenterSqr(cam);
        float limit = ClientConfig.distance();
        boolean near = mode == ClientConfig.FULL && distSq < (double) limit * limit / 4.0;
        c.surface.clear();
        for (QuadBuffer q : c.crystals) {
            q.clear();
        }
        java.util.Arrays.fill(c.crystalTex, null);
        c.brass.clear();
        c.iron.clear();
        c.wood.clear();
        c.glow.clear();
        c.stream.clear();
        s.cache = c;
        s.showItem = false;
        s.itemFixed = false;
        s.drawBones = false;
        s.emberLit = false;
        s.crystalLit = false;
        s.translucent = false;
        s.surfaceTexture = null;
        s.yaw = 0F;
        if (bs.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
            Direction d = bs.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
            s.yaw = (float) Math.toRadians(180.0F - d.toYRot());
        }
        long nowNanos = System.nanoTime();
        float dt = c.lastNanos == 0L ? 0F : Math.max(0F, Math.min(0.1F, (nowNanos - c.lastNanos) / 1.0e9F));
        c.lastNanos = nowNanos;
        double time = level.getGameTime() + partial;
        int light = s.lightCoords;
        boolean animate = mode == ClientConfig.FULL && near;
        switch (c.kind) {
            case WOODEN_BARREL, CLAY_BARREL -> barrel(c, s, be.getBlockPos(), (BarrelView) view, light, near, animate, time, level);
            case CRUCIBLE -> crucible(c, s, be.getBlockPos(), (CrucibleView) view, light, near, animate, time, level);
            case CASTING_TRAY -> tray(c, s, (TrayView) view, light, near, level);
            case WINDUP_DRIVE, FURNACE_DRIVE, POWERED_DRIVE -> drive(c, s, bs, (DriveView) view, near, animate, dt, time);
            case AUTO_HAMMER -> hammer(c, s, bs, (AutoHammerView) view, near, animate, time, level);
            default -> {
            }
        }
        s.draw = c.surface.count() + crystalCount(c) + c.brass.count() + c.iron.count() + c.wood.count() + c.glow.count() + c.stream.count() > 0
                || s.showItem || s.drawBones;
    }

    // ---- surfaces ----

    private static void barrel(Cache c, State s, net.minecraft.core.BlockPos pos, BarrelView v, int light, boolean near, boolean animate,
                               double time, Level level) {
        float floor = 2F;
        float top = 14.5F;
        float y = floor + (top - floor) * Math.min(1F, v.amount() / (float) BarrelView.CAPACITY);
        MachineOverlays.syncBarrel(level, pos, v);
        if (!near) {
            return;
        }
        if (!v.crystals().isEmpty()) {
            for (BarrelView.Crystal cr : v.crystals()) {
                int slot = cr.slot() & 3;
                c.crystalTex[slot] = MachineAssets.crystal(cr.texture());
                crystal(c.crystals[slot], SLOT_X[slot], floor, SLOT_Z[slot], 0.3F + 1.1F * cr.progress(), FULL_BRIGHT);
            }
        }
        if (!v.result().isEmpty()) {
            float bob = animate ? 0.2F * (float) Math.sin(time * 0.15) : 0F;
            float spin = animate ? (float) ((time * 2.0) % 360.0) : 0F;
            if (MachineOverlays.resultTexture(v.result()) == null) {
                item(c, s, v.result(), 8F, Math.max(y, floor) + 1.2F + bob, 8F, 0.7F, spin, level);
            }
        } else if (!v.soakItem().isEmpty()) {
            float p = v.stageProgress();
            float bob = animate ? 0.15F * (float) Math.sin(time * 0.22) : 0F;
            float spin = p * 90F + (animate ? (float) ((time * 1.5) % 360.0) : 0F);
            item(c, s, v.soakItem(), 8F, Math.max(y, floor) + 0.6F - 0.8F * p + bob, 8F, 0.5F * (1F - 0.6F * p), spin, level);
        }
    }

    /** Three prisms on a small base, grown from the middle of their base ({@code docs/ART.md}, crystal model). */
    private static void crystal(QuadBuffer b, float cx, float cy, float cz, float k, int light) {
        float[][] p = {{-2F, 0F, -2F, 0F, 8F, 0F}, {0F, 0F, -1F, 2F, 5F, 1F}, {-2F, 0F, 0F, 0F, 4F, 2F}};
        for (float[] q : p) {
            b.box(cx + q[0] * k, cy + q[1] * k, cz + q[2] * k, cx + q[3] * k, cy + q[4] * k, cz + q[5] * k, 0xFFFFFF, 255, light, false, 1F);
        }
    }

    private static int crystalCount(Cache c) {
        int n = 0;
        for (QuadBuffer q : c.crystals) {
            n += q.count();
        }
        return n;
    }

    private static void crucible(Cache c, State s, net.minecraft.core.BlockPos pos, CrucibleView v, int light, boolean near, boolean animate,
                                 double time, Level level) {
        float floor = 8F;
        float top = 13.4F;
        float y = floor + (top - floor) * Math.min(1F, v.amount() / (float) CrucibleView.CAPACITY);
        MachineOverlays.syncCrucible(level, pos, v);
        if (!near) {
            return;
        }
        if (v.solids() > 0 && !v.solidItem().isEmpty()) {
            float bob = animate ? 0.15F * (float) Math.sin(time * 0.2) : 0F;
            item(c, s, v.solidItem(), 8F, Math.max(y, floor) + 1.0F + 0.5F * v.solids() + bob, 8F, 0.7F, 0F, level);
        }
        if (v.pourSides() != 0) {
            int rgb = v.color();
            for (int i = 0; i < 4; i++) {
                if ((v.pourSides() & (1 << i)) == 0) {
                    continue;
                }
                c.stream.addPourArc(Direction.from2DDataValue(i), rgb, FULL_BRIGHT, animate ? time : 0.0);
            }
        }
    }

    private record PatternInfo(Identifier texture, float u0, float v0, float u1, float v1, float[] cavityRects,
                               float cavX0, float cavZ0, float cavX1, float cavZ1) {
    }

    private record ItemBounds(float u0, float v0, float u1, float v1) {
    }

    private static final java.util.Map<String, java.util.Optional<PatternInfo>> PATTERN_INFO = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String, ItemBounds> ITEM_BOUNDS = new java.util.concurrent.ConcurrentHashMap<>();

    static void clearCaches() {
        PATTERN_INFO.clear();
        ITEM_BOUNDS.clear();
    }

    private static PatternInfo patternInfo(String patternId) {
        return PATTERN_INFO.computeIfAbsent(patternId, k -> {
            Identifier id = Identifier.tryParse(k);
            if (id == null) {
                return java.util.Optional.empty();
            }
            Identifier tex = Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/item/" + id.getPath() + ".png");
            var res = Minecraft.getInstance().getResourceManager().getResource(tex);
            if (res.isEmpty()) {
                return java.util.Optional.empty();
            }
            try (java.io.InputStream in = res.get().open()) {
                java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
                if (img == null) {
                    return java.util.Optional.empty();
                }
                int w = img.getWidth();
                int h = img.getHeight();
                int minX = w, minY = h, maxX = -1, maxY = -1;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        if (((img.getRGB(x, y) >>> 24) & 255) > 128) {
                            if (x < minX) minX = x;
                            if (y < minY) minY = y;
                            if (x > maxX) maxX = x;
                            if (y > maxY) maxY = y;
                        }
                    }
                }
                if (maxX < minX || maxY < minY) {
                    return java.util.Optional.empty();
                }
                int bw = maxX - minX + 1;
                int bh = maxY - minY + 1;
                float u0 = minX * 16F / w;
                float v0 = minY * 16F / h;
                float u1 = (maxX + 1) * 16F / w;
                float v1 = (maxY + 1) * 16F / h;
                float trayMin = 3.02F;
                float traySpan = 9.96F;
                java.util.List<Float> rects = new java.util.ArrayList<>();
                float cavX0 = 16F, cavZ0 = 16F, cavX1 = 0F, cavZ1 = 0F;
                for (int y = minY; y <= maxY; y++) {
                    int runStart = -1;
                    for (int x = minX; x <= maxX + 1; x++) {
                        boolean isCavity = false;
                        if (x <= maxX) {
                            int argb = img.getRGB(x, y);
                            int a = (argb >>> 24) & 255;
                            int r = (argb >> 16) & 255;
                            int g = (argb >> 8) & 255;
                            int b = argb & 255;
                            boolean interiorHole = a <= 128 && x > minX + 1 && x < maxX - 1 && y > minY + 1 && y < maxY - 1;
                            boolean darkCarve = a > 128 && (0.299 * r + 0.587 * g + 0.114 * b) < 65.0;
                            isCavity = interiorHole || darkCarve;
                        }
                        if (isCavity && runStart < 0) {
                            runStart = x;
                        } else if (!isCavity && runStart >= 0) {
                            float rx0 = trayMin + (runStart - minX) * (traySpan / bw);
                            float rx1 = trayMin + (x - minX) * (traySpan / bw);
                            float rz0 = trayMin + (y - minY) * (traySpan / bh);
                            float rz1 = trayMin + (y + 1 - minY) * (traySpan / bh);
                            rects.add(rx0);
                            rects.add(rz0);
                            rects.add(rx1);
                            rects.add(rz1);
                            if (rx0 < cavX0) cavX0 = rx0;
                            if (rz0 < cavZ0) cavZ0 = rz0;
                            if (rx1 > cavX1) cavX1 = rx1;
                            if (rz1 > cavZ1) cavZ1 = rz1;
                            runStart = -1;
                        }
                    }
                }
                float[] cavArr = new float[rects.size()];
                for (int i = 0; i < cavArr.length; i++) {
                    cavArr[i] = rects.get(i);
                }
                return java.util.Optional.of(new PatternInfo(tex, u0, v0, u1, v1, cavArr, cavX0, cavZ0, cavX1, cavZ1));
            } catch (java.io.IOException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    private static ItemBounds itemBounds(String itemId) {
        return ITEM_BOUNDS.computeIfAbsent(itemId, k -> {
            Identifier id = Identifier.tryParse(k);
            if (id != null) {
                Identifier tex = Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/item/" + id.getPath() + ".png");
                var res = Minecraft.getInstance().getResourceManager().getResource(tex);
                if (res.isPresent()) {
                    try (java.io.InputStream in = res.get().open()) {
                        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
                        if (img != null) {
                            int w = img.getWidth();
                            int h = img.getHeight();
                            int minX = w, minY = h, maxX = -1, maxY = -1;
                            for (int y = 0; y < h; y++) {
                                for (int x = 0; x < w; x++) {
                                    if (((img.getRGB(x, y) >>> 24) & 255) > 128) {
                                        if (x < minX) minX = x;
                                        if (y < minY) minY = y;
                                        if (x > maxX) maxX = x;
                                        if (y > maxY) maxY = y;
                                    }
                                }
                            }
                            if (maxX >= minX && maxY >= minY) {
                                return new ItemBounds(minX / (float) w, minY / (float) h, (maxX + 1) / (float) w, (maxY + 1) / (float) h);
                            }
                        }
                    } catch (java.io.IOException | RuntimeException ignored) {
                    }
                }
            }
            return new ItemBounds(0F, 0F, 1F, 1F);
        });
    }

    private static void tray(Cache c, State s, TrayView v, int light, boolean near, Level level) {
        PatternInfo pat = v.pattern().isEmpty() ? null : patternInfo(v.pattern());
        if (pat != null) {
            s.surfaceTexture = pat.texture();
            s.translucent = false;
            c.surface.flatQuad(3.02F, 3.02F, 12.98F, 12.98F, 4.10F, pat.u0(), pat.v0(), pat.u1(), pat.v1(), 0xFFFFFF, 255, light);
        } else if (v.stage() == TrayView.Stage.EMPTY && !v.pattern().isEmpty()) {
            if (near) {
                item(c, s, v.pattern(), 8F, 4.3F, 8F, 0.72F, 0F, level);
            }
            return;
        }
        if ((v.stage() == TrayView.Stage.FILLING || v.stage() == TrayView.Stage.COOLING) && !v.fluidId().isEmpty()) {
            float fill = v.stage() == TrayView.Stage.FILLING ? Math.max(0.15F, v.progress()) : 1F;
            float cool = v.stage() == TrayView.Stage.COOLING ? v.progress() : 0F;
            int rgb = mixRgb(v.color(), 0x7A7A7A, cool * 0.7F);
            int glow = cool < 0.8F ? FULL_BRIGHT : light;
            float topY = 4.12F + 0.04F * fill;
            if (pat != null && pat.cavityRects().length > 0) {
                float[] r = pat.cavityRects();
                for (int i = 0; i < r.length; i += 4) {
                    c.glow.box(r[i], 4.105F, r[i + 1], r[i + 2], topY, r[i + 3], rgb, 255, glow, false, 1F);
                }
            } else {
                c.glow.box(3.05F, 4.105F, 3.05F, 12.95F, topY, 12.95F, rgb, 255, glow, false, 1F);
            }
        }
        if (!near) {
            return;
        }
        if (!v.result().isEmpty() && v.stage() == TrayView.Stage.DONE) {
            if (pat != null && pat.cavX1() > pat.cavX0() && pat.cavZ1() > pat.cavZ0()) {
                float cavW = pat.cavX1() - pat.cavX0();
                float cavH = pat.cavZ1() - pat.cavZ0();
                float cavCx = (pat.cavX0() + pat.cavX1()) * 0.5F;
                float cavCz = (pat.cavZ0() + pat.cavZ1()) * 0.5F;
                ItemBounds ib = itemBounds(v.result());
                float ibW = Math.max(0.125F, ib.u1() - ib.u0());
                float ibH = Math.max(0.125F, ib.v1() - ib.v0());
                float ibCx = (ib.u0() + ib.u1()) * 0.5F;
                float ibCz = (ib.v0() + ib.v1()) * 0.5F;
                float scale = Math.min(cavW / (16F * ibW), cavH / (16F * ibH));
                float px = cavCx - (ibCx - 0.5F) * 16F * scale;
                float pz = cavCz - (ibCz - 0.5F) * 16F * scale;
                itemFixed(c, s, v.result(), px, 4.16F - 0.5F * scale, pz, scale, level);
            } else {
                item(c, s, v.result(), 8F, 4.5F, 8F, 0.72F, 0F, level);
            }
        }
    }

    // ---- drives and the auto hammer ----

    private static void setPose(float[] pose, int bone, int channel, int axis, float value) {
        if (bone >= 0) {
            pose[bone * AnimModel.POSE + channel * 3 + axis] = value;
        }
    }

    private static void drive(Cache c, State s, BlockState bs, DriveView v, boolean near, boolean animate, float dt, double time) {
        if (c.anim == null) {
            return;
        }
        System.arraycopy(c.anim.restPose(), 0, c.pose, 0, c.pose.length);
        switch (c.kind) {
            case WINDUP_DRIVE -> {
                if (!c.chargeInit) {
                    c.smoothCharge = v.charge();
                    c.chargeInit = true;
                }
                if (animate) {
                    float blend = Math.min(1F, dt * 14F);
                    c.smoothCharge += (v.charge() - c.smoothCharge) * blend;
                } else {
                    c.smoothCharge = v.charge();
                }
                float angle = -c.smoothCharge * 1440F;
                setPose(c.pose, c.anim.boneIndex("gear"), AnimClip.ROTATION, 0, angle);
                setPose(c.pose, c.anim.boneIndex("crank"), AnimClip.ROTATION, 0, angle);
                if (animate && (v.running() || time - v.lastShakeTick() < 12.0)) {
                    float lift = 0.45F * (0.5F - 0.5F * (float) Math.cos(time * 0.9));
                    setPose(c.pose, c.anim.boneIndex("cam"), AnimClip.POSITION, 1, lift);
                }
            }
            case FURNACE_DRIVE -> {
                boolean burning = v.charge() > 0F || (bs.hasProperty(StateProps.LIT) && bs.getValue(StateProps.LIT));
                s.emberLit = burning;
                int ember = c.anim.boneIndex("ember");
                if (!burning) {
                    setPose(c.pose, ember, AnimClip.SCALE, 0, 0F);
                    setPose(c.pose, ember, AnimClip.SCALE, 1, 0F);
                    setPose(c.pose, ember, AnimClip.SCALE, 2, 0F);
                } else if (animate) {
                    setPose(c.pose, ember, AnimClip.SCALE, 0, 1F + 0.04F * (float) Math.sin(time * 0.6));
                    setPose(c.pose, ember, AnimClip.SCALE, 1, 0.95F + 0.08F * (float) Math.sin(time * 0.8));
                    float flap = (v.running() ? 10F : 5F) + (v.running() ? 8F : 4F) * (float) Math.sin(time * 0.45);
                    setPose(c.pose, c.anim.boneIndex("damper"), AnimClip.ROTATION, 0, flap);
                    if (v.running()) {
                        float lift = 0.5F * (0.5F - 0.5F * (float) Math.cos(time * 1.1));
                        setPose(c.pose, c.anim.boneIndex("cam"), AnimClip.POSITION, 1, lift);
                    }
                }
            }
            default -> {
                if (near) {
                    int lit = (int) Math.ceil(Math.min(1F, v.charge()) * 5F - 1e-4);
                    for (int i = 0; i < lit; i++) {
                        c.glow.box(3.5F + 2 * i, 1F, 1F, 5F + 2 * i, 2F, 1.5F, 0xFFFFFF, 255, FULL_BRIGHT, false, 1F);
                    }
                }
                if (v.charge() > 0F) {
                    s.crystalLit = true;
                    if (animate) {
                        c.animClock += dt * (v.running() ? 2.4F : 0.7F);
                        int crystal = c.anim.boneIndex("crystal");
                        setPose(c.pose, crystal, AnimClip.ROTATION, 1, (c.animClock * 90F) % 360F);
                        setPose(c.pose, crystal, AnimClip.POSITION, 1, 0.45F * (float) Math.sin(c.animClock * 2.5F));
                        if (v.running()) {
                            float lift = 0.45F * (0.5F - 0.5F * (float) Math.cos(c.animClock * 4.5F));
                            setPose(c.pose, c.anim.boneIndex("rotor"), AnimClip.POSITION, 1, lift);
                        }
                    }
                }
            }
        }
        c.anim.computeMatrices(c.pose, c.mats);
        s.drawBones = true;
    }

    private static void hammer(Cache c, State s, BlockState bs, AutoHammerView v, boolean near, boolean animate, double time, Level level) {
        if (near && !v.inputBlock().isEmpty()) {
            item(c, s, v.inputBlock(), 8F, 5.4F, 6.5F, 0.55F, 0F, level);
        }
        boolean moving = bs.hasProperty(StateProps.MOVING) && bs.getValue(StateProps.MOVING);
        if (!moving || c.anim == null) {
            return;
        }
        System.arraycopy(c.anim.restPose(), 0, c.pose, 0, c.pose.length);
        if (animate) {
            double since = time - v.lastShakeTick();
            AnimClip clip = since >= 0.0 && since <= 14.0 ? c.anim.clip("strike") : c.anim.clip("idle");
            if (clip != null) {
                clip.sample(Math.max(0F, (float) (since / 20.0)), c.pose);
            }
        }
        c.anim.computeMatrices(c.pose, c.mats);
        s.drawBones = true;
    }

    private static int mixRgb(int a, int b, float t) {
        t = Math.max(0F, Math.min(1F, t));
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    private static void item(Cache c, State s, String id, float x, float y, float z, float scale, float spin, Level level) {
        if (!id.equals(c.itemId) || c.itemFixed) {
            c.itemId = id;
            c.itemFixed = false;
            Identifier parsed = Identifier.tryParse(id);
            ItemStack stack = parsed == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(parsed));
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(c.item, stack, ItemDisplayContext.GROUND, level, null, 0);
        }
        s.showItem = !c.item.isEmpty();
        s.itemFixed = false;
        s.ix = x;
        s.iy = y;
        s.iz = z;
        s.iscale = scale;
        s.ispin = spin;
    }

    private static void itemFixed(Cache c, State s, String id, float x, float y, float z, float scale, Level level) {
        if (!id.equals(c.itemId) || !c.itemFixed) {
            c.itemId = id;
            c.itemFixed = true;
            Identifier parsed = Identifier.tryParse(id);
            ItemStack stack = parsed == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(parsed));
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(c.item, stack, ItemDisplayContext.FIXED, level, null, 0);
        }
        s.showItem = !c.item.isEmpty();
        s.itemFixed = true;
        s.ix = x;
        s.iy = y;
        s.iz = z;
        s.iscale = scale;
        s.ispin = 0F;
    }

    // ---- drawing ----

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!s.draw) {
            return;
        }
        Cache c = s.cache;
        pose.pushPose();
        if (s.yaw != 0F) {
            pose.mulPose(c.scratch.identity().translate(0.5F, 0F, 0.5F).rotateY(s.yaw).translate(-0.5F, 0F, -0.5F));
        }
        if (c.surface.count() > 0 && s.surfaceTexture != null) {
            collector.submitCustomGeometry(pose, s.translucent ? RenderTypes.entityTranslucent(s.surfaceTexture)
                    : RenderTypes.entityCutout(s.surfaceTexture), c.surface);
        }
        for (int k = 0; k < c.crystals.length; k++) {
            if (c.crystals[k].count() > 0 && c.crystalTex[k] != null) {
                collector.submitCustomGeometry(pose, RenderTypes.entityCutout(c.crystalTex[k]), c.crystals[k]);
            }
        }
        if (c.brass.count() > 0) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(MachineAssets.BRASS), c.brass);
        }
        if (c.iron.count() > 0) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(MachineAssets.IRON), c.iron);
        }
        if (c.wood.count() > 0) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(MachineAssets.WOOD), c.wood);
        }
        if (c.glow.count() > 0) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(c.kind == Kind.POWERED_DRIVE ? MachineAssets.AMETHYST : MachineAssets.MELT), c.glow);
        }
        if (c.stream.count() > 0) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(MachineAssets.MELT), c.stream);
        }
        if (s.drawBones && c.boneDraws != null) {
            for (int i = 0; i < c.boneDraws.length; i++) {
                BoneDraw d = c.boneDraws[i];
                Identifier tex = c.boneTextures[i];
                if (tex != null) {
                    boolean emissive = (s.emberLit && d.textureKey.equals("workshop_ember"))
                            || (s.crystalLit && d.textureKey.equals("workshop_amethyst"));
                    d.light = emissive ? FULL_BRIGHT : s.lightCoords;
                    collector.submitCustomGeometry(pose, RenderTypes.entityCutout(tex), d);
                }
            }
        }
        if (s.showItem) {
            pose.pushPose();
            if (s.itemFixed) {
                pose.mulPose(c.scratch.identity().translate(s.ix / 16F, s.iy / 16F, s.iz / 16F)
                        .rotateY((float) Math.PI).rotateX((float) (Math.PI / 2.0)).scale(s.iscale));
            } else {
                pose.mulPose(c.scratch.identity().translate(s.ix / 16F, s.iy / 16F, s.iz / 16F)
                        .rotateY((float) Math.toRadians(s.ispin)).rotateX(-(float) (Math.PI / 2.0)).scale(0.5F * s.iscale));
            }
            c.item.submit(pose, collector, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.popPose();
    }
}
