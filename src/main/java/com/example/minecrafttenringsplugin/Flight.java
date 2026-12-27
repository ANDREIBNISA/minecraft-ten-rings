package com.example.minecrafttenringsplugin;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Rings that left the arm. A {@link Volley} flies out; when it hits something or has gone as far as it can, each of its
 * rings becomes loose: it bounces off, tumbles, lies on the floor, and then flies back to its arm.
 */
final class Flight {

    static final float THROWN_SIZE = 0.65f;
    static final float CHARGED_SIZE = 0.95f;

    /** Between the rings of a charged throw, one behind the other. */
    private static final double GAP = 0.45;
    private static final double WHEEL = 0.6;
    private static final double GRAVITY = 0.0625;
    /** From the middle of a tumbling ring to what it bounces off. */
    private static final double MARGIN = 0.12;
    private static final double BACK_SPEED = 1.9;
    /** Rings that can't get back, like when the player teleported, are simply there again. */
    private static final double TOO_FAR = 48;
    private static final int LONGEST_WAY_BACK = 60;
    /** Holding a throw this many ticks calls the rings back. Quick clicks don't. */
    private static final int CALL_BACK = 5;
    /** How long after a swing the rings still knock others' rings away. */
    static final int SWING_BLOCKS = 8;

    private Flight() {
    }

    /** One ring away from the arm. */
    static final class Ring {
        final int arm;
        final ItemDisplay display;
        final float size;
        Location at;
        Vector speed = new Vector();
        Quaternionf turn;
        /** Around which axis it tumbles, and how far a tick. */
        Vector spin = new Vector();
        /** Hurts others it bounces into, but not the ones it already hit. */
        double damage;
        final Set<UUID> hit = new HashSet<>();
        /** Still on its way to where the first ring of its throw bounced. */
        int wait;
        Vector surface;
        boolean offEnemy;
        Location bounceAt;
        boolean lying;
        int ticks;
        int back;

        Ring(int arm, ItemDisplay display, Location at, float size, Vector axis) {
            this.arm = arm;
            this.display = display;
            this.at = at.clone();
            this.size = size;
            turn = Fx.facing(axis);
        }

        void draw() {
            Fx.move(display, at, turn, size);
        }
    }

    /** Rings flying out together: one, or the five of a charged throw. */
    static final class Volley {
        final List<Ring> rings = new ArrayList<>();
        Location at;
        Vector way;
        double range;
        double speed;
        double damage;
        double bounceDamage;
        double knockback;
        double flown;
        int ticks;

        boolean isCharged() {
            return rings.size() > 1;
        }
    }

    static void step(Player player, Arms arms, Collection<Arms> everyone) {
        for (Iterator<Volley> all = arms.volleys.iterator(); all.hasNext(); ) {
            Volley volley = all.next();
            if (volley.rings.stream().anyMatch(ring -> isLost(player, ring))) {
                volley.rings.forEach(ring -> ring.display.remove());
                all.remove();
            } else if (fly(player, arms, volley, everyone)) {
                all.remove();
            }
        }
        boolean called = arms.held > CALL_BACK;
        for (Iterator<Ring> all = arms.loose.iterator(); all.hasNext(); ) {
            Ring ring = all.next();
            if (isLost(player, ring) || isHome(player, arms, ring, called)) {
                ring.display.remove();
                all.remove();
            }
        }
    }

    private static boolean isLost(Player player, Ring ring) {
        return player.isDead() || !ring.display.isValid() || !player.getWorld().equals(ring.at.getWorld())
                || player.getLocation().distance(ring.at) > TOO_FAR || ring.back > LONGEST_WAY_BACK;
    }

    // ---- Out ----

