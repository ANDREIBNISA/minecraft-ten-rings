package com.example.minecrafttenringsplugin;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;

/**
 * While the Ten Rings are held, an empty off hand shows the five rings of the other arm. That item can't be moved,
 * dropped or kept, and it goes away by itself. A shield or totem in the off hand stays where it is.
 */
final class OtherArm implements Listener {

    private final Plugin plugin;
    private final Rings rings;

    OtherArm(Plugin plugin, Rings rings) {
        this.plugin = plugin;
        this.rings = rings;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::show), 1, 1);
    }

    private void show(Player player) {
        PlayerInventory inventory = player.getInventory();
        ItemStack off = inventory.getItemInOffHand();
        boolean shown = RingItem.isOtherArm(off);
        Arms arms = Rings.holds(player) ? rings.find(player) : null;
        // With five rings, the other arm is bare.
        if (arms != null && arms.worn.ten) {
            int home = arms.shown(0);
            Color color = arms.worn.color();
            if (off.isEmpty() || shown && (RingItem.shown(off) != home || !color.equals(RingItem.color(off)))) {
                inventory.setItemInOffHand(RingItem.otherArm(home, color));
            }
        } else if (shown) {
            inventory.setItemInOffHand(null);
        }
        ItemStack[] storage = inventory.getStorageContents();
        for (int i = 0; i < storage.length; i++) {
            if (RingItem.isOtherArm(storage[i])) {
                inventory.setItem(i, null);
            }
        }
        if (RingItem.isOtherArm(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        boolean swapsOffHand = event.getClick() == ClickType.SWAP_OFFHAND
                && RingItem.isOtherArm(event.getWhoClicked().getInventory().getItemInOffHand());
        if (swapsOffHand || RingItem.isOtherArm(event.getCurrentItem()) || RingItem.isOtherArm(event.getCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (RingItem.isOtherArm(event.getOldCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (RingItem.isOtherArm(event.getItemDrop().getItemStack())) {
            event.getItemDrop().remove();
        }
    }

    /** F is for five or ten rings. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (Rings.holds(event.getPlayer()) || RingItem.isOtherArm(event.getPlayer().getInventory().getItemInOffHand())) {
            event.setCancelled(true);
        }
    }

    /** Not into an item frame, or to an allay. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                && RingItem.isOtherArm(event.getPlayer().getInventory().getItemInOffHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(RingItem::isOtherArm);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PlayerInventory inventory = event.getPlayer().getInventory();
        if (RingItem.isOtherArm(inventory.getItemInOffHand())) {
            inventory.setItemInOffHand(null);
        }
    }

    /** A Heart of the Sea makes a conduit, but the rings aren't one. */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        if (Arrays.stream(event.getInventory().getMatrix()).anyMatch(RingItem::is)) {
            event.getInventory().setResult(null);
        }
    }
}
