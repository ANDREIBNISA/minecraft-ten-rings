package com.example.minecrafttenringsplugin;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.stream.Stream;

/**
 * The Ten Rings: a Heart of the Sea that knows what it is, so nothing else in the game uses it. Its look says how many
 * rings are on the arm right now. {@link #otherArm} is what the empty off hand shows meanwhile.
 */
final class RingItem {

    static final String NAMESPACE = "minecrafttenringsplugin";
    private static final NamespacedKey KEY = new NamespacedKey(NAMESPACE, "item");
    private static final String RINGS = "ten_rings";
    private static final String OTHER_ARM = "other_arm";
    /** What items from an older version, or from before a reload, get anew. */
    private static final List<DataComponentType.Valued<?>> UPDATED = List.of(DataComponentTypes.ITEM_NAME,
            DataComponentTypes.LORE, DataComponentTypes.CUSTOM_MODEL_DATA, DataComponentTypes.ATTRIBUTE_MODIFIERS,
            DataComponentTypes.CONSUMABLE, DataComponentTypes.USE_EFFECTS);

    private RingItem() {
    }

    static ItemStack create() {
        ItemStack item = plain(RINGS);
        item.setData(DataComponentTypes.ITEM_NAME, Component.text("Ten Rings", NamedTextColor.GOLD));
        item.setData(DataComponentTypes.LORE, ItemLore.lore(Stream.of(
                "Left click: swing, " + Settings.hearts(Settings.MELEE_DAMAGE),
                "Right click: throw a ring, " + Settings.hearts(Settings.THROW_DAMAGE),
                "Hold right click: charged throw, " + Settings.hearts(Settings.CHARGED_DAMAGE),
                "Shift + left click: Burst, throws everyone back",
                "Hold Shift + right click: Defend",
                "Sprint + right click: Barrage, up to " + Settings.hearts(Settings.BARRAGE_DAMAGE * 10),
                "Space in the air: dash, or hop off walls",
                "F: five or ten rings")
                .map(line -> (Component) Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false))
                .toList()));
        // The swing itself is dealt by the plugin; these show in the tooltip, and Strength adds to them.
        item.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes()
                .addModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(NamespacedKey.minecraft("base_attack_damage"),
                        Settings.MELEE_DAMAGE - 1, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.MAINHAND)
                .addModifier(Attribute.ATTACK_SPEED, new AttributeModifier(NamespacedKey.minecraft("base_attack_speed"),
                        20.0 / Settings.MELEE_TICKS - 4, AttributeModifier.Operation.ADD_NUMBER), EquipmentSlotGroup.MAINHAND)
                .build());
        // Holding right-click raises the arm like throwing a trident. It would only be "eaten" after a whole day.
        item.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(86_400)
                .animation(ItemUseAnimation.TRIDENT).hasConsumeParticles(false)
                .sound(Key.key("minecraft", "intentionally_empty")).build());
        item.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().canSprint(true)
                .speedMultiplier((float) Settings.CHARGING_WALK).interactVibrations(false).build());
        look(item, RINGS, 5, Settings.SHANG_CHI_COLOR);
        return item;
    }

    /** The other arm's rings, for the off hand. Never stays with anyone. */
    static ItemStack otherArm(int rings, Color color) {
        ItemStack item = plain(OTHER_ARM);
        item.setData(DataComponentTypes.ITEM_NAME, Component.text("Ten Rings (other arm)", NamedTextColor.GOLD));
        look(item, OTHER_ARM, rings, color);
        return item;
    }

    /** One ring, for the ones flying and swinging. */
    static ItemStack flying(Color color) {
        ItemStack item = new ItemStack(Material.HEART_OF_THE_SEA);
        look(item, "ring", 1, color);
        return item;
    }

    private static ItemStack plain(String what) {
        ItemStack item = new ItemStack(Material.HEART_OF_THE_SEA);
        item.editPersistentDataContainer(data -> data.set(KEY, PersistentDataType.STRING, what));
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        return item;
    }

    private static void look(ItemStack item, String what, int rings, Color color) {
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData()
                .addString(NAMESPACE + ":" + what).addFloat(rings).addColor(color).addColor(color).build());
    }

    static boolean is(ItemStack item) {
        return RINGS.equals(what(item));
    }

    static boolean isOtherArm(ItemStack item) {
        return OTHER_ARM.equals(what(item));
    }

    private static String what(ItemStack item) {
        return item == null || item.getType() != Material.HEART_OF_THE_SEA ? null
                : item.getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    /** How many rings the item shows on the arm. */
    static int shown(ItemStack item) {
        CustomModelData look = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        return look == null || look.floats().isEmpty() ? -1 : Math.round(look.floats().getFirst());
    }

    static Color color(ItemStack item) {
        CustomModelData look = item.getData(DataComponentTypes.CUSTOM_MODEL_DATA);
        return look == null || look.colors().isEmpty() ? null : look.colors().getFirst();
    }

    static void show(ItemStack item, int rings, Color color) {
        look(item, RINGS, rings, color);
    }

    /** Gives everyone's rings the newest numbers and description. */
    static void updateAll(Player player) {
        ItemStack fresh = create();
        if (isOtherArm(player.getInventory().getItemInOffHand())) {
            // Comes back by itself, with the newest colors.
            player.getInventory().setItemInOffHand(null);
        }
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (is(contents[i])) {
                for (DataComponentType.Valued<?> type : UPDATED) {
                    copy(fresh, contents[i], type);
                }
                player.getInventory().setItem(i, contents[i]);
            }
        }
    }

    private static <T> void copy(ItemStack from, ItemStack to, DataComponentType.Valued<T> type) {
        T value = from.getData(type);
        if (value != null) {
            to.setData(type, value);
        }
    }
}
