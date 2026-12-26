package dev.lumen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lumen.Config.Feature;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class WorldFx {
    private record Ring(Vec3 pos, long born, double radius, double life) {}
    private record Line(Vec3 a, Vec3 b, long born) {}
    private record Spark(Vec3 pos, Vec3 vel, long born, double phase, boolean heart) {}
    private record Beam(Vec3 pos, long born) {}
    record Damage(float amount, long born) {}

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final List<Ring> rings = new ArrayList<>();
    private static final List<Line> trail = new ArrayList<>();
    private static final List<Line> lines = new ArrayList<>();
    private static final List<Spark> sparks = new ArrayList<>();
    private static final List<Beam> beams = new ArrayList<>();
    static final List<Damage> damage = new ArrayList<>();
    private static ClientLevel lastLevel;
    private static boolean wasOnGround = true;
    private static double walked;
    private static float lastHealth;
    static LivingEntity target;
    static long targetUntil, lastHit;
    static int combo, kills;
    static double reach;

    static double age(long born) { return (System.nanoTime() - born) / 1.0e9; }

    static void tick(Minecraft mc) {
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            rings.clear(); trail.clear(); lines.clear(); sparks.clear(); beams.clear(); damage.clear();
            target = null;
        }
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;

        long now = System.nanoTime();
        Vec3 pos = new Vec3(p.getX(), p.getY(), p.getZ());
        Vec3 old = new Vec3(p.xo, p.yo, p.zo);
        double moved = pos.distanceTo(old);
        boolean ground = p.onGround();
        if (Feature.JUMP.on && wasOnGround && !ground && p.getDeltaMovement().y > 0) ring(pos, 1.7, 1.0);
        if (Feature.LAND.on && !wasOnGround && ground) ring(pos, 2.3, 0.7);
        wasOnGround = ground;
        if (ground && moved < 2) walked += moved;
        if (Feature.STEPS.on && walked > 0.9) {
            walked = 0;
            ring(pos, 0.28, 1.6);
        }
        if (moved > 0.05 && moved < 4) {
            if (Feature.TRAIL.on) trail.add(new Line(old, pos, now));
            if (Feature.LINE.on) lines.add(new Line(old.add(0, 0.9, 0), pos.add(0, 0.9, 0), now));
        }
        if (Feature.PROJECTILES.on) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Projectile)) continue;
                Vec3 a = new Vec3(e.xo, e.yo, e.zo), b = new Vec3(e.getX(), e.getY(), e.getZ());
                if (a.distanceToSqr(b) > 0.02) lines.add(new Line(a, b, now));
            }
        }

        if (target != null) {
            float health = target.getHealth();
            if (health < lastHealth) damage.add(new Damage(lastHealth - health, now));
            lastHealth = health;
            if (target.isDeadOrDying()) onKill(mc, target);
            else if (target.isRemoved() || now > targetUntil) target = null;
        }
        if (age(lastHit) > 3 || p.hurtTime > 0) combo = 0;

        trail.removeIf(t -> age(t.born) > 0.7);
        lines.removeIf(t -> age(t.born) > 1.2);
        rings.removeIf(r -> age(r.born) > r.life);
        sparks.removeIf(s -> age(s.born) > 0.9);
        beams.removeIf(b -> age(b.born) > 1.5);
        damage.removeIf(d -> age(d.born) > 1.0);
    }

    private static void ring(Vec3 pos, double radius, double life) {
        rings.add(new Ring(pos.add(0, 0.03, 0), System.nanoTime(), radius, life));
    }

    private static void onKill(Minecraft mc, LivingEntity e) {
        kills++;
        if (Feature.BEAM.on) beams.add(new Beam(new Vec3(e.getX(), e.getY(), e.getZ()), System.nanoTime()));
        if (Feature.KILL_SOUND.on) mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.5f, 1.4f);
        Hud.message("Убит: " + e.getName().getString());
        target = null;
    }

    static void onHit(LivingEntity e) {
        Minecraft mc = Minecraft.getInstance();
        if (e != target) lastHealth = e.getHealth();
        target = e;
        lastHit = System.nanoTime();
        targetUntil = lastHit + 4_000_000_000L;
        combo++;
        Vec3 eye = mc.player.getEyePosition();
        AABB box = e.getBoundingBox();
        reach = eye.distanceTo(new Vec3(Math.clamp(eye.x, box.minX, box.maxX),
                Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ)));
        if (Feature.HIT_SOUND.on) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35f, 1.6f);
        Vec3 center = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ());
        if (Feature.WAVE.on) rings.add(new Ring(center, lastHit, 1.2, 0.45));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 24; i++) {
            boolean heart = i >= 18;
            if (heart ? !Feature.HEARTS.on : !Feature.SPARKS.on) continue;
            Vec3 vel = new Vec3(r.nextDouble(-2, 2), r.nextDouble(-0.5, 2.5), r.nextDouble(-2, 2));
            sparks.add(new Spark(center, vel, lastHit, r.nextDouble(), heart));
        }
    }

    static void render(LevelSubmitContext context) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = context.levelState().cameraRenderState.pos;

        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugFilledBox(),
                (pose, buffer) -> {
                    Draw d = new Draw(pose, buffer, cam);
                    Vec3 me = p.getPosition(partial);
                    if (!mc.options.getCameraType().isFirstPerson() && !p.isInvisible()) body(d, p, me, partial);
                    around(d, me);
                    effects(d, cam);
                    LivingEntity t = target;
                    if (t != null) target(d, t, t.getPosition(partial));
                    if (Feature.BLOCK.on && mc.hitResult instanceof BlockHitResult hit
                            && hit.getType() == HitResult.Type.BLOCK) {
                        BlockPos b = hit.getBlockPos();
                        d.box(new AABB(b).inflate(0.004), 0.14f);
                    }
                });
    }

    /** То, что надето на самого игрока (видно от третьего лица). */
    private static void body(Draw d, LocalPlayer p, Vec3 me, float partial) {
        Vec3 head = me.add(0, p.getBbHeight() + 0.08, 0);
        if (Feature.HAT.on) {
            Vec3 tip = head.add(0, 0.3, 0);
            for (int i = 0; i < 64; i++) {
                double k = i / 64.0, n = (i + 1) / 64.0;
                d.quad(tip, Config.color(k, 0.85f), at(head, 0.62, k * Mth.TWO_PI), Config.color(k, 0.35f),
                        at(head, 0.62, n * Mth.TWO_PI), Config.color(n, 0.35f), tip, Config.color(n, 0.85f));
            }
            d.ring(head, 0.6, 0.65, 1f, 1f);
            d.ring(head, 0.65, 0.75, 0.5f, 0f);
        }
        if (Feature.HALO.on) {
            Vec3 c = head.add(0, Feature.HAT.on ? 0.5 : 0.25, 0);
            d.ring(c, 0.27, 0.33, 1f, 1f);
            d.ring(c, 0.33, 0.46, 0.45f, 0f);
            d.ring(c, 0.16, 0.27, 0f, 0.45f);
        }
        if (Feature.WINGS.on) {
            double yaw = Math.toRadians(Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
            Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
            Vec3 root = me.add(0, p.getBbHeight() * 0.72, 0).subtract(forward.scale(0.22));
            double flap = 0.55 + 0.3 * Math.sin(System.nanoTime() / 2.5e8);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 out = right.scale(side * Math.cos(flap)).subtract(forward.scale(Math.sin(flap)));
                for (int i = 0; i < 6; i++) {
                    Vec3 end = root.add(out.scale(1.15 - i * 0.12)).add(0, 0.65 - i * 0.23, 0);
                    Vec3 mid = root.add(out.scale(0.5)).add(0, 0.25 - i * 0.14, 0);
                    int c = Config.color(i * 0.09, 0.75f);
                    d.quad(root, c, mid, c, end, Config.color(i * 0.09, 0.1f), mid.add(0, -0.16, 0), c);
                }
            }
        }
    }

    private static void around(Draw d, Vec3 me) {
        double time = System.nanoTime() / 1.0e9;
        if (Feature.AURA.on) {
            for (int i = 0; i < 2; i++) {
                double k = (time * 0.6 + i * 0.5) % 1;
                d.ring(me.add(0, 0.04, 0), 0.4 + k * 0.6, 0.55 + k * 0.7, (float) (1 - k) * 0.7f, 0f);
            }
        }
        if (Feature.ORBS.on) {
            for (int i = 0; i < 3; i++) {
                for (int tail = 0; tail < 8; tail++) {
                    double a = time * 2 + i * Mth.TWO_PI / 3 - tail * 0.09;
                    Vec3 c = at(me.add(0, 1 + 0.45 * Math.sin(a * 1.3 + i), 0), 0.95, a);
                    d.glow(c, 0.11 * (1 - tail / 9.0), Config.color(i / 3.0, 0.8f - tail * 0.09f), false);
                }
            }
        }
        if (Feature.FIREFLIES.on) field(d, me, time, 45, 18, 6, 0.09, 0);
        if (Feature.SNOW.on) field(d, me, time, 110, 16, 9, 0.045, 1.2);
        if (Feature.STARS.on) field(d, me.add(0, 14, 0), time, 70, 50, 8, 0.16, 0);
    }

    /** Частицы без состояния: привязаны к миру и переносятся, когда игрок уходит далеко. */
    private static void field(Draw d, Vec3 me, double time, int count, double size, double height,
                              double radius, double fall) {
        for (int i = 0; i < count; i++) {
            double x = me.x + wrap(hash(i) * size + Math.sin(time * 0.5 + i) * 0.6 - me.x, size);
            double z = me.z + wrap(hash(i + 500) * size + Math.cos(time * 0.4 + i) * 0.6 - me.z, size);
            double y = fall > 0 ? me.y + wrap(hash(i + 900) * height - time * fall - me.y, height) + 2
                    : me.y + 0.5 + hash(i + 900) * height + Math.sin(time + i) * 0.3;
            float alpha = (float) (0.55 + 0.4 * Math.sin(time * 2 + i * 1.7));
            int color = fall > 0 ? 0xD0FFFFFF : Config.color(hash(i), alpha);
            d.glow(new Vec3(x, y, z), radius, color, false);
        }
    }

    private static double hash(int i) {
        double v = Math.sin(i * 127.1) * 43758.5453;
        return v - Math.floor(v);
    }

    private static double wrap(double v, double size) { return v - Math.floor(v / size + 0.5) * size; }

    private static void effects(Draw d, Vec3 cam) {
        for (Ring r : rings) {
            double t = Math.min(age(r.born) / r.life, 1);
            double radius = r.radius * (0.15 + 0.85 * (1 - Math.pow(1 - t, 3)));
            float fade = (float) (1 - t);
            d.ring(r.pos, radius * 0.6, radius, 0f, fade * 0.7f);
            d.ring(r.pos, radius, radius + 0.03, fade, fade);
            d.ring(r.pos, radius + 0.03, radius * 1.15 + 0.05, fade * 0.45f, 0f);
        }
        for (Line l : trail) {
            float f = (float) Math.max(0, 1 - age(l.born) / 0.7) * 0.55f;
            d.ribbon(l.a, l.b, 0.1, 0.55, 0, f);
            d.ribbon(l.a, l.b, 0.55, 1.0, f, 0);
        }
        for (Line l : lines) {
            float f = (float) Math.max(0, 1 - age(l.born) / 1.2);
            d.ribbon(l.a, l.b, -0.025, 0.025, f, f);
        }
        for (Spark s : sparks) {
            double t = age(s.born), travel = (1 - Math.exp(-3 * t)) / 3;
            Vec3 pos = s.pos.add(s.vel.scale(travel)).add(0, (s.heart ? 0.5 : -1.5) * t * t, 0);
            float fade = (float) Math.max(0, 1 - t / 0.9);
            d.glow(pos, (s.heart ? 0.14 : 0.11) * fade, Config.color(s.phase, fade * 0.8f), s.heart);
            if (!s.heart) d.glow(pos, 0.03 * fade, 0xFFFFFF | (int) (fade * 255) << 24, false);
        }
        for (Beam b : beams) {
            float fade = (float) Math.max(0, 1 - age(b.born) / 1.5);
            Vec3 side = cam.subtract(b.pos).cross(UP).normalize().scale(0.45 * fade);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 edge = b.pos.add(side.scale(s));
                d.quad(b.pos, Config.color(0, fade), edge, Config.color(0, 0),
                        edge.add(0, 12, 0), Config.color(0.4, 0), b.pos.add(0, 12, 0), Config.color(0.4, 0));
            }
            double k = age(b.born);
            d.ring(b.pos.add(0, 0.05, 0), k * 2, k * 2 + 0.2, fade, 0f);
        }
    }

    private static void target(Draw d, LivingEntity e, Vec3 pos) {
        double time = System.nanoTime() / 1.0e9;
        if (Feature.MARKER.on) {
            Vec3 c = pos.add(0, e.getBbHeight() * (0.5 + 0.35 * Math.sin(time * 2.5)), 0);
            double r = e.getBbWidth() * 0.85;
            d.ring(c, r, r + 0.04, 1f, 1f);
            d.ring(c, r + 0.04, r + 0.18, 0.5f, 0f);
            d.ring(c, r - 0.12, r, 0f, 0.4f);
        }
        if (Feature.GHOSTS.on) {
            for (int i = 0; i < 3; i++) {
                for (int tail = 0; tail < 16; tail++) {
                    double a = time * 3.5 - tail * 0.08 + i * 2.1;
                    Vec3 c = at(pos.add(0, e.getBbHeight() * 0.5 + 0.6 * Math.sin(a * 0.7 + i * 2), 0), 0.75, a);
                    d.glow(c, 0.16 * (1 - tail / 18.0), Config.color(i / 3.0, 0.6f - tail * 0.035f), false);
                }
            }
        }
        if (Feature.BOX.on) {
            double half = e.getBbWidth() / 2;
            d.box(new AABB(pos.x - half, pos.y, pos.z - half,
                    pos.x + half, pos.y + e.getBbHeight(), pos.z + half), 0.12f);
        }
    }

    private static Vec3 at(Vec3 c, double radius, double angle) {
        return c.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    /** Квады пишутся с двух сторон, чтобы их не отрезал culling. */
    private record Draw(PoseStack.Pose pose, VertexConsumer buffer, Vec3 cam) {
        void vertex(Vec3 v, int color) {
            buffer.addVertex(pose, (float) (v.x - cam.x), (float) (v.y - cam.y), (float) (v.z - cam.z))
                    .setColor(color);
        }

        void quad(Vec3 a, int ca, Vec3 b, int cb, Vec3 c, int cc, Vec3 e, int ce) {
            vertex(a, ca); vertex(b, cb); vertex(c, cc); vertex(e, ce);
            vertex(e, ce); vertex(c, cc); vertex(b, cb); vertex(a, ca);
        }

        void ring(Vec3 c, double r0, double r1, float a0, float a1) {
            for (int i = 0; i < 64; i++) {
                double k = i / 64.0, n = (i + 1) / 64.0, u = k * Mth.TWO_PI, v = n * Mth.TWO_PI;
                quad(at(c, r0, u), Config.color(k, a0), at(c, r1, u), Config.color(k, a1),
                        at(c, r1, v), Config.color(n, a1), at(c, r0, v), Config.color(n, a0));
            }
        }

        void ribbon(Vec3 a, Vec3 b, double low, double high, float alphaLow, float alphaHigh) {
            quad(a.add(0, low, 0), Config.color(0, alphaLow), a.add(0, high, 0), Config.color(0, alphaHigh),
                    b.add(0, high, 0), Config.color(0.1, alphaHigh), b.add(0, low, 0), Config.color(0.1, alphaLow));
        }

        /** Мягкое свечение лицом к камере: круг или сердечко. */
        void glow(Vec3 c, double radius, int color, boolean heart) {
            Vec3 look = cam.subtract(c).normalize();
            Vec3 right = UP.cross(look).normalize();
            Vec3 up = look.cross(right).normalize();
            int edge = heart ? color : color & 0xFFFFFF;
            int steps = heart ? 24 : 12;
            Vec3 previous = null;
            for (int i = 0; i <= steps; i++) {
                double t = Mth.TWO_PI * i / steps;
                double x = heart ? Math.pow(Math.sin(t), 3) : Math.cos(t);
                double y = heart ? (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t)
                        - Math.cos(4 * t)) / 16 : Math.sin(t);
                Vec3 next = c.add(right.scale(x * radius)).add(up.scale(y * radius));
                if (previous != null) quad(c, color, previous, edge, next, edge, c, color);
                previous = next;
            }
        }

        void box(AABB b, float alpha) {
            Vec3[] v = new Vec3[8];
            for (int i = 0; i < 8; i++) {
                v[i] = new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY,
                        (i & 4) == 0 ? b.minZ : b.maxZ);
            }
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
            int fill = Config.color(0, alpha), line = Config.color(0.2, 0.9f);
            for (int[] f : faces) {
                quad(v[f[0]], fill, v[f[1]], fill, v[f[2]], fill, v[f[3]], fill);
                for (int i = 0; i < 4; i++) {
                    Vec3 a = v[f[i]], z = v[f[(i + 1) % 4]];
                    Vec3 width = z.subtract(a).cross(cam.subtract(a)).normalize().scale(0.008);
                    quad(a.subtract(width), line, a.add(width), line, z.add(width), line, z.subtract(width), line);
                }
            }
        }
    }
}
