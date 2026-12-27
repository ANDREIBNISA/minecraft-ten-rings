package com.example.minecrafttenringsplugin;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Who the rings may hurt, and hurting them. The same rules as the Dungeons kit. */
final class Combat implements Listener {

    /** True while {@link #hurt} is hurting someone. */
    private static boolean dealing;
    private static boolean landed;
    /** True while {@link #shove} is finding out whether someone is protected. */
    private static boolean asking;

    /**
     * Hurts {@code victim}, even right after another hit, then knocks them {@code strength} blocks a tick along
     * {@code way}. Nothing happens to someone another plugin protects, like in claimed land. Tells whether it hit.
     */
    static boolean hurt(LivingEntity victim, double amount, Player by, Vector way, double strength) {
        landed = false;
        if (amount > 0) {
            victim.setNoDamageTicks(0);
            dealing = true;
            try {
                victim.damage(amount, DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(by)
                        .withDirectEntity(by).build());
            } finally {
                dealing = false;
            }
        }
        if (!landed) {
            return false;
        }
        knock(victim, way, strength);
        return true;
    }

    /** Only knocks {@code victim} back. Other plugins are asked first, as if it were a hit. */
    static void shove(LivingEntity victim, Player by, Vector way, double strength) {
        asking = true;
        try {
            DamageSource source = DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(by).withDirectEntity(by).build();
            if (!new EntityDamageByEntityEvent(by, victim, EntityDamageEvent.DamageCause.ENTITY_ATTACK, source, 0).callEvent()) {
                return;
            }
        } finally {
            asking = false;
        }
        knock(victim, way, strength);
    }

    /** Whether the hit happening right now is one of the rings'. */
    static boolean isRingHit() {
        return dealing;
    }

    static boolean isAsking() {
        return asking;
    }

    private static void knock(LivingEntity victim, Vector way, double strength) {
        Vector flat = way.clone().setY(0);
        AttributeInstance resistance = victim.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        double takes = 1 - (resistance == null ? 0 : Math.clamp(resistance.getValue(), 0.0, 1.0));
        if (!victim.isDead() && !(victim instanceof Boss) && !flat.isZero() && strength * takes > 0) {
            victim.setVelocity(flat.normalize().multiply(strength * takes).setY(Math.min(0.4, 0.1 + strength * 0.4) * takes));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        landed |= dealing;
    }

    /** What a swing may hit without aiming: enemies, and other players when the world allows fighting them. */
    static boolean isTarget(Entity entity, Player by) {
        if (entity instanceof Player player) {
            return !player.equals(by) && !player.isDead() && player.getWorld().getPVP()
                    && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
        }
        if (!(entity instanceof Mob mob) || mob.isDead() || isOwn(mob, by)) {
            return false;
        }
        if (Settings.HIT_PEACEFUL) {
            return true;
        }
        // Not an enderman or zombified piglin that was minding its own business.
        return mob instanceof Enderman || mob instanceof PigZombie ? mob.getTarget() != null
                : mob instanceof Enemy || by.equals(mob.getTarget());
    }

    /** What a throw or an aimed swing may hit: peaceful mobs always count too. */
    static boolean isAimable(Entity entity, Player by) {
        return entity instanceof Player ? isTarget(entity, by)
                : entity instanceof LivingEntity living && !living.isDead() && !(living instanceof ArmorStand) && !isOwn(living, by);
    }

    /** The player's own pet, or what they're riding. */
    private static boolean isOwn(Entity entity, Player player) {
        return entity.equals(player.getVehicle()) || entity instanceof Tameable pet && player.equals(pet.getOwner());
    }

    /** How far {@code where} is from the nearest part of {@code entity}. */
    static double away(Entity entity, Location where) {
        BoundingBox box = entity.getBoundingBox();
        return where.toVector().distance(new Vector(Math.clamp(where.getX(), box.getMinX(), box.getMaxX()),
                Math.clamp(where.getY(), box.getMinY(), box.getMaxY()), Math.clamp(where.getZ(), box.getMinZ(), box.getMaxZ())));
    }
}
