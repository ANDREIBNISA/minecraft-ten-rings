package com.example.minecrafttenringsplugin;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** The moves where the rings leave the arms together and stay close: Burst, Defend, Barrage, and pushing off. */
final class Moves implements Listener {

    enum Kind { BURST, DEFEND, BARRAGE, LEAP }

    static final class Move {
        final Kind kind;
        /** Whether it began with ten rings: five are weaker. */
        final boolean ten;
        final List<ItemDisplay> rings = new ArrayList<>();
        final List<Integer> arms = new ArrayList<>();
        /** For {@link Kind#LEAP}: what the player pushes off from. */
        Location place;
        Vector surface;
        double energy;
        double most;
        int ticks;

        Move(Kind kind, boolean ten) {
            this.kind = kind;
            this.ten = ten;
        }
    }

    private static final float SIZE = 0.6f;
    private static final int BARRAGE_WIND_UP = 10;

    private final Function<Player, Arms> find;

    Moves(Function<Player, Arms> find) {
        this.find = find;
    }

    /** Puts the rings that are on the arms into a move. */
    private static Move begin(Player player, Arms arms, Move move) {
        for (int arm = 1; arm >= 0; arm--) {
            for (int i = arms.here(arm); i > 0; i--) {
                move.arms.add(arm);
            }
        }
        for (int i = 0; i < move.arms.size(); i++) {
            Spot spot = spot(player, move, i);
            move.rings.add(Fx.ring(spot.at, arms.worn.color(), SIZE, spot.axis));
        }
        arms.move = move;
        return move;
    }

    static void end(Arms arms) {
        Move move = arms.move;
        if (move == null) {
            return;
        }
        move.rings.forEach(ItemDisplay::remove);
        arms.move = null;
        if (move.kind == Kind.DEFEND) {
            arms.defendReady = Bukkit.getCurrentTick() + Settings.DEFEND_COOLDOWN;
        }
    }

    /** The pushing-off is only looks, so it makes way for a real move. */
    static void endLeap(Arms arms) {
        if (arms.move != null && arms.move.kind == Kind.LEAP) {
            end(arms);
        }
    }

    private static boolean mayBegin(Player player, Arms arms, String name, int ready) {
        int wait = ready - Bukkit.getCurrentTick();
        if (wait > 0) {
            Rings.tell(player, name + " is ready in " + (wait + 19) / 20 + "s", false);
            return false;
        }
        if (arms.isBusy() || arms.here(0) + arms.here(1) == 0) {
            Rings.tell(player, "The rings are still busy", false);
            return false;
        }
        return true;
    }

    // ---- Beginning them ----

