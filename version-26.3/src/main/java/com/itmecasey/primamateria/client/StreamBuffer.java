package com.itmecasey.primamateria.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;

/**
 * Reusable buffer of smooth extruded tube quads for curved molten-metal pour streams with scrolling UVs.
 * Coordinates are in model pixels (0..16), transformed cleanly around block center (8, 0, 8) for each cardinal direction.
 */
final class StreamBuffer implements SubmitNodeCollector.CustomGeometryRenderer {
    // 4 vertices * (x, y, z, u, v) + (nx, ny, nz) + (r, g, b, a) + light = 28 floats per quad.
    private static final int STRIDE = 28;
    private float[] data = new float[STRIDE * 64];
    private int count;

    int count() {
        return count;
    }

    void clear() {
        count = 0;
    }

    void addPourArc(Direction dir, int rgb, int light, double time) {
        final int n = 12;
        float[] z = new float[n + 1];
        float[] y = new float[n + 1];
        float[] nz = new float[n + 1];
        float[] ny = new float[n + 1];
        float[] rw = new float[n + 1];
        float[] rh = new float[n + 1];
        float[] s = new float[n + 1];

        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            z[i] = 14.8F + 8.4F * t;
            y[i] = 10.1F - 7.5F * t * t;

            float dz = 8.4F;
            float dy = -15.0F * t;
            float len = (float) Math.sqrt(dz * dz + dy * dy);
            float uz = dz / len;
            float uy = dy / len;
            nz[i] = -uy;
            ny[i] = uz;

            float wave = time == 0.0 ? 0F : 0.045F * (float) Math.sin(time * 0.65 - t * 8.0);
            rw[i] = 0.56F - 0.16F * t + wave;
            rh[i] = 0.50F - 0.14F * t + wave;

            if (i > 0) {
                float dzz = z[i] - z[i - 1];
                float dyy = y[i] - y[i - 1];
                s[i] = s[i - 1] + (float) Math.sqrt(dzz * dzz + dyy * dyy);
            }
        }

        int topRgb = brighten(rgb, 1.22F);
        int botRgb = darken(rgb, 0.82F);
        float scroll = time == 0.0 ? 0F : (float) ((time * 0.16) % 1.0);