    /** Outwards, until it hits something or has gone as far as it can. Then its rings are loose, and it's done. */
    private static boolean fly(Player player, Arms arms, Volley volley, Collection<Arms> everyone) {
        volley.ticks++;
        double left = volley.range - volley.flown;
        double step = Math.min(left, volley.speed * Math.clamp(left / 2.25, 0.4, 1));
        Location before = volley.at.clone();
        RayTraceResult hit = volley.at.getWorld().rayTrace(volley.at, volley.way, step, FluidCollisionMode.NEVER, true,
                volley.isCharged() ? 0.45 : 0.25, entity -> Combat.isAimable(entity, player));
        double reached = hit == null ? step : hit.getHitPosition().distance(before.toVector());
        if (isKnockedAway(player, arms, volley, reached, everyone)) {
            return true;
        }
        volley.at.add(volley.way.clone().multiply(reached));
        volley.flown += reached;
        Fx.trail(arms.worn, before, volley.at, volley.isCharged() ? 1.3f : 0.8f);
        if (hit != null) {
            land(player, arms, volley, hit);
            return true;
        }
        draw(arms, volley);
        if (volley.flown < volley.range - 0.01) {
            return false;
        }
        for (Ring ring : volley.rings) {
            ring.speed = volley.way.clone().multiply(Fx.random(0.18, 0.28))
                    .add(new Vector(Fx.random(-0.06, 0.06), Fx.random(0, 0.06), Fx.random(-0.06, 0.06)));
            ring.spin = randomSpin();
            arms.loose.add(ring);
        }
        return true;
    }

    private static void draw(Arms arms, Volley volley) {
        Vector[] sides = Fx.sides(volley.way);
        for (int i = 0; i < volley.rings.size(); i++) {
            Ring ring = volley.rings.get(i);
            ring.at = volley.at.clone();
            ring.turn = Fx.facing(volley.way);
            if (volley.isCharged() && !arms.worn.calm()) {
                // A buzz saw, standing up and rolling forwards.
                double angle = i * Math.PI * 2 / volley.rings.size() - volley.ticks * 1.2;
                double wide = WHEEL * Math.min(1, volley.ticks / 3.0);
                ring.at.add(volley.way.clone().multiply(Math.cos(angle) * wide)).add(sides[1].clone().multiply(-Math.sin(angle) * wide));
                ring.turn = Fx.facing(sides[0]);
            } else if (i > 0) {
                // One after the other, not further back than they have come, winding around each other.
                double angle = volley.ticks * 0.5 - i;
                ring.at.subtract(volley.way.clone().multiply(Math.min(GAP * i, volley.flown)))
                        .add(sides[0].clone().multiply(Math.sin(angle) * 0.2)).add(sides[1].clone().multiply(Math.cos(angle) * 0.2));
            }
            ring.draw();
        }
    }

    /** Rings meet rings: another throw coming the other way, or someone swinging theirs. Nobody is hurt. */
    private static boolean isKnockedAway(Player player, Arms arms, Volley volley, double step, Collection<Arms> everyone) {
        for (Arms other : everyone) {
            if (other == arms || !other.player.isOnline() || !other.player.getWorld().equals(volley.at.getWorld())) {
                continue;
            }
            for (Iterator<Volley> theirs = other.volleys.iterator(); theirs.hasNext(); ) {
                Volley met = theirs.next();
                if (met.way.dot(volley.way) < 0 && met.at.distance(volley.at) < step + 1.2) {
                    theirs.remove();
                    scatter(arms, volley, met.way);
                    scatter(other, met, volley.way);
                    Fx.clang(volley.at);
                    return true;
                }
            }
            Vector there = volley.at.toVector().subtract(other.player.getLocation().add(0, 1.1, 0).toVector());
            boolean swinging = Bukkit.getCurrentTick() - other.lastSwing <= SWING_BLOCKS && Rings.holds(other.player);
            if (swinging && Combat.isAimable(other.player, player) && there.length() < Settings.MELEE_REACH + step
                    && there.dot(volley.way) < 0 && Rings.ahead(other.player).dot(volley.way.clone().setY(0)) < 0) {
                scatter(arms, volley, Rings.ahead(other.player));
                Fx.clang(volley.at);
                Rings.tell(other.player, "Knocked away", true);
                return true;
            }
        }
        return false;
    }

    /** Knocks every ring of a throw loose, roughly along {@code way}. */
    private static void scatter(Arms owner, Volley volley, Vector way) {
        Vector flat = way.clone().setY(0);
        for (Ring ring : volley.rings) {
            ring.speed = away(flat.isZero() ? volley.way.clone().multiply(-1) : flat, 1.1);
            ring.spin = randomSpin();
            owner.loose.add(ring);
        }
    }

