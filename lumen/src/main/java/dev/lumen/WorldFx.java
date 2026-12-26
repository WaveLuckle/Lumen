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
    private record Ring(Vec3 pos, long born, double radius, double life, Feature feature) {}
    private record Line(Vec3 a, Vec3 b, long born, Feature feature) {}
    private record Spark(Vec3 pos, Vec3 vel, long born, double phase, boolean heart, Feature feature) {}
    private record Beam(Vec3 pos, long born, Feature feature) {}
    record Damage(float amount, long born, Feature feature) {}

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
    private static int projectileScanTick;
    static LivingEntity target;
    static long targetUntil, lastHit;
    static int combo, kills;
    static int hits;
    static long healBorn, absorbBorn;
    static float healedAmount, absorbedAmount;
    static boolean lastCrit;
    static double reach;
    private static float lastPlayerHealth;
    private static float lastPlayerAbsorption;

    static double age(long born) { return (System.nanoTime() - born) / 1.0e9; }

    static void tick(Minecraft mc) {
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            rings.clear(); trail.clear(); lines.clear(); sparks.clear(); beams.clear(); damage.clear();
            target = null;
            lastPlayerHealth = 0;
            lastPlayerAbsorption = 0;
        }
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        if (lastPlayerHealth > 0 && p.getHealth() > lastPlayerHealth) {
            healedAmount = p.getHealth() - lastPlayerHealth;
            healBorn = System.nanoTime();
        }
        if (lastPlayerAbsorption > 0 && p.getAbsorptionAmount() > lastPlayerAbsorption) {
            absorbedAmount = p.getAbsorptionAmount() - lastPlayerAbsorption;
            absorbBorn = System.nanoTime();
        }
        lastPlayerHealth = p.getHealth();
        lastPlayerAbsorption = p.getAbsorptionAmount();

        long now = System.nanoTime();
        Vec3 pos = new Vec3(p.getX(), p.getY(), p.getZ());
        Vec3 old = new Vec3(p.xo, p.yo, p.zo);
        double moved = pos.distanceTo(old);
        boolean ground = p.onGround();
        if (Feature.JUMP.on && wasOnGround && !ground && p.getDeltaMovement().y > 0) ring(pos, 1.7, 1.0, Feature.JUMP);
        if ((Feature.LAND.on || Feature.LANDING_DUST.on) && !wasOnGround && ground) {
            ring(pos, Feature.LANDING_DUST.on ? 1.1 : 2.3, Feature.LANDING_DUST.on ? 0.45 : 0.7,
                    Feature.LANDING_DUST.on ? Feature.LANDING_DUST : Feature.LAND);
        }
        wasOnGround = ground;
        if (ground && moved < 2) walked += moved;
        if ((Feature.STEPS.on || Feature.GLOW_FOOTSTEPS.on) && walked > 0.9) {
            walked = 0;
            ring(pos, Feature.GLOW_FOOTSTEPS.on ? 0.2 : 0.28, Feature.GLOW_FOOTSTEPS.on ? 0.55 : 1.6,
                    Feature.GLOW_FOOTSTEPS.on ? Feature.GLOW_FOOTSTEPS : Feature.STEPS);
        }
        if (moved > 0.05 && moved < 4) {
            if (Feature.TRAIL.on) trail.add(new Line(old, pos, now, Feature.TRAIL));
            if (Feature.LINE.on) lines.add(new Line(old.add(0, 0.9, 0), pos.add(0, 0.9, 0), now, Feature.LINE));
        }
        if (Feature.PROJECTILES.on && projectileScanTick++ % 3 == 0) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Projectile)) continue;
                if (e.distanceToSqr(p) > 64) continue;
                Vec3 a = new Vec3(e.xo, e.yo, e.zo), b = new Vec3(e.getX(), e.getY(), e.getZ());
                if (a.distanceToSqr(b) > 0.02) lines.add(new Line(a, b, now, Feature.PROJECTILES));
            }
        }

        if (target != null) {
            float health = target.getHealth();
            if (Feature.DAMAGE.on && health < lastHealth) {
                damage.add(new Damage(lastHealth - health, now, Feature.DAMAGE));
            }
            lastHealth = health;
            if (target.isDeadOrDying()) onKill(mc, target);
            else if (target.isRemoved() || now > targetUntil) target = null;
        }
        if (age(lastHit) > 3 || p.hurtTime > 0) combo = 0;

        trail.removeIf(t -> age(t.born) > 0.7);
        lines.removeIf(t -> age(t.born) > 1.2);
        rings.removeIf(r -> age(r.born) > r.life);
        sparks.removeIf(s -> age(s.born) * Math.max(0.1f, s.feature.speed) > 0.9);
        beams.removeIf(b -> age(b.born) > 1.5);
        damage.removeIf(d -> age(d.born) > 1.0);
        trim(trail, 128);
        trim(lines, 384);
        trim(rings, 128);
        trim(sparks, 384);
        trim(beams, 64);
        trim(damage, 128);
    }

    private static <T> void trim(List<T> list, int maximum) {
        if (list.size() > maximum) list.subList(0, list.size() - maximum).clear();
    }

    private static void ring(Vec3 pos, double radius, double life, Feature feature) {
        rings.add(new Ring(pos.add(0, 0.03, 0), System.nanoTime(), radius, life, feature));
    }

    private static void onKill(Minecraft mc, LivingEntity e) {
        kills++;
        if (Feature.BEAM.on) beams.add(new Beam(new Vec3(e.getX(), e.getY(), e.getZ()), System.nanoTime(), Feature.BEAM));
        if (Feature.KILL_SOUND.on) mc.player.playSound(SoundEvents.PLAYER_LEVELUP,
                0.5f * Feature.KILL_SOUND.opacity, 1.4f * Feature.KILL_SOUND.speed);
        if (Feature.KILL_BURST.on || Feature.KILL_CONFETTI.on) {
            for (int i = 0; i < 12; i++) {
                ThreadLocalRandom random = ThreadLocalRandom.current();
                sparks.add(new Spark(new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ()),
                        new Vec3(random.nextDouble(-2, 2), random.nextDouble(0.2, 2.4), random.nextDouble(-2, 2)),
                        System.nanoTime(), random.nextDouble(), false,
                        Feature.KILL_CONFETTI.on ? Feature.KILL_CONFETTI : Feature.KILL_BURST));
            }
        }
        if (Feature.KILL_CONFETTI.on) ring(new Vec3(e.getX(), e.getY(), e.getZ()), 1.7, 0.8, Feature.KILL_CONFETTI);
        if (Feature.NOTIFY.on) Hud.message("Убит: " + e.getName().getString());
        target = null;
    }

    static void onHit(LivingEntity e) {
        Minecraft mc = Minecraft.getInstance();
        if (e != target) lastHealth = e.getHealth();
        target = e;
        lastHit = System.nanoTime();
        hits++;
        lastCrit = mc.player.fallDistance > 0 && !mc.player.onGround();
        targetUntil = lastHit + 4_000_000_000L;
        combo++;
        Vec3 eye = mc.player.getEyePosition();
        AABB box = e.getBoundingBox();
        reach = eye.distanceTo(new Vec3(Math.clamp(eye.x, box.minX, box.maxX),
                Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ)));
        if (Feature.HIT_SOUND.on) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP,
                0.35f * Feature.HIT_SOUND.opacity, 1.6f * Feature.HIT_SOUND.speed);
        Vec3 center = new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ());
        if (Feature.WAVE.on) ring(center, 1.2, 0.45, Feature.WAVE);
        if (Feature.DAMAGE_RING.on) ring(center, 1.2, 0.45, Feature.DAMAGE_RING);
        if (Feature.TARGET_PULSE.on) ring(center, 0.8, 0.55, Feature.TARGET_PULSE);
        if (Feature.CRIT_BURST.on && mc.player.fallDistance > 0) {
            ring(center, 1.6, 0.65, Feature.CRIT_BURST);
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int particleCount = Feature.SPARKS.on || Feature.HEARTS.on || Feature.CRIT_BURST.on && lastCrit
                ? Math.clamp(Math.round(24 * (Feature.SPARKS.on ? Feature.SPARKS.scale : 1f)), 6, 48) : 0;
        for (int i = 0; i < particleCount; i++) {
            boolean heart = i >= 18;
            if (heart ? !Feature.HEARTS.on : !Feature.SPARKS.on && !(Feature.CRIT_BURST.on && lastCrit)) continue;
            Vec3 vel = new Vec3(r.nextDouble(-2, 2), r.nextDouble(-0.5, 2.5), r.nextDouble(-2, 2));
            sparks.add(new Spark(center, vel, lastHit, r.nextDouble(), heart,
                    heart ? Feature.HEARTS : Feature.SPARKS.on ? Feature.SPARKS : Feature.CRIT_BURST));
        }
    }

    static void render(LevelSubmitContext context) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 cam = context.levelState().cameraRenderState.pos;
        if (!hasWorldEffects()) return;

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
                        double pulse = 0.12 + 0.04 * (0.5 + 0.5
                                * Math.sin(System.nanoTime() / 1.0e9 * Feature.BLOCK.speed));
                        d.box(new AABB(b).inflate(0.004 * Feature.BLOCK.scale),
                                (float) pulse * Feature.BLOCK.opacity);
                    }
                });
    }

    private static boolean hasWorldEffects() {
        return Feature.HAT.on || Feature.HALO.on || Feature.WINGS.on || Feature.ORBS.on || Feature.AURA.on
                || Feature.TRAIL.on || Feature.LINE.on || Feature.JUMP.on || Feature.LAND.on || Feature.STEPS.on
                || Feature.FIREFLIES.on || Feature.SNOW.on || Feature.STARS.on || Feature.BLOCK.on
                || Feature.PROJECTILES.on || Feature.RIBBON.on || Feature.GLYPHS.on || Feature.ORBITAL.on
                || Feature.AURORA.on || Feature.GLOW_FOOTSTEPS.on || Feature.DUST_PUFFS.on
                || Feature.LANDING_DUST.on || Feature.WATER_RIPPLES.on || Feature.SWIM_BUBBLES.on
                || Feature.SNOW_TRAIL.on || Feature.LEAF_TRAIL.on || Feature.PETAL_BURST.on
                || Feature.AMBIENT_MOTES.on || Feature.UNDERFOOT_SIGIL.on || Feature.BLOCK_PULSE.on
                || Feature.SPARKS.on || Feature.HEARTS.on || Feature.WAVE.on || Feature.MARKER.on
                || Feature.GHOSTS.on || Feature.BOX.on || Feature.BEAM.on || Feature.CRIT_BURST.on
                || Feature.DAMAGE_RING.on || Feature.TARGET_PULSE.on || !rings.isEmpty() || !trail.isEmpty()
                || !lines.isEmpty() || !sparks.isEmpty() || !beams.isEmpty();
    }

    /** То, что надето на самого игрока (видно от третьего лица). */
    private static void body(Draw d, LocalPlayer p, Vec3 me, float partial) {
        Vec3 head = me.add(0, p.getBbHeight() + 0.08, 0);
        if (Feature.HAT.on) {
            Vec3 tip = head.add(0, 0.3 * Feature.HAT.scale, 0);
            for (int i = 0; i < 48; i++) {
                double k = i / 48.0, n = (i + 1) / 48.0;
                d.quad(tip, Config.color(k + System.nanoTime() / 1.0e9 * Feature.HAT.speed, 0.85f * Feature.HAT.opacity),
                        at(head, 0.62 * Feature.HAT.scale, k * Mth.TWO_PI), Config.color(k, 0.35f * Feature.HAT.opacity),
                        at(head, 0.62 * Feature.HAT.scale, n * Mth.TWO_PI), Config.color(n, 0.35f * Feature.HAT.opacity),
                        tip, Config.color(n + System.nanoTime() / 1.0e9 * Feature.HAT.speed, 0.85f * Feature.HAT.opacity));
            }
            d.ring(head, 0.6 * Feature.HAT.scale, 0.65 * Feature.HAT.scale, Feature.HAT.opacity, Feature.HAT.opacity);
            d.ring(head, 0.65 * Feature.HAT.scale, 0.75 * Feature.HAT.scale,
                    0.5f * Feature.HAT.opacity, 0f);
        }
        if (Feature.HALO.on) {
            Vec3 c = head.add(0, (Feature.HAT.on ? 0.5 : 0.25) * Feature.HALO.scale, 0);
            float haloPulse = 0.75f + 0.25f * (float) Math.sin(System.nanoTime() / 1.0e9 * Feature.HALO.speed);
            d.ring(c, 0.27 * Feature.HALO.scale, 0.33 * Feature.HALO.scale,
                    Feature.HALO.opacity * haloPulse, Feature.HALO.opacity * haloPulse);
            d.ring(c, 0.33 * Feature.HALO.scale, 0.46 * Feature.HALO.scale,
                    0.45f * Feature.HALO.opacity * haloPulse, 0f);
            d.ring(c, 0.16 * Feature.HALO.scale, 0.27 * Feature.HALO.scale,
                    0f, 0.45f * Feature.HALO.opacity * haloPulse);
        }
        if (Feature.WINGS.on) {
            double yaw = Math.toRadians(Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
            Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
            Vec3 root = me.add(0, p.getBbHeight() * 0.72, 0).subtract(forward.scale(0.22));
            double flap = 0.55 + 0.3 * Math.sin(System.nanoTime() / 2.5e8 * Feature.WINGS.speed);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 out = right.scale(side * Math.cos(flap)).subtract(forward.scale(Math.sin(flap)));
                for (int i = 0; i < 6; i++) {
                    Vec3 end = root.add(out.scale((1.15 - i * 0.12) * Feature.WINGS.scale))
                            .add(0, (0.65 - i * 0.23) * Feature.WINGS.scale, 0);
                    Vec3 mid = root.add(out.scale(0.5 * Feature.WINGS.scale))
                            .add(0, (0.25 - i * 0.14) * Feature.WINGS.scale, 0);
                    int c = Config.color(i * 0.09, 0.75f * Feature.WINGS.opacity);
                    d.quad(root, c, mid, c, end, Config.color(i * 0.09, 0.1f * Feature.WINGS.opacity),
                            mid.add(0, -0.16 * Feature.WINGS.scale, 0), c);
                }
            }
        }
    }

    private static void around(Draw d, Vec3 me) {
        double time = System.nanoTime() / 1.0e9;
        if (Feature.AURA.on) {
            for (int i = 0; i < 2; i++) {
                double k = (time * 0.6 * Feature.AURA.speed + i * 0.5) % 1;
                d.ring(me.add(0, 0.04, 0), (0.4 + k * 0.6) * Feature.AURA.scale,
                        (0.55 + k * 0.7) * Feature.AURA.scale, (float) (1 - k) * 0.7f * Feature.AURA.opacity, 0f);
            }
        }
        if (Feature.ORBS.on) {
            for (int i = 0; i < 3; i++) {
                for (int tail = 0; tail < 8; tail++) {
                    double a = time * 2 * Feature.ORBS.speed + i * Mth.TWO_PI / 3 - tail * 0.09;
                    Vec3 c = at(me.add(0, 1 + 0.45 * Math.sin(a * 1.3 + i) * Feature.ORBS.scale, 0),
                            0.95 * Feature.ORBS.scale, a);
                    d.glow(c, 0.11 * (1 - tail / 9.0) * Feature.ORBS.scale,
                            Config.color(i / 3.0, (0.8f - tail * 0.09f) * Feature.ORBS.opacity), false);
                }
            }
        }
        if (Feature.FIREFLIES.on) field(d, me, time, 45, 18, 6, 0.09, 0, Feature.FIREFLIES);
        if (Feature.SNOW.on) field(d, me, time, 110, 16, 9, 0.045, 1.2, Feature.SNOW);
        if (Feature.STARS.on) field(d, me.add(0, 14, 0), time, 70, 50, 8, 0.16, 0, Feature.STARS);
        if (Feature.RIBBON.on) {
            for (int i = 0; i < 3; i++) {
                double a = time * Feature.RIBBON.speed + i * Mth.TWO_PI / 3;
                Vec3 c = at(me.add(0, 0.8 + Math.sin(a) * 0.12, 0), 0.55 * Feature.RIBBON.scale, a);
                d.glow(c, 0.12 * Feature.RIBBON.scale, Config.color(i / 3.0, Feature.RIBBON.opacity), false);
            }
        }
        if (Feature.GLYPHS.on || Feature.UNDERFOOT_SIGIL.on) {
            Vec3 origin = me.add(0, 0.04, 0);
            double r = (Feature.GLYPHS.on ? Feature.GLYPHS.scale : Feature.UNDERFOOT_SIGIL.scale) * 0.65;
            Feature f = Feature.GLYPHS.on ? Feature.GLYPHS : Feature.UNDERFOOT_SIGIL;
            d.ring(origin, r, r + 0.025 * f.scale, f.opacity, 0f);
            for (int i = 0; i < 4; i++) {
                double a = time * f.speed + i * Math.PI / 2;
                Vec3 mark = at(origin, r, a);
                d.glow(mark, 0.07 * f.scale, Config.color(i / 4.0, f.opacity), false);
            }
        }
        if (Feature.ORBITAL.on) {
            for (int i = 0; i < 3; i++) {
                double a = time * Feature.ORBITAL.speed + i * Mth.TWO_PI / 3;
                Vec3 c = at(me.add(0, 1 + Math.sin(a * 0.7) * 0.25, 0), 0.8 * Feature.ORBITAL.scale, a);
                d.glow(c, 0.09 * Feature.ORBITAL.scale, Config.color(i / 3.0, Feature.ORBITAL.opacity), false);
            }
        }
        if (Feature.AURORA.on) {
            for (int i = 0; i < 6; i++) {
                double a = time * Feature.AURORA.speed + i * 0.35;
                Vec3 a0 = me.add(Math.sin(a) * 1.8, 2 + i * 0.22, Math.cos(a) * 1.8);
                Vec3 b0 = a0.add(Math.sin(a + 0.7) * 1.5, 0.6, Math.cos(a + 0.7) * 1.5);
                d.quad(a0, Config.color(i / 6.0, 0f), a0.add(0, 0.45 * Feature.AURORA.scale, 0),
                        Config.color(i / 6.0, Feature.AURORA.opacity * 0.35f),
                        b0.add(0, 0.45 * Feature.AURORA.scale, 0), Config.color((i + 1) / 6.0, Feature.AURORA.opacity * 0.35f),
                        b0, Config.color((i + 1) / 6.0, 0f));
            }
        }
        if (Feature.GLOW_FOOTSTEPS.on) {
            double pulse = 0.18 + 0.04 * (0.5 + 0.5 * Math.sin(time * Feature.GLOW_FOOTSTEPS.speed));
            d.ring(me.add(0, 0.045, 0), pulse * Feature.GLOW_FOOTSTEPS.scale,
                    (pulse + 0.04) * Feature.GLOW_FOOTSTEPS.scale, Feature.GLOW_FOOTSTEPS.opacity, 0f);
        }
        if (Feature.DUST_PUFFS.on && pMoving(me)) field(d, me, time, 6, 2, 0.35,
                0.055, 0, Feature.DUST_PUFFS);
        if (Feature.LANDING_DUST.on && !rings.isEmpty()) field(d, me, time, 8, 1.2, 0.25,
                0.06, 0, Feature.LANDING_DUST);
        if (Feature.WATER_RIPPLES.on && Minecraft.getInstance().player.isInWater()) {
            double ripple = 0.25 + 0.08 * (0.5 + 0.5 * Math.sin(time * Feature.WATER_RIPPLES.speed));
            d.ring(me.add(0, 0.04, 0), ripple * Feature.WATER_RIPPLES.scale,
                    (ripple + 0.05) * Feature.WATER_RIPPLES.scale, Feature.WATER_RIPPLES.opacity, 0f);
        }
        if (Feature.SWIM_BUBBLES.on && Minecraft.getInstance().player.isInWater()) {
            field(d, me, time, 8, 1.5, 1.1, 0.055, 0, Feature.SWIM_BUBBLES);
        }
        if (Feature.SNOW_TRAIL.on) field(d, me, time, 10, 2, 1, 0.04, 1.5, Feature.SNOW_TRAIL);
        if (Feature.LEAF_TRAIL.on) field(d, me, time, 8, 2, 1.2, 0.07, 0, Feature.LEAF_TRAIL);
        if (Feature.PETAL_BURST.on) field(d, me.add(0, 1, 0), time, 10, 2, 1.5,
                0.06, 0.35, Feature.PETAL_BURST);
        if (Feature.AMBIENT_MOTES.on) field(d, me, time, 16, 8, 3, 0.045, 0, Feature.AMBIENT_MOTES);
        if (Feature.BLOCK_PULSE.on && Minecraft.getInstance().hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            Vec3 center = new Vec3(hit.getBlockPos().getX() + 0.5, hit.getBlockPos().getY() + 0.03,
                    hit.getBlockPos().getZ() + 0.5);
            double pulse = (0.35 + 0.25 * (0.5 + 0.5 * Math.sin(time * Feature.BLOCK_PULSE.speed)))
                    * Feature.BLOCK_PULSE.scale;
            d.ring(center, pulse, pulse + 0.03 * Feature.BLOCK_PULSE.scale, Feature.BLOCK_PULSE.opacity, 0f);
        }
    }

    private static boolean pMoving(Vec3 pos) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.onGround() && pos.distanceToSqr(new Vec3(p.xo, p.yo, p.zo)) > 0.0025;
    }

    /** Частицы без состояния: привязаны к миру и переносятся, когда игрок уходит далеко. */
    private static void field(Draw d, Vec3 me, double time, int count, double size, double height,
                              double radius, double fall, Feature feature) {
        double animationTime = time * feature.speed;
        count = Math.clamp(Math.round(count * feature.scale), 1, 180);
        size *= feature.scale;
        height *= feature.scale;
        radius *= feature.scale;
        for (int i = 0; i < count; i++) {
            double x = me.x + wrap(hash(i) * size + Math.sin(animationTime * 0.5 + i) * 0.6 - me.x, size);
            double z = me.z + wrap(hash(i + 500) * size + Math.cos(animationTime * 0.4 + i) * 0.6 - me.z, size);
            double y = fall > 0 ? me.y + wrap(hash(i + 900) * height - animationTime * fall - me.y, height) + 2
                    : me.y + 0.5 + hash(i + 900) * height + Math.sin(animationTime + i) * 0.3;
            float alpha = (float) (0.55 + 0.4 * Math.sin(animationTime * 2 + i * 1.7)) * feature.opacity;
            int color = fall > 0 ? (int) (208 * feature.opacity) << 24 | 0xFFFFFF
                    : Config.color(hash(i), alpha);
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
            Feature f = r.feature;
            double t = Math.min(age(r.born) * f.speed / r.life, 1);
            double radius = r.radius * f.scale * (0.15 + 0.85 * (1 - Math.pow(1 - t, 3)));
            float fade = (float) ((1 - t) * f.opacity);
            d.ring(r.pos, radius * 0.6, radius, 0f, fade * 0.7f);
            d.ring(r.pos, radius, radius + 0.03, fade, fade);
            d.ring(r.pos, radius + 0.03, radius * 1.15 + 0.05, fade * 0.45f, 0f);
        }
        for (Line l : trail) {
            float f = (float) Math.max(0, 1 - age(l.born) * l.feature.speed / 0.7) * 0.55f * l.feature.opacity;
            double scale = l.feature.scale;
            d.ribbon(l.a, l.b, 0.1 * scale, 0.55 * scale, 0, f);
            d.ribbon(l.a, l.b, 0.55 * scale, 1.0 * scale, f, 0);
        }
        for (Line l : lines) {
            float f = (float) Math.max(0, 1 - age(l.born) * l.feature.speed / 1.2) * l.feature.opacity;
            double width = 0.025 * l.feature.scale;
            d.ribbon(l.a, l.b, -width, width, f, f);
        }
        for (Spark s : sparks) {
            double t = age(s.born) * Math.max(0.1f, s.feature.speed), travel = (1 - Math.exp(-3 * t)) / 3;
            Vec3 pos = s.pos.add(s.vel.scale(travel)).add(0, (s.heart ? 0.5 : -1.5) * t * t, 0);
            float fade = (float) Math.max(0, 1 - t / 0.9) * s.feature.opacity;
            d.glow(pos, (s.heart ? 0.14 : 0.11) * s.feature.scale * fade,
                    Config.color(s.phase, fade * 0.8f), s.heart);
            if (!s.heart) d.glow(pos, 0.03 * fade, 0xFFFFFF | (int) (fade * 255) << 24, false);
        }
        for (Beam b : beams) {
            float fade = (float) Math.max(0, 1 - age(b.born) * Math.max(0.1f, b.feature.speed) / 1.5)
                    * b.feature.opacity;
            Vec3 side = cam.subtract(b.pos).cross(UP).normalize().scale(0.45 * fade);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 edge = b.pos.add(side.scale(s));
                d.quad(b.pos, Config.color(0, fade), edge, Config.color(0, 0),
                        edge.add(0, 12, 0), Config.color(0.4, 0), b.pos.add(0, 12, 0), Config.color(0.4, 0));
            }
            double k = age(b.born);
            d.ring(b.pos.add(0, 0.05, 0), k * 2 * b.feature.scale, k * 2 * b.feature.scale + 0.2, fade, 0f);
        }
    }

    private static void target(Draw d, LivingEntity e, Vec3 pos) {
        double time = System.nanoTime() / 1.0e9;
        if (Feature.MARKER.on) {
            Vec3 c = pos.add(0, e.getBbHeight() * (0.5 + 0.35 * Math.sin(time * 2.5 * Feature.MARKER.speed)), 0);
            double r = e.getBbWidth() * 0.85 * Feature.MARKER.scale;
            float alpha = Feature.MARKER.opacity;
            d.ring(c, r, r + 0.04 * Feature.MARKER.scale, alpha, alpha);
            d.ring(c, r + 0.04 * Feature.MARKER.scale, r + 0.18 * Feature.MARKER.scale, 0.5f * alpha, 0f);
            d.ring(c, r - 0.12 * Feature.MARKER.scale, r, 0f, 0.4f * alpha);
        }
        if (Feature.GHOSTS.on) {
            for (int i = 0; i < 3; i++) {
                for (int tail = 0; tail < 16; tail++) {
                    double a = time * 3.5 * Feature.GHOSTS.speed - tail * 0.08 + i * 2.1;
                    Vec3 c = at(pos.add(0, e.getBbHeight() * 0.5 + 0.6 * Feature.GHOSTS.scale
                            * Math.sin(a * 0.7 + i * 2), 0), 0.75 * Feature.GHOSTS.scale, a);
                    d.glow(c, 0.16 * (1 - tail / 18.0) * Feature.GHOSTS.scale,
                            Config.color(i / 3.0, (0.6f - tail * 0.035f) * Feature.GHOSTS.opacity), false);
                }
            }
        }
        if (Feature.BOX.on) {
            double half = e.getBbWidth() / 2 * Feature.BOX.scale;
            d.box(new AABB(pos.x - half, pos.y, pos.z - half,
                    pos.x + half, pos.y + e.getBbHeight() * Feature.BOX.scale, pos.z + half),
                    0.12f * Feature.BOX.opacity);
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
            for (int i = 0; i < 32; i++) {
                double k = i / 32.0, n = (i + 1) / 32.0, u = k * Mth.TWO_PI, v = n * Mth.TWO_PI;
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
