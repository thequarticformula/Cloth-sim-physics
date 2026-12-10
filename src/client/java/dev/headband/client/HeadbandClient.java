package dev.headband.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class HeadbandClient implements ClientModInitializer {
    private static final Identifier TAIL_TEXTURE =
            Identifier.fromNamespaceAndPath("headband", "textures/entity/tail.png");

    // ---- shape knobs ----
    static final double KNOT_BACK = 0.33;   // how far behind the neck pivot the knot sits
    static final double KNOT_UP = 0.31;     // how high above the neck pivot (band height)
    static final double TAIL_SPREAD = 0.05; // sideways gap between the two tails
    static final float TAIL_WIDTH = 0.075f; // ribbon width at the knot (blocks)
    static final double NECK_BELOW_EYE = 0.12;

    /** Per-player physics state. */
    static final class State {
        final RibbonSim left = new RibbonSim(11, 0.075, 0.0);
        final RibbonSim right = new RibbonSim(13, 0.075, 1.7);
        double[] lastAnchor;
        float lastYaw, yaw;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static double time;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(HeadbandClient::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(HeadbandClient::render);
    }

    static boolean wearsHeadband(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(Items.NETHERITE_HELMET);
    }

    // ------------------------------------------------------------------ physics tick (20/s)

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            if (mc.level == null) STATES.clear();
            return;
        }
        time += 1.0;
        Set<Integer> seen = new HashSet<>();

        for (Player p : mc.level.players()) {
            if (!wearsHeadband(p)) continue;
            seen.add(p.getId());
            State s = STATES.computeIfAbsent(p.getId(), k -> new State());

            float yaw = p.getYHeadRot();
            float pitch = p.getXRot();
            double[] right = rightVec(yaw);

            double[] a1 = knot(p.getX(), p.getEyeY(), p.getZ(), yaw, pitch, -TAIL_SPREAD);
            double[] a2 = knot(p.getX(), p.getEyeY(), p.getZ(), yaw, pitch, TAIL_SPREAD);

            boolean teleported = s.lastAnchor == null
                    || dist2(s.lastAnchor, a1) > 9.0;
            if (teleported) {
                s.left.reset(a1[0], a1[1], a1[2]);
                s.right.reset(a2[0], a2[1], a2[2]);
            }
            s.lastAnchor = a1;
            s.lastYaw = s.yaw;
            s.yaw = yaw;

            // ambient wind: slowly turning direction + gusts. Stronger when it rains.
            double dir = time * 0.004;
            double gust = 0.55 + 0.45 * Math.sin(time * 0.07) * Math.sin(time * 0.023 + 1.3);
            double strength = (mc.level.isRaining() ? 0.06 : 0.035) * gust;
            double[] air = {Math.cos(dir) * strength, 0.004, Math.sin(dir) * strength};

            double neck = p.getEyeY() - NECK_BELOW_EYE;
            double[] body = {p.getX(), p.getZ(), p.getY() + 0.1, neck, 0.29, neck + 0.25, 0.30};

            s.left.tick(a1, air, right, body, time);
            s.right.tick(a2, air, right, body, time);
        }
        STATES.keySet().retainAll(seen);
    }

    /** Knot position behind the head, following head yaw and pitch (nodding moves it too). */
    private static double[] knot(double x, double eyeY, double z, float yawDeg, float pitchDeg, double sideOff) {
        double yaw = Math.toRadians(yawDeg), pitch = Math.toRadians(pitchDeg);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);       // horizontal forward
        double[] r = rightVec(yawDeg);
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        // tilted forward/up of the head
        double tfx = fx * cp, tfy = -sp, tfz = fz * cp;
        double tux = fx * sp, tuy = cp, tuz = fz * sp;
        double neck = eyeY - NECK_BELOW_EYE;
        return new double[]{
                x + tux * KNOT_UP - tfx * KNOT_BACK + r[0] * sideOff,
                neck + tuy * KNOT_UP - tfy * KNOT_BACK,
                z + tuz * KNOT_UP - tfz * KNOT_BACK + r[2] * sideOff
        };
    }

    private static double[] rightVec(float yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        return new double[]{-Math.cos(yaw), 0, -Math.sin(yaw)};
    }

    private static double dist2(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return dx * dx + dy * dy + dz * dz;
    }

    // ------------------------------------------------------------------ rendering (every frame)

    private static void render(WorldRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || STATES.isEmpty()) return;

        PoseStack matrices = ctx.matrices();
        MultiBufferSource buffers = ctx.consumers();
        if (matrices == null || buffers == null) return;

        Vec3 cam = ctx.worldState().cameraRenderState.pos;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutoutNoCull(TAIL_TEXTURE));
        PoseStack.Pose pose = matrices.last();

        for (Player p : mc.level.players()) {
            State s = STATES.get(p.getId());
            if (s == null || !wearsHeadband(p) || p.isInvisible()) continue;
            if (p == mc.player && mc.options.getCameraType().isFirstPerson()) continue;

            BlockPos bp = BlockPos.containing(p.getX(), p.getEyeY(), p.getZ());
            int light = LightTexture.pack(
                    mc.level.getBrightness(LightLayer.BLOCK, bp),
                    mc.level.getBrightness(LightLayer.SKY, bp));

            float yaw = Mth.rotLerp(pt, s.lastYaw, s.yaw);
            double[] right = rightVec(yaw);
            drawTail(vc, pose, s.left, pt, cam, right, light);
            drawTail(vc, pose, s.right, pt, cam, right, light);
        }
    }

    private static void drawTail(VertexConsumer vc, PoseStack.Pose pose, RibbonSim sim, float pt,
                                 Vec3 cam, double[] right, int light) {
        int n = sim.n;
        float[][] pts = new float[n][3];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < 3; k++) {
                double v = Mth.lerp(pt, sim.last[i][k], sim.pos[i][k]);
                pts[i][k] = (float) (v - (k == 0 ? cam.x : k == 1 ? cam.y : cam.z));
            }
        }

        // width direction per point: the head's right vector, flattened against the ribbon direction
        float[][] w = new float[n][3];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float dx = pts[b][0] - pts[a][0], dy = pts[b][1] - pts[a][1], dz = pts[b][2] - pts[a][2];
            float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl < 1e-6f) { dx = 0; dy = -1; dz = 0; dl = 1; }
            dx /= dl; dy /= dl; dz /= dl;
            float dot = (float) (right[0] * dx + right[2] * dz);
            float wx = (float) right[0] - dx * dot, wy = -dy * dot, wz = (float) right[2] - dz * dot;
            float wl = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
            if (wl < 1e-4f) { wx = -dz; wy = 0; wz = dx; wl = (float) Math.sqrt(wx * wx + wz * wz) + 1e-6f; }
            float t = (float) i / (n - 1);
            float half = TAIL_WIDTH * 0.5f * (1.0f - 0.25f * t);   // slight taper
            w[i][0] = wx / wl * half; w[i][1] = wy / wl * half; w[i][2] = wz / wl * half;
        }

        for (int i = 0; i < n - 1; i++) {
            float v0 = (float) i / (n - 1), v1 = (float) (i + 1) / (n - 1);
            float[] p0 = pts[i], p1 = pts[i + 1], w0 = w[i], w1 = w[i + 1];
            // normal = segment direction x width
            float sx = p1[0] - p0[0], sy = p1[1] - p0[1], sz = p1[2] - p0[2];
            float nx = sy * w0[2] - sz * w0[1], ny = sz * w0[0] - sx * w0[2], nz = sx * w0[1] - sy * w0[0];
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-7f) { nx = 0; ny = 1; nz = 0; nl = 1; }
            nx /= nl; ny /= nl; nz /= nl;

            vertex(vc, pose, p0[0] - w0[0], p0[1] - w0[1], p0[2] - w0[2], 0, v0, light, nx, ny, nz);
            vertex(vc, pose, p0[0] + w0[0], p0[1] + w0[1], p0[2] + w0[2], 1, v0, light, nx, ny, nz);
            vertex(vc, pose, p1[0] + w1[0], p1[1] + w1[1], p1[2] + w1[2], 1, v1, light, nx, ny, nz);
            vertex(vc, pose, p1[0] - w1[0], p1[1] - w1[1], p1[2] - w1[2], 0, v1, light, nx, ny, nz);
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, int light, float nx, float ny, float nz) {
        vc.addVertex(pose, x, y, z)
                .setColor(0xFFFFFFFF)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