    private static void land(Player player, Arms arms, Volley volley, RayTraceResult hit) {
        LivingEntity target = hit.getHitEntity() instanceof LivingEntity living ? living : null;
        Vector surface;
        if (target != null) {
            surface = volley.at.toVector().subtract(target.getBoundingBox().getCenter()).setY(0);
            surface = surface.lengthSquared() < 1e-3 || surface.dot(volley.way) > 0 ? volley.way.clone().setY(0).multiply(-1) : surface;
            surface = surface.lengthSquared() < 1e-3 ? new Vector(1, 0, 0) : surface.normalize();
        } else {
            BlockFace face = hit.getHitBlockFace();
            surface = face == null ? volley.way.clone().multiply(-1) : face.getDirection();
        }
        volley.at.add(surface.clone().multiply(MARGIN));
        Fx.sparks(volley.at, volley.isCharged() ? 24 : 8, volley.isCharged() ? 0.6 : 0.3);
        if (volley.isCharged()) {
            Fx.circle(arms.worn, volley.at, surface, 0.9);
        }
        if (target == null) {
            Fx.sound(volley.at, Sound.BLOCK_COPPER_HIT, 1, volley.isCharged() ? 0.8 : 1.4);
        } else if (Combat.hurt(target, volley.damage, player, volley.way, volley.knockback)) {
            Fx.sound(volley.at, Sound.ITEM_TRIDENT_HIT, 1, volley.isCharged() ? 0.8 : 1.3);
        }
        for (int i = 0; i < volley.rings.size(); i++) {
            Ring ring = volley.rings.get(i);
            ring.damage = volley.bounceDamage;
            ring.surface = surface;
            ring.offEnemy = target != null;
            ring.speed = volley.way.clone().multiply(Math.min(1.6, volley.speed));
            ring.bounceAt = volley.at.clone();
            if (target != null) {
                ring.hit.add(target.getUniqueId());
            }
            // In a line they arrive one after the other, as a wheel all at once.
            ring.wait = arms.worn.calm() ? i : 0;
            if (ring.wait == 0) {
                bounceOff(ring);
            }
            arms.loose.add(ring);
        }
    }

    // ---- Loose ----

    private static void bounceOff(Ring ring) {
        ring.at = ring.bounceAt.clone();
        if (ring.offEnemy) {
            // Any direction that isn't back through them.
            ring.speed = away(ring.surface, 1.5);
        } else {
            reflect(ring.speed, ring.surface, 0.2, 0.36);
            ring.speed.add(new Vector(Fx.random(-0.1, 0.1), Fx.random(0.15, 0.25), Fx.random(-0.1, 0.1)));
        }
        ring.spin = randomSpin();
        Fx.clink(ring.at, 0.7);
    }

    /** Up and off, at most {@code spread} (in radians) to the side of {@code way}. */
    private static Vector away(Vector way, double spread) {
        double angle = Math.atan2(way.getX(), way.getZ()) + Fx.random(-spread, spread), speed = Fx.random(0.34, 0.6);
        return new Vector(Math.sin(angle) * speed, Fx.random(0.2, 0.35), Math.cos(angle) * speed);
    }

    /** {@code bounce} is how much comes back from the surface, {@code slide} how much goes on along it. */
    private static double reflect(Vector speed, Vector surface, double bounce, double slide) {
        double into = -speed.dot(surface);
        speed.add(surface.clone().multiply(into)).multiply(slide).add(surface.clone().multiply(into * bounce));
        return into;
    }

    private static Vector randomSpin() {
        return new Vector(Fx.random(-0.5, 0.5), Fx.random(-0.5, 0.5), Fx.random(-0.5, 0.5));
    }

