package com.example.minecrafttenringsplugin;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Space in the air. Away from walls it's a dash: the way you walk, or straight up. Next to a wall, the first one off
 * the ground is a push, flat and stronger, and all others are hops, up and off the wall, a few before landing.
 */
final class Dash {

    static final class State {
        boolean jumpHeld;
        boolean dashed;
        boolean pushed;
        int hops;
        int lastWall = -1000;
        int dashReady;
        /** A press just before reaching the wall counts when it gets there, until this tick. */
        int wantsHop = -1000;
        /** No falling until this tick. */
        int floatUntil = -1000;
        boolean weightless;
        double lastY;
    }

    private record Wall(Vector out, Location point) {
    }

    private static final NamespacedKey WEIGHTLESS = new NamespacedKey(RingItem.NAMESPACE, "weightless");
    /** Blocks a tick. */
    private static final double SPEED = 0.8;
    private static final double REACH = 0.85;
    private static final int BETWEEN_HOPS = 4;

    private Dash() {
    }

    private static boolean mayMove(Player player) {
        return Rings.holds(player) && !player.getAllowFlight() && !player.isGliding() && !player.isInsideVehicle()
                && !player.isInWater() && !player.isInLava() && !player.isClimbing() && !player.isRiptiding();
    }

    /** Every change of the movement keys. */
    static void input(Player player, Arms arms, Input input) {
        State state = arms.dash;
        boolean pressed = input.isJump() && !state.jumpHeld;
        state.jumpHeld = input.isJump();
        // On the ground, Space is a normal jump.
        if (pressed && !player.isOnGround() && mayMove(player)) {
            press(player, arms, input);
        }
    }

    private static void press(Player player, Arms arms, Input input) {
        State state = arms.dash;
        int now = Bukkit.getCurrentTick();
        Vector ahead = Rings.ahead(player), moving = moving(player, input);
        double strength = SPEED * Settings.DASH_POWER * (arms.worn.ten ? 1 : 0.78);
        Wall wall = wall(player);
        if (wall != null) {
            boolean into = moving != null && moving.dot(wall.out) < -0.3;
            if (!state.pushed && !state.dashed && state.hops == 0 && ahead.dot(wall.out) > -0.2 && !into) {
                state.pushed = true;
                state.lastWall = now;
                state.floatUntil = now + 6;
                launch(player, offWall(ahead, wall.out).multiply(strength * Settings.WALL_PUSH));
                weigh(player, state, false);
                Moves.leap(player, arms, wall.point, wall.out);
            } else if (now - state.lastWall >= BETWEEN_HOPS) {
                hop(player, arms, wall, moving);
            } else {
                state.wantsHop = now + 4;
            }
            return;
        }
        if (state.dashed || now < state.dashReady) {
            state.wantsHop = now + 4;
            if (!state.pushed && state.hops == 0) {
                Rings.tell(player, state.dashed ? "Land or touch a wall first" : "Dash is cooling down", false);
            }
            return;
        }
        state.dashed = true;
        state.dashReady = now + Settings.DASH_COOLDOWN;
        launch(player, moving == null ? new Vector(0, strength * 0.95, 0)
                : moving.multiply(strength * 0.88).setY(strength * 0.84));
        Moves.leap(player, arms, player.getLocation().add(0, 0.1, 0), new Vector(0, 1, 0));
    }

    /** Up and off. Walking into the wall keeps the player at it, so one wall can be climbed. */
    private static void hop(Player player, Arms arms, Wall wall, Vector moving) {
        State state = arms.dash;
        state.wantsHop = -1000;
        if (state.hops >= Settings.WALL_HOPS) {
            Rings.tell(player, "No wall hops left. Land first", false);
            return;
        }
        state.hops++;
        state.lastWall = Bukkit.getCurrentTick();
        state.floatUntil = -1000;
        double strength = Settings.DASH_POWER * (arms.worn.ten ? 1 : 0.85);
        Vector way;
        if (moving != null && moving.dot(wall.out) < -0.3) {
            way = moving.subtract(wall.out.clone().multiply(moving.dot(wall.out))).multiply(0.5).add(wall.out.clone().multiply(0.1));
        } else {
            way = offWall(Rings.ahead(player), wall.out).multiply(0.62);
        }
        launch(player, way.multiply(strength).setY(0.58 * strength));
        weigh(player, state, true);
        Moves.leap(player, arms, wall.point, wall.out);
        Rings.tell(player, "Wall hop " + state.hops + " of " + Settings.WALL_HOPS, true);
    }

