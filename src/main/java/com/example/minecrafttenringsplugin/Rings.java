package com.example.minecrafttenringsplugin;

import io.papermc.paper.event.player.PlayerStopUsingItemEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Turns clicks and keys into moves, and runs everyone's rings every tick. Swings and throws begin here; what thrown
 * rings do is in {@link Flight}, the other moves are in {@link Moves}, and jumping around is in {@link Dash}.
 */
final class Rings implements Listener {

    private static final int SWING_TICKS = 6;
    private static final float SWING_SIZE = 0.5f;
    /** How long another ring user has to swing back, so that the rings clash and nobody is hurt. */
    private static final int CLASH_TICKS = 4;

    private final Plugin plugin;
    private final Map<UUID, Arms> all = new HashMap<>();

    Rings(Plugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    void stop() {
        all.values().forEach(Rings::putAway);
        all.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (RingItem.isOtherArm(player.getInventory().getItemInOffHand())) {
                player.getInventory().setItemInOffHand(null);
            }
        }
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Arms arms = all.get(player.getUniqueId());
            if (arms == null && !holds(player)) {
                continue;
            }
            arms = arms(player);
            stepUse(player, arms);
            stepSwing(player, arms);
            Moves.step(player, arms);
            Flight.step(player, arms, all.values());
            Dash.step(player, arms);
            if (arms.barrageReady == Bukkit.getCurrentTick() && holds(player)) {
                tell(player, "Barrage is ready", true);
            }
            show(player, arms);
        }
    }

    private Arms arms(Player player) {
        Arms arms = all.computeIfAbsent(player.getUniqueId(), id -> new Arms(player));
        arms.player = player;
        return arms;
    }

    /** Null for someone who hasn't held the rings since joining. */
    Arms find(Player player) {
        return all.get(player.getUniqueId());
    }

    Worn worn(Player player) {
        return arms(player).worn;
    }

    static boolean holds(Player player) {
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                && RingItem.is(player.getInventory().getItemInMainHand());
    }

    /** The held item shows how many rings are on the arm. Not while a throw is held, to leave the raised arm alone. */
    private static void show(Player player, Arms arms) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        int home = arms.shown(1);
        Color color = arms.worn.color();
        if (holds(player) && arms.use != Arms.Use.THROW
                && (RingItem.shown(hand) != home || !color.equals(RingItem.color(hand)))) {
            RingItem.show(hand, home, color);
            player.getInventory().setItemInMainHand(hand);
        }
    }

    // ---- Five or ten ----

    /** Five rings, or all ten. Not while some are out: that would be a way to call them back at once. */
    boolean count(Player player, boolean ten) {
        Arms arms = arms(player);
        if (arms.isBusy() || arms.anyOut()) {
            tell(player, "Wait for the rings to come back", false);
            return false;
        }
        arms.worn.ten = ten;
        arms.worn.save(player);
        Fx.sound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8, ten ? 1.2 : 1.6);
        return true;
    }

    /** F. {@link OtherArm} keeps the hands from swapping. */
    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (holds(player) && count(player, !arms(player).worn.ten)) {
            tell(player, arms(player).worn.ten ? "Ten rings" : "Five rings", true);
        }
    }

    // ---- Left click ----

    /** The swing hits an area, so Minecraft's own hit would be a second one. */
    @EventHandler(ignoreCancelled = true)
    public void beforeAttack(PrePlayerAttackEntityEvent event) {
        if (event.getAttacked() instanceof LivingEntity && holds(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Every left click counts, hit or miss. */
    @EventHandler(ignoreCancelled = true)
    public void onPunch(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING || !holds(player)) {
            return;
        }
        Arms arms = arms(player);
        int now = Bukkit.getCurrentTick();
        if (now < arms.nextSwing) {
            return;
        }
        Moves.endLeap(arms);
        if (arms.move != null || arms.here(0) + arms.here(1) == 0) {
            return;
        }
        arms.nextSwing = now + Settings.MELEE_TICKS;
        if (player.isSneaking()) {
            endSwing(arms, true);
            Moves.burst(player, arms);
        } else {
            swing(player, arms);
        }
    }

    private void swing(Player player, Arms arms) {
        endSwing(arms, true);
        Arms.Swing swing = new Arms.Swing();
        arms.flip = !arms.flip;
        swing.flip = arms.flip;
        for (int i = arms.here(0) + arms.here(1); i > 0; i--) {
            Spot spot = swingSpot(player, swing, swing.rings.size());
            swing.rings.add(Fx.ring(spot.at, arms.worn.color(), SWING_SIZE, spot.axis));
        }
        arms.swing = swing;
        arms.lastSwing = Bukkit.getCurrentTick();
        Location at = player.getLocation();
        Fx.sound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9, 1.1);
        Fx.sound(at, Sound.BLOCK_CHAIN_PLACE, 0.8, 1.5);

        AttributeInstance strength = player.getAttribute(Attribute.ATTACK_DAMAGE);
        swing.damage = strength == null ? Settings.MELEE_DAMAGE : strength.getValue();
        boolean any = false;
        for (LivingEntity target : reached(player)) {
            Arms other = target instanceof Player rival && holds(rival) ? find(rival) : null;
            if (other == null) {
                any |= hit(player, target, swing.damage);
            } else if (other.swing != null && other.swing.rivals.remove(player)) {
                clash(player, other.player);
            } else {
                swing.rivals.add(other.player);
            }
        }
        if (any) {
            Fx.sound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8, 1.2);
        }
    }

    private static boolean hit(Player player, LivingEntity target, double damage) {
        return Combat.hurt(target, damage, player, target.getLocation().toVector().subtract(player.getLocation().toVector()),
                Settings.MELEE_KNOCKBACK);
    }

    /** Both swung at each other: a loud clang, both are pushed apart, and neither is hurt. */
    private static void clash(Player one, Player two) {
        Location middle = one.getEyeLocation().add(two.getEyeLocation()).multiply(0.5).subtract(0, 0.3, 0);
        Fx.clang(middle);
        Vector apart = two.getLocation().toVector().subtract(one.getLocation().toVector()).setY(0);
        apart = apart.lengthSquared() < 1e-3 ? ahead(one) : apart.normalize();
        Fx.circle(Worn.of(one), middle, apart, 0.9);
        Fx.circle(Worn.of(two), middle, apart, 1.4);
        two.setVelocity(apart.clone().multiply(0.45).setY(0.15));
        one.setVelocity(apart.multiply(-0.45).setY(0.15));
        tell(one, "Clash!", true);
        tell(two, "Clash!", true);
    }

    /** Everyone in front the swing reaches, and whatever the player aims at. */
    private static List<LivingEntity> reached(Player player) {
        Location eye = player.getEyeLocation(), feet = player.getLocation();
        double reach = Settings.MELEE_REACH;
        Vector ahead = ahead(player);
        List<LivingEntity> hit = new ArrayList<>();
        for (LivingEntity target : feet.getNearbyLivingEntities(reach + 2)) {
            if (!Combat.isTarget(target, player) || !player.hasLineOfSight(target)) {
                continue;
            }
            // Measured level with the target: how high it stands is checked on its own.
            Location level = feet.clone();
            level.setY(Math.clamp(feet.getY(), target.getBoundingBox().getMinY(), target.getBoundingBox().getMaxY()));
            Vector way = target.getLocation().toVector().subtract(feet.toVector()).setY(0);
            boolean inFront = way.lengthSquared() < 0.5 || way.normalize().dot(ahead) > 0.35;
            double up = target.getLocation().getY() - feet.getY();
            if (inFront && Combat.away(target, level) <= reach && up <= player.getHeight() + 0.5 && up + target.getHeight() >= -0.5) {
                hit.add(target);
            }
        }
        RayTraceResult aimed = player.getWorld().rayTrace(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER, true,
                0.1, entity -> Combat.isAimable(entity, player));
        if (aimed != null && aimed.getHitEntity() instanceof LivingEntity target && !hit.contains(target)) {
            hit.add(target);
        }
        return hit;
    }

    private static void stepSwing(Player player, Arms arms) {
        Arms.Swing swing = arms.swing;
        if (swing == null) {
            return;
        }
        if (++swing.ticks == CLASH_TICKS) {
            hitRivals(player, swing);
        }
        if (swing.ticks > SWING_TICKS || !holds(player) || swing.rings.stream().anyMatch(ring -> !ring.isValid())) {
            endSwing(arms, false);
            return;
        }
        for (int i = 0; i < swing.rings.size(); i++) {
            ItemDisplay ring = swing.rings.get(i);
            Spot spot = swingSpot(player, swing, i);
            // The far ones make the arc; trails on all ten would hide who you're fighting.
            if (i % 2 == 1 && ring.getWorld().equals(spot.at.getWorld())) {
                Fx.trail(arms.worn, ring.getLocation(), spot.at, 0.6f);
            }
            Fx.move(ring, spot.at, Fx.facing(spot.axis), SWING_SIZE);
        }
    }

    /** They didn't swing back in time. */
    private static void hitRivals(Player player, Arms.Swing swing) {
        List<Player> rivals = List.copyOf(swing.rivals);
        swing.rivals.clear();
        for (Player rival : rivals) {
            if (!player.isDead() && rival.isOnline() && rival.getWorld().equals(player.getWorld())
                    && Combat.isTarget(rival, player) && hit(player, rival, swing.damage)) {
                Fx.sound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8, 1.2);
            }
        }
    }

    private record Spot(Location at, Vector axis) {
    }

    /**
     * Where a swinging ring is: the rings are strung out from the hand to as far as the swing reaches, sweeping from
     * one side to the other, the far ones a bit behind. Every other one lies flat, like the links of a chain.
     */
    private static Spot swingSpot(Player player, Arms.Swing swing, int place) {
        double done = Math.min(1, swing.ticks / (double) SWING_TICKS), eased = done * done * (3 - 2 * done);
        double angle = (swing.flip ? 1 : -1) * (1.25 - 2.5 * eased + place * 0.05);
        double far = 0.7 + (Settings.MELEE_REACH - 0.7) * place / 9 * (0.45 + 0.55 * Math.sin(Math.PI * Math.min(1, done + 0.15)));
        Location at = player.getEyeLocation();
        Vector out = at.getDirection().multiply(Math.cos(angle)).add(right(player).multiply(Math.sin(angle)));
        at.add(out.clone().multiply(far)).subtract(0, 0.35, 0);
        return new Spot(at, place % 2 == 0 ? out.getCrossProduct(new Vector(0, 1, 0)) : new Vector(0, 1, 0));
    }

    private static void endSwing(Arms arms, boolean land) {
        Arms.Swing swing = arms.swing;
        if (swing != null) {
            arms.swing = null;
            swing.rings.forEach(ItemDisplay::remove);
            if (land) {
                hitRivals(arms.player, swing);
            }
        }
    }

    // ---- Right click ----

    private static boolean isUsing(Player player) {
        return player.hasActiveItem() && RingItem.is(player.getActiveItem());
    }

    private static void stepUse(Player player, Arms arms) {
        if (!isUsing(player)) {
            arms.use = null;
            arms.held = 0;
            return;
        }
        if (arms.use == null) {
            arms.use = choose(player, arms);
        }
        if (arms.use == Arms.Use.THROW) {
            stepCharge(player, arms);
        } else {
            arms.held = 0;
        }
    }

    /** What a right click is for: Shift defends, sprinting is a Barrage when that's ready, and all others are throws. */
    private static Arms.Use choose(Player player, Arms arms) {
        if (player.isSneaking()) {
            Moves.endLeap(arms);
            endSwing(arms, true);
            return Moves.defend(player, arms) ? Arms.Use.DEFEND : Arms.Use.NOTHING;
        }
        if (player.getCurrentInput().isSprint() || player.isSprinting()) {
            Moves.endLeap(arms);
            if (Moves.canBarrage(arms)) {
                Moves.barrage(player, arms);
                return Arms.Use.NOTHING;
            }
        }
        return Arms.Use.THROW;
    }

    /** While a throw is held, energy gathers in the raised hand, more and more. */
    private static void stepCharge(Player player, Arms arms) {
        int held = arms.held = player.getActiveItemUsedTime();
        Location hand = raisedHand(player);
        double power = Math.min(1, held / (double) Settings.CHARGE_TICKS);
        Color color = arms.worn.color();
        if (held > 3 && held % 2 == 0) {
            // Sparks close in from outside and above, never from in front of the player's own eyes.
            Vector random = Vector.getRandom();
            Vector around = right(player).multiply(random.getX() * 0.6).add(ahead(player).multiply(random.getZ() * 0.5 - 0.1))
                    .setY(random.getY() * 0.6 - 0.1);
            Fx.dust(hand.clone().add(around), color, 0.6f);
            Fx.dust(hand.clone().add(around.multiply(0.5)), color, 0.8f);
            player.getWorld().spawnParticle(Particle.DUST, hand, 1 + (int) (power * 3), 0.12, 0.12, 0.12, 0,
                    new Particle.DustOptions(color, 0.6f + (float) power * 0.6f));
        }
        if (held == Settings.CHARGE_TICKS) {
            Fx.sound(hand, Sound.BLOCK_BEACON_POWER_SELECT, 0.5, 2);
            Fx.sparks(hand, 14, 0.4);
            tell(player, "Fully charged", true);
        } else if (held > Settings.CHARGE_TICKS && held % 5 == 0) {
            Fx.sparks(hand, 3, 0.15);
        } else if (held < Settings.CHARGE_TICKS && held > 3 && held % 4 == 0) {
            Fx.sound(hand, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.4 + power * 0.4, 0.7 + power);
        }
    }

    /** Letting go throws. Switching to another item instead doesn't. */
    @EventHandler
    public void onLetGo(PlayerStopUsingItemEvent event) {
        Player player = event.getPlayer();
        if (!RingItem.is(event.getItem()) || !holds(player)) {
            return;
        }
        Arms arms = arms(player);
        // A click so quick that no tick saw it.
        Arms.Use use = arms.use == null ? choose(player, arms) : arms.use;
        arms.use = null;
        if (use != Arms.Use.THROW) {
            return;
        }
        Moves.endLeap(arms);
        if (arms.move != null) {
            tell(player, "The rings are still busy", false);
            return;
        }
        endSwing(arms, true);
        int out = arms.out(1);
        // Five at once needs the whole arm. With a ring still out, it's a normal throw.
        if (event.getTicksHeldFor() >= Settings.CHARGE_TICKS && out == 0) {
            Flight.Volley volley = new Flight.Volley();
            volley.range = Settings.CHARGED_RANGE;
            volley.damage = Settings.CHARGED_DAMAGE;
            volley.bounceDamage = Settings.CHARGED_BOUNCE;
            volley.knockback = Settings.CHARGED_KNOCKBACK;
            shoot(player, arms, volley, hand(player, 1), 0, 5, 1);
        } else if (out < Settings.THROW_MOST) {
            Flight.Volley volley = new Flight.Volley();
            volley.range = Settings.THROW_RANGE;
            volley.damage = Settings.THROW_DAMAGE;
            volley.bounceDamage = Settings.THROW_BOUNCE;
            volley.knockback = Settings.THROW_KNOCKBACK;
            shoot(player, arms, volley, hand(player, 1), 0, 1, 1);
        } else {
            tell(player, "The rings are still out", false);
            return;
        }
        player.swingMainHand();
    }

    /** One ring of a Barrage. */
    static void shoot(Player player, Arms arms, Location from, double range, double spread, double damage, double bounce,
                      double knockback, int arm) {
        Flight.Volley volley = new Flight.Volley();
        volley.range = range;
        volley.damage = damage;
        volley.bounceDamage = bounce;
        volley.knockback = knockback;
        shoot(player, arms, volley, from, spread, 1, arm);
    }

    /** Sends {@code count} rings of an arm to where the player aims, at most {@code spread} blocks beside it. */
    private static void shoot(Player player, Arms arms, Flight.Volley volley, Location from, double spread, int count, int arm) {
        Location eye = player.getEyeLocation();
        // Not from inside a wall the player stands against.
        Vector reach = from.toVector().subtract(eye.toVector());
        if (reach.lengthSquared() > 1e-6 && player.getWorld().rayTraceBlocks(eye, reach, reach.length(),
                FluidCollisionMode.NEVER, true) != null) {
            from = eye.clone();
        }
        RayTraceResult aimed = player.getWorld().rayTrace(eye, eye.getDirection(), volley.range, FluidCollisionMode.NEVER,
                true, 0.1, entity -> Combat.isAimable(entity, player));
        Vector to = aimed != null ? aimed.getHitPosition() : eye.toVector().add(eye.getDirection().multiply(volley.range));
        if (spread > 0) {
            to.add(new Vector(Fx.random(-spread, spread), Fx.random(-spread, spread), Fx.random(-spread, spread)));
        }
        Vector way = to.subtract(from.toVector());
        // With something right in front of the eyes, the hand is already past it.
        if (way.length() < 1 || way.dot(eye.getDirection()) <= 0) {
            from = eye.clone();
            way = eye.getDirection();
        }
        volley.way = way.normalize();
        volley.at = from.clone();
        volley.speed = Settings.THROW_SPEED;
        float size = count > 1 ? Flight.CHARGED_SIZE : Flight.THROWN_SIZE;
        for (int i = 0; i < count; i++) {
            volley.rings.add(new Flight.Ring(arm, Fx.ring(volley.at, arms.worn.color(), size, volley.way), volley.at, size, volley.way));
        }
        arms.volleys.add(volley);
        Fx.sound(from, count > 1 ? Sound.ITEM_TRIDENT_RIPTIDE_1 : Sound.ITEM_TRIDENT_THROW, 0.8, count > 1 ? 1.2 : 1.4);
    }

    // ---- Space ----

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        if (find(player) != null || holds(player)) {
            Dash.input(player, arms(player), event.getInput());
        }
    }

    // ---- Helpers ----

    static void tell(Player player, String text, boolean good) {
        player.sendActionBar(Component.text(text, good ? NamedTextColor.GOLD : NamedTextColor.RED));
    }

    /** The way the player faces, level with the ground. */
    static Vector ahead(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** To the side of the arm that throws: the right one, unless the player is left-handed. */
    private static Vector right(Player player) {
        Vector ahead = ahead(player);
        return new Vector(-ahead.getZ(), 0, ahead.getX()).multiply(player.getMainHand() == MainHand.LEFT ? -1 : 1);
    }

    /** The hand of an arm: 1 is the one that throws, 0 the other. */
    static Location hand(Player player, int arm) {
        return player.getEyeLocation().add(right(player).multiply(arm == 1 ? 0.35 : -0.35))
                .add(ahead(player).multiply(0.4)).subtract(0, 0.35, 0);
    }

    private static Location raisedHand(Player player) {
        return player.getEyeLocation().add(right(player).multiply(0.45)).add(ahead(player).multiply(0.35)).add(0, 0.35, 0);
    }

    /** Puts every ring back on the arms at once, and leaves nothing behind. */
    private static void putAway(Arms arms) {
        endSwing(arms, false);
        Moves.end(arms);
        Moves.hideBar(arms.player, arms);
        Dash.weigh(arms.player, arms.dash, true);
        arms.volleys.forEach(volley -> volley.rings.forEach(ring -> ring.display.remove()));
        arms.volleys.clear();
        arms.loose.forEach(ring -> ring.display.remove());
        arms.loose.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Arms arms = all.remove(event.getPlayer().getUniqueId());
        if (arms != null) {
            putAway(arms);
        }
    }
}