    /** Moves a loose ring one tick. True when it's back on the arm. */
    private static boolean isHome(Player player, Arms arms, Ring ring, boolean called) {
        ring.ticks++;
        Location before = ring.at.clone();
        if (ring.wait > 0) {
            ring.at.add(ring.bounceAt.toVector().subtract(ring.at.toVector()).multiply(1.0 / ring.wait));
            if (--ring.wait == 0) {
                bounceOff(ring);
            }
        } else if (ring.ticks <= Settings.LOOSE_TICKS && !called && ring.back == 0) {
            tumble(player, ring);
        } else {
            ring.lying = false;
            Vector way = Rings.hand(player, ring.arm).toVector().subtract(ring.at.toVector());
            if (way.length() <= BACK_SPEED) {
                Fx.sound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.6, 1.6);
                return true;
            }
            // Curving back, more and more straight at the hand. Shang-Chi's as if through water.
            double pull = 1 - Math.exp(-0.05 * ((arms.worn.calm() ? 5 : 16) + 1.5 * ring.back++));
            ring.speed.add(way.normalize().multiply(BACK_SPEED).subtract(ring.speed).multiply(pull));
            ring.at.add(ring.speed);
            turn(ring);
        }
        ring.draw();
        if (!ring.lying) {
            Fx.trail(arms.worn, before, ring.at, 0.6f);
        }
        return false;
    }

    private static void turn(Ring ring) {
        double angle = ring.spin.length();
        if (angle > 0.01) {
            Vector3f axis = ring.spin.toVector3f().normalize();
            ring.turn.premul(new Quaternionf().rotationAxis((float) angle, axis)).normalize();
        }
    }

    /** One tick of falling and bouncing off blocks and off others. */
    private static void tumble(Player player, Ring ring) {
        if (ring.lying) {
            layFlat(ring);
            if (ring.ticks % 4 != 0 || ring.at.getWorld().rayTraceBlocks(ring.at, new Vector(0, -1, 0), 0.3,
                    FluidCollisionMode.NEVER, true) != null) {
                return;
            }
            ring.lying = false;
        }
        ring.speed.setY(ring.speed.getY() - GRAVITY);
        double left = 1;
        for (int bounces = 0; bounces < 3 && left > 0.01 && !ring.lying; bounces++) {
            Vector step = ring.speed.clone().multiply(left);
            double length = step.length();
            if (length < 1e-4) {
                break;
            }
            Vector way = step.clone().multiply(1 / length);
            RayTraceResult block = ring.at.getWorld().rayTraceBlocks(ring.at, way, length + MARGIN, FluidCollisionMode.NEVER, true);
            double free = block == null ? length : Math.clamp(block.getHitPosition().distance(ring.at.toVector()), 0, length);
            RayTraceResult body = ring.damage <= 0 || ring.speed.length() < 0.12 || free < 1e-3 ? null
                    : ring.at.getWorld().rayTraceEntities(ring.at, way, free, 0.25,
                    entity -> !ring.hit.contains(entity.getUniqueId()) && Combat.isAimable(entity, player));
            if (body != null && body.getHitEntity() instanceof LivingEntity target) {
                bounceInto(player, ring, target, way, body);
                break;
            }
            if (block == null) {
                ring.at.add(step);
                break;
            }
            BlockFace face = block.getHitBlockFace();
            Vector surface = face == null ? way.multiply(-1) : face.getDirection(), point = block.getHitPosition();
            ring.at.set(point.getX(), point.getY(), point.getZ()).add(surface.clone().multiply(MARGIN));
            double into = reflect(ring.speed, surface, 0.58, 0.8);
            left -= left * free / length;
            if (surface.getY() > 0.7 && into * 0.58 < 0.09) {
                ring.lying = true;
                ring.speed.zero();
                ring.at.subtract(0, MARGIN - 0.05, 0);
            } else {
                ring.spin = new Vector(ring.speed.getZ(), Fx.random(-0.4, 0.4), -ring.speed.getX())
                        .add(randomSpin().multiply(0.4));
                Fx.clink(ring.at, Math.min(0.6, into));
            }
        }
        turn(ring);
    }

    /** It already hit someone. Bouncing into somebody else hurts less, and not twice. */
    private static void bounceInto(Player player, Ring ring, LivingEntity target, Vector way, RayTraceResult hit) {
        ring.hit.add(target.getUniqueId());
        Vector point = hit.getHitPosition();
        ring.at.set(point.getX(), point.getY(), point.getZ()).subtract(way.clone().multiply(0.1));
        if (Combat.hurt(target, ring.damage, player, way, 0.12)) {
            Fx.sound(ring.at, Sound.ITEM_TRIDENT_HIT, 0.6, 1.7);
        }
        Fx.sparks(ring.at, 5, 0.25);
        Vector back = way.clone().setY(0).multiply(-1);
        ring.speed = away(back.lengthSquared() < 1e-3 ? new Vector(1, 0, 0) : back, 1.5).multiply(0.7);
    }

    private static void layFlat(Ring ring) {
        Vector3f axis = ring.turn.transform(new Vector3f(0, 0, 1));
        Quaternionf flat = new Quaternionf().rotationTo(axis, new Vector3f(0, axis.y < 0 ? -1 : 1, 0)).mul(ring.turn);
        ring.turn.slerp(flat, 0.5f);
    }
}