    /** Where the player looks, turned around when that's into the wall. */
    private static Vector offWall(Vector ahead, Vector out) {
        double into = ahead.dot(out);
        Vector way = into < 0 ? ahead.clone().subtract(out.clone().multiply(2 * into)) : ahead.clone();
        return way.dot(out) < 0.35 ? way.add(out.clone().multiply(0.5)).normalize() : way;
    }

    private static void launch(Player player, Vector speed) {
        player.setVelocity(speed);
        player.setFallDistance(0);
    }

    static void step(Player player, Arms arms) {
        State state = arms.dash;
        double down = state.lastY - player.getLocation().getY();
        state.lastY = player.getLocation().getY();
        int now = Bukkit.getCurrentTick();
        boolean moved = state.dashed || state.pushed || state.hops > 0;
        if (!moved && !state.weightless) {
            return;
        }
        // Right after a move, the ground it began from still counts for a moment.
        if (!mayMove(player) || player.isOnGround()) {
            state.dashed = state.pushed = false;
            state.hops = 0;
            state.wantsHop = state.floatUntil = -1000;
            weigh(player, state, true);
            return;
        }
        Wall wall = down > 0.1 || now <= state.wantsHop ? wall(player) : null;
        Vector moving = wall == null ? null : moving(player, player.getCurrentInput());
        if (wall != null && now <= state.wantsHop && now - state.lastWall >= BETWEEN_HOPS) {
            hop(player, arms, wall, moving);
            return;
        }
        // Slides slowly down a wall while hops are left, which gives time to press.
        boolean slides = wall != null && down > 0.1 && state.hops < Settings.WALL_HOPS
                && (moving == null || moving.dot(wall.out) < 0.3);
        weigh(player, state, !slides && now >= state.floatUntil);
        if (slides) {
            player.setFallDistance(0);
        }
    }

    /** Turns falling off and on. The change is never saved with the player. */
    static void weigh(Player player, State state, boolean normal) {
        if (state.weightless != normal) {
            return;
        }
        state.weightless = !normal;
        AttributeInstance gravity = player.getAttribute(Attribute.GRAVITY);
        if (gravity != null) {
            gravity.removeModifier(WEIGHTLESS);
            if (!normal) {
                gravity.addTransientModifier(new AttributeModifier(WEIGHTLESS, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
        }
    }

    /** Where the movement keys point, or null. */
    private static Vector moving(Player player, Input input) {
        double forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        double right = (input.isRight() ? 1 : 0) - (input.isLeft() ? 1 : 0);
        Vector ahead = Rings.ahead(player);
        Vector way = ahead.clone().multiply(forward).add(new Vector(-ahead.getZ(), 0, ahead.getX()).multiply(right));
        return way.lengthSquared() < 0.1 ? null : way.normalize();
    }

    /** The nearest wall the player is at. */
    private static Wall wall(Player player) {
        Wall nearest = null;
        double best = REACH;
        for (double height : new double[]{0.4, 1.2}) {
            Location at = player.getLocation().add(0, height, 0);
            for (Vector way : new Vector[]{new Vector(1, 0, 0), new Vector(-1, 0, 0), new Vector(0, 0, 1), new Vector(0, 0, -1)}) {
                RayTraceResult hit = at.getWorld().rayTraceBlocks(at, way, best, FluidCollisionMode.NEVER, true);
                if (hit != null && hit.getHitPosition().distance(at.toVector()) < best) {
                    best = hit.getHitPosition().distance(at.toVector());
                    Vector out = way.clone().multiply(-1);
                    nearest = new Wall(out, hit.getHitPosition().toLocation(at.getWorld()).add(out.clone().multiply(0.1)));
                }
            }
        }
        return nearest;
    }
}