        for (int i = 0; i < n; i++) {
            float v0 = s[i] / 12.0F - scroll;
            float v1 = s[i + 1] / 12.0F - scroll;

            // Canonical SOUTH (+Z) ring vertices at segment i (0) and i+1 (1)
            float tlx0 = 8F - rw[i], trx0 = 8F + rw[i];
            float tly0 = y[i] + ny[i] * rh[i], tlz0 = z[i] + nz[i] * rh[i];
            float bly0 = y[i] - ny[i] * rh[i], blz0 = z[i] - nz[i] * rh[i];

            float tlx1 = 8F - rw[i + 1], trx1 = 8F + rw[i + 1];
            float tly1 = y[i + 1] + ny[i + 1] * rh[i + 1], tlz1 = z[i + 1] + nz[i + 1] * rh[i + 1];
            float bly1 = y[i + 1] - ny[i + 1] * rh[i + 1], blz1 = z[i + 1] - nz[i + 1] * rh[i + 1];

            // Top face: TL1, TR1, TR0, TL0
            float tny = (ny[i] + ny[i + 1]) * 0.5F;
            float tnz = (nz[i] + nz[i + 1]) * 0.5F;
            pushQuad(dir, topRgb, light, 0F, tny, tnz,
                    tlx1, tly1, tlz1, 0.15F, v1,
                    trx1, tly1, tlz1, 0.85F, v1,
                    trx0, tly0, tlz0, 0.85F, v0,
                    tlx0, tly0, tlz0, 0.15F, v0);

            // Bottom face: BL0, BR0, BR1, BL1
            pushQuad(dir, botRgb, light, 0F, -tny, -tnz,
                    tlx0, bly0, blz0, 0.15F, v0,
                    trx0, bly0, blz0, 0.85F, v0,
                    trx1, bly1, blz1, 0.85F, v1,
                    tlx1, bly1, blz1, 0.15F, v1);

            // Right face (+X): TR1, BR1, BR0, TR0
            pushQuad(dir, rgb, light, 1F, 0F, 0F,
                    trx1, tly1, tlz1, 0.15F, v1,
                    trx1, bly1, blz1, 0.85F, v1,
                    trx0, bly0, blz0, 0.85F, v0,
                    trx0, tly0, tlz0, 0.15F, v0);

            // Left face (-X): BL1, TL1, TL0, BL0
            pushQuad(dir, rgb, light, -1F, 0F, 0F,
                    tlx1, bly1, blz1, 0.15F, v1,
                    tlx1, tly1, tlz1, 0.85F, v1,
                    tlx0, tly0, tlz0, 0.85F, v0,
                    tlx0, bly0, blz0, 0.15F, v0);
        }
    }

    private void pushQuad(Direction dir, int rgb, int light, float nx, float ny, float nz,
                          float x0, float y0, float z0, float u0, float v0,
                          float x1, float y1, float z1, float u1, float v1,
                          float x2, float y2, float z2, float u2, float v2,
                          float x3, float y3, float z3, float u3, float v3) {
        if ((count + 1) * STRIDE > data.length) {
            data = java.util.Arrays.copyOf(data, data.length * 2);
        }
        int o = count * STRIDE;
        float rnx = rotNx(dir, nx, nz);
        float rnz = rotNz(dir, nx, nz);

        data[o] = rotX(dir, x0, z0); data[o + 1] = y0; data[o + 2] = rotZ(dir, x0, z0); data[o + 3] = u0; data[o + 4] = v0;
        data[o + 5] = rotX(dir, x1, z1); data[o + 6] = y1; data[o + 7] = rotZ(dir, x1, z1); data[o + 8] = u1; data[o + 9] = v1;
        data[o + 10] = rotX(dir, x2, z2); data[o + 11] = y2; data[o + 12] = rotZ(dir, x2, z2); data[o + 13] = u2; data[o + 14] = v2;
        data[o + 15] = rotX(dir, x3, z3); data[o + 16] = y3; data[o + 17] = rotZ(dir, x3, z3); data[o + 18] = u3; data[o + 19] = v3;
        data[o + 20] = rnx;
        data[o + 21] = ny;
        data[o + 22] = rnz;
        data[o + 23] = (rgb >> 16) & 255;
        data[o + 24] = (rgb >> 8) & 255;
        data[o + 25] = rgb & 255;
        data[o + 26] = 255F;
        data[o + 27] = light;
        count++;
    }

    private static float rotX(Direction dir, float x, float z) {
        return switch (dir) {
            case SOUTH -> x;
            case NORTH -> 16F - x;
            case EAST -> z;
            case WEST -> 16F - z;
            default -> x;
        };
    }

    private static float rotZ(Direction dir, float x, float z) {
        return switch (dir) {
            case SOUTH -> z;
            case NORTH -> 16F - z;
            case EAST -> 16F - x;
            case WEST -> x;
            default -> z;
        };
    }

    private static float rotNx(Direction dir, float nx, float nz) {
        return switch (dir) {
            case SOUTH -> nx;
            case NORTH -> -nx;
            case EAST -> nz;
            case WEST -> -nz;
            default -> nx;
        };
    }

    private static float rotNz(Direction dir, float nx, float nz) {
        return switch (dir) {
            case SOUTH -> nz;
            case NORTH -> -nz;
            case EAST -> -nx;
            case WEST -> nx;
            default -> nz;
        };
    }

    private static int brighten(int rgb, float factor) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 255) * factor));
        int g = Math.min(255, Math.round(((rgb >> 8) & 255) * factor));
        int b = Math.min(255, Math.round((rgb & 255) * factor));
        return (r << 16) | (g << 8) | b;
    }

    private static int darken(int rgb, float factor) {
        int r = Math.max(0, Math.round(((rgb >> 16) & 255) * factor));
        int g = Math.max(0, Math.round(((rgb >> 8) & 255) * factor));
        int b = Math.max(0, Math.round((rgb & 255) * factor));
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public void render(PoseStack.Pose pose, VertexConsumer vc) {
        for (int i = 0; i < count; i++) {
            int o = i * STRIDE;
            float nx = data[o + 20];
            float ny = data[o + 21];
            float nz = data[o + 22];
            int r = (int) data[o + 23];
            int g = (int) data[o + 24];
            int b = (int) data[o + 25];
            int a = (int) data[o + 26];
            int light = (int) data[o + 27];
            for (int v = 0; v < 4; v++) {
                int p = o + v * 5;
                vc.addVertex(pose, data[p] / 16F, data[p + 1] / 16F, data[p + 2] / 16F)
                        .setColor(r, g, b, a)
                        .setUv(data[p + 3], data[p + 4])
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }
}