    /** Throws everyone around back. Doesn't hurt. */
    static void burst(Player player, Arms arms) {
        if (mayBegin(player, arms, "Burst", arms.burstReady)) {
            arms.burstReady = Bukkit.getCurrentTick() + Settings.BURST_COOLDOWN;
            begin(player, arms, new Move(Kind.BURST, arms.worn.ten));
            Fx.sound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.6, 1.8);
        }
    }

    static boolean defend(Player player, Arms arms) {
        if (!mayBegin(player, arms, "Defend", arms.defendReady)) {
            return false;
        }
        Move move = new Move(Kind.DEFEND, arms.worn.ten);
        move.energy = move.most = arms.worn.ten ? Settings.DEFEND_ENERGY : Settings.DEFEND_ENERGY_FIVE;
        begin(player, arms, move);
        Fx.sound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1, 0.8);
        Fx.sound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8, 1.4);
        return true;
    }

    /** Every ring at once needs every ring. */
    static boolean canBarrage(Arms arms) {
        return arms.barrageReady <= Bukkit.getCurrentTick() && !arms.isBusy() && !arms.anyOut();
    }

    static void barrage(Player player, Arms arms) {
        arms.barrageReady = Bukkit.getCurrentTick() + Settings.BARRAGE_COOLDOWN;
        begin(player, arms, new Move(Kind.BARRAGE, arms.worn.ten));
        Fx.sound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8, 1.8);
    }

    /** The rings plant themselves where the player pushes off. Only looks. */
    static void leap(Player player, Arms arms, Location place, Vector surface) {
        Fx.circle(arms.worn, place, surface, 1);
        Fx.sparks(place, 10, 0.3);
        Fx.sound(place, Sound.ENTITY_BREEZE_JUMP, 0.8, 1.3);
        endLeap(arms);
        if (!arms.isBusy() && arms.here(0) + arms.here(1) > 0) {
            Move move = new Move(Kind.LEAP, arms.worn.ten);
            move.place = place;
            move.surface = surface;
            begin(player, arms, move);
        }
    }

    // ---- Every tick ----

    static void step(Player player, Arms arms) {
        Move move = arms.move;
        if (move != null) {
            move.ticks++;
            if (!Rings.holds(player) || move.rings.stream().anyMatch(ring -> !ring.isValid())
                    || !move.rings.isEmpty() && !move.rings.getFirst().getWorld().equals(player.getWorld())) {
                end(arms);
            } else {
                switch (move.kind) {
                    case BURST -> {
                        if (move.ticks == 3) {
                            pushBack(player, arms);
                        }
                        if (move.ticks > 10) {
                            end(arms);
                        }
                    }
                    case BARRAGE -> shootNext(player, arms, move);
                    case LEAP -> {
                        if (move.ticks > 6) {
                            end(arms);
                        }
                    }
                    case DEFEND -> {
                        if (arms.use != Arms.Use.DEFEND) {
                            end(arms);
                        }
                    }
                }
            }
        }
        if (arms.move != null) {
            draw(player, arms, arms.move);
        }
        showBar(player, arms);
    }

    private static void draw(Player player, Arms arms, Move move) {
        Location last = null, first = null;
        for (int i = 0; i < move.rings.size(); i++) {
            Spot spot = spot(player, move, i);
            Fx.move(move.rings.get(i), spot.at, Fx.facing(spot.axis), SIZE);
            if (last != null && move.kind != Kind.LEAP) {
                Fx.link(arms.worn, last, spot.at);
            }
            first = first == null ? spot.at : first;
            last = spot.at;
        }
        if (move.kind == Kind.DEFEND && move.rings.size() > 2) {
            Fx.link(arms.worn, last, first);
        }
    }

    private record Spot(Location at, Vector axis) {
    }

    private static Spot spot(Player player, Move move, int place) {
        int count = Math.max(1, move.arms.size());
        double around = Math.PI * 2 * place / count;
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        Vector[] sides = Fx.sides(look);
        switch (move.kind) {
            case BURST -> {
                double angle = around + move.ticks * 0.25, wide = 0.4 + 2 * Math.min(1, move.ticks / 6.0);
                return new Spot(player.getLocation().add(Math.cos(angle) * wide, 0.9, Math.sin(angle) * wide), new Vector(0, 1, 0));
            }
            case DEFEND -> {
                double angle = around + move.ticks * 0.12, wide = move.ten ? 0.75 : 0.4;
                return new Spot(across(eye.add(look.clone().multiply(1.1)).subtract(0, 0.2, 0), sides, angle, wide), look);
            }
            case BARRAGE -> {
                double wide = (move.ten ? 1.1 : 0.8) * Math.min(1, move.ticks / 6.0);
                return new Spot(across(eye.add(look.clone().multiply(1.3)), sides, around, wide), look);
            }
            default -> {
                return new Spot(across(move.place.clone(), Fx.sides(move.surface), around, move.ten ? 0.7 : 0.4), move.surface);
            }
        }
    }

    private static Location across(Location middle, Vector[] sides, double angle, double wide) {
        return middle.add(sides[0].clone().multiply(Math.cos(angle) * wide)).add(sides[1].clone().multiply(Math.sin(angle) * wide));
    }

    // ---- Burst ----

    private static void pushBack(Player player, Arms arms) {
        Location at = player.getLocation();
        Fx.sound(at, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1, 0.9);
        Fx.sound(at, Sound.ITEM_TRIDENT_RETURN, 1, 0.6);
        at.getWorld().spawnParticle(Particle.GUST_EMITTER_SMALL, at.clone().add(0, 0.8, 0), 1);
        for (double wide = 1; wide <= Settings.BURST_RANGE; wide += 0.8) {
            Fx.circle(arms.worn, at.clone().add(0, 0.3, 0), new Vector(0, 1, 0), wide);
        }
        for (LivingEntity target : at.getNearbyLivingEntities(Settings.BURST_RANGE + 1)) {
            if (Combat.isTarget(target, player) && Combat.away(target, at) <= Settings.BURST_RANGE && player.hasLineOfSight(target)) {
                Combat.shove(target, player, target.getLocation().toVector().subtract(at.toVector()), Settings.BURST_KNOCKBACK);
            }
        }
    }

    // ---- Barrage ----

    private static void shootNext(Player player, Arms arms, Move move) {
        if (move.ticks < BARRAGE_WIND_UP || move.ticks % 2 != 0) {
            return;
        }
        if (move.rings.isEmpty()) {
            end(arms);
            return;
        }
        ItemDisplay ring = move.rings.removeLast();
        int arm = move.arms.get(move.rings.size());
        Location from = ring.getLocation();
        ring.remove();
        Rings.shoot(player, arms, from, Settings.BARRAGE_RANGE, 0.3, Settings.BARRAGE_DAMAGE, Settings.BARRAGE_BOUNCE, 0.08, arm);
    }

    // ---- Defend ----

    /** After claims and the like had their say, so a hit that wouldn't count doesn't use energy. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (Combat.isAsking() || !(event.getEntity() instanceof Player player)) {
            return;
        }
        Arms arms = find.apply(player);
        if (arms == null || arms.move == null || arms.move.kind != Kind.DEFEND) {
            return;
        }
        switch (event.getCause()) {
            case ENTITY_ATTACK, ENTITY_SWEEP_ATTACK, PROJECTILE, ENTITY_EXPLOSION -> {
            }
            default -> {
                return;
            }
        }
        Move move = arms.move;
        Entity by = event.getDamager();
        // An arrow comes from where it was shot, whatever way it's lying in the air now.
        Location from = by instanceof Projectile shot && shot.getShooter() instanceof Entity shooter
                && shooter.getWorld().equals(player.getWorld()) ? shooter.getLocation() : by.getLocation();
        Vector way = from.toVector().subtract(player.getLocation().toVector()).setY(0);
        if (!way.isZero() && way.normalize().dot(Rings.ahead(player)) <= (move.ten ? 0.2 : 0.75)) {
            return;
        }
        event.setCancelled(true);
        move.energy -= Combat.isRingHit() ? Settings.DEFEND_COST_RINGS : Settings.DEFEND_COST_OTHERS;
        Location at = player.getEyeLocation().add(player.getEyeLocation().getDirection()).subtract(0, 0.2, 0);
        Fx.sparks(at, 12, 0.4);
        Fx.sound(at, Sound.ITEM_SHIELD_BLOCK, 1, 1.4);
        Fx.clink(at, 0.8);
        if (move.energy <= 0) {
            Fx.sound(at, Sound.ITEM_SHIELD_BREAK, 1, 0.8);
            Fx.clang(at);
            Rings.tell(player, "Defend broke", false);
            arms.use = Arms.Use.NOTHING;
            end(arms);
        }
    }

    /** The energy while defending, then how far it has filled up again. */
    private static void showBar(Player player, Arms arms) {
        int wait = arms.defendReady - Bukkit.getCurrentTick();
        boolean on = arms.move != null && arms.move.kind == Kind.DEFEND;
        if (!on && (wait <= 0 || !Rings.holds(player))) {
            hideBar(player, arms);
            return;
        }
        if (arms.bar == null) {
            arms.bar = BossBar.bossBar(Component.empty(), 1, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
            player.showBossBar(arms.bar);
        }
        // Five rings have less energy, so their bar never fills up all the way.
        double most = on ? arms.move.most : arms.worn.ten ? Settings.DEFEND_ENERGY : Settings.DEFEND_ENERGY_FIVE;
        double energy = on ? arms.move.energy : most * (1 - wait / (double) Settings.DEFEND_COOLDOWN);
        double full = Math.max(Settings.DEFEND_ENERGY, Settings.DEFEND_ENERGY_FIVE);
        arms.bar.name(Component.text(on ? "Defend energy" : "Defend recharging"));
        arms.bar.progress((float) Math.clamp(energy / full, 0, 1));
        arms.bar.color(!on ? BossBar.Color.WHITE : energy <= most * 0.3 ? BossBar.Color.RED : BossBar.Color.BLUE);
    }

    static void hideBar(Player player, Arms arms) {
        if (arms.bar != null) {
            player.hideBossBar(arms.bar);
            arms.bar = null;
        }
    }
}
