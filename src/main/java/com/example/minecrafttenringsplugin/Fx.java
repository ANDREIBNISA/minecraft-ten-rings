package com.example.minecrafttenringsplugin;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/** How it looks and sounds: ring displays, the energy of both styles, and sounds. */
final class Fx {

    private Fx() {
    }

    static double random(double from, double to) {
        return ThreadLocalRandom.current().nextDouble(from, to);
    }

    // ---- Rings ----

    /** A ring at {@code at}, its hole facing along {@code axis}. */
    static ItemDisplay ring(Location at, Color color, float size, Vector axis) {
        Location level = level(at);
        return at.getWorld().spawn(level, ItemDisplay.class, display -> {
            display.setItemStack(RingItem.flying(color));
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setPersistent(false);
            display.setTeleportDuration(1);
            display.setTransformation(transformation(facing(axis), size));
        });
    }

    static void move(ItemDisplay ring, Location to, Quaternionf turn, float size) {
        ring.teleport(level(to));
        ring.setInterpolationDelay(0);
        ring.setInterpolationDuration(1);
        ring.setTransformation(transformation(turn, size));
    }

    private static Location level(Location at) {
        return new Location(at.getWorld(), at.getX(), at.getY(), at.getZ(), 0, 0);
    }

    private static Transformation transformation(Quaternionf turn, float size) {
        return new Transformation(new Vector3f(), new Quaternionf(turn), new Vector3f(size), new Quaternionf());
    }

    static Quaternionf facing(Vector axis) {
        Vector3f way = axis.lengthSquared() < 1e-6 ? new Vector3f(0, 1, 0) : axis.toVector3f().normalize();
        return new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way);
    }

    // ---- Energy ----

    static void dust(Location at, Color color, float size) {
        at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, new Particle.DustOptions(color, size));
    }

    static void sparks(Location at, int count, double speed) {
        at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, count, 0.1, 0.1, 0.1, speed);
    }

    /** What a moving ring leaves behind: a smooth line, or a jagged one with sparks. */
    static void trail(Worn worn, Location from, Location to, float size) {
        Vector step = to.toVector().subtract(from.toVector());
        double length = step.length();
        if (length < 0.05) {
            return;
        }
        int points = (int) Math.clamp(Math.ceil(length / 0.4), 1, 6);
        for (int i = 0; i < points; i++) {
            Location at = from.clone().add(step.clone().multiply((i + 0.5) / points));
            if (worn.calm()) {
                at.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0,
                        new Particle.DustTransition(worn.color(), accent(worn.color()), size));
            } else {
                dust(at.add(random(-0.12, 0.12), random(-0.12, 0.12), random(-0.12, 0.12)), worn.color(), size);
            }
        }
        if (!worn.calm() && random(0, 1) < 0.5) {
            sparks(to, 1, 0.1);
        }
    }

    /** Energy between two rings: a soft curve, or a bolt. */
    static void link(Worn worn, Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        int points = (int) Math.clamp(Math.ceil(step.length() / 0.35), 1, 4);
        for (int i = 1; i <= points; i++) {
            double done = i / (points + 1.0);
            Location at = from.clone().add(step.clone().multiply(done));
            if (worn.calm()) {
                dust(at.add(0, Math.sin(Math.PI * done) * 0.12, 0), worn.color(), 0.5f);
            } else {
                dust(at.add(random(-0.15, 0.15), random(-0.15, 0.15), random(-0.15, 0.15)),
                        random(0, 1) < 0.35 ? accent(worn.color()) : worn.color(), 0.55f);
            }
        }
    }

    /** A ring of energy around {@code at}, flat against a surface facing {@code normal}. */
    static void circle(Worn worn, Location at, Vector normal, double radius) {
        Vector[] sides = sides(normal);
        int points = (int) Math.clamp(radius * 12, 8, 40);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            dust(at.clone().add(sides[0].clone().multiply(Math.cos(angle) * radius))
                    .add(sides[1].clone().multiply(Math.sin(angle) * radius)), worn.color(), 1.1f);
        }
    }

    /** The two directions across {@code axis}. */
    static Vector[] sides(Vector axis) {
        Vector side = axis.getCrossProduct(new Vector(0, 1, 0));
        side = side.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : side.normalize();
        return new Vector[]{side, side.getCrossProduct(axis).normalize()};
    }

    /** The color a bit further round the rainbow: gold towards green, blue towards purple. */
    private static Color accent(Color color) {
        float[] hsb = java.awt.Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
        return Color.fromRGB(java.awt.Color.HSBtoRGB(hsb[0] + 0.1f, hsb[1], hsb[2]) & 0xFFFFFF);
    }

    // ---- Sounds ----

    static void sound(Location at, Sound sound, double volume, double pitch) {
        at.getWorld().playSound(at, sound, SoundCategory.PLAYERS, (float) volume, (float) pitch);
    }

    /** Rings against rings. */
    static void clang(Location at) {
        sound(at, Sound.BLOCK_ANVIL_LAND, 0.6, 1.7);
        sound(at, Sound.BLOCK_BELL_USE, 1.2, 1.5);
        sound(at, Sound.ITEM_TRIDENT_HIT_GROUND, 1, 0.8);
        sound(at, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1, 0.7);
        sparks(at, 40, 0.7);
        at.getWorld().spawnParticle(Particle.FLASH, at, 1, Color.WHITE);
    }

    static void clink(Location at, double volume) {
        sound(at, Sound.BLOCK_COPPER_HIT, volume, random(1.5, 2));
        sound(at, Sound.BLOCK_CHAIN_HIT, volume, random(1.3, 1.8));
    }
}
