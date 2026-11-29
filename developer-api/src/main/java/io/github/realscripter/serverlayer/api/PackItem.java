package io.github.realscripter.serverlayer.api;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Definition for a plugin-owned item backed by an existing Minecraft material.
 * Its identifier is stored on Paper and survives inventory saves and transfers.
 */
public record PackItem(NamespacedKey id, Material base, Optional<NamespacedKey> model,
                       Component name, List<Component> lore, boolean glint) {
    private static final NamespacedKey ITEM_ID = Objects.requireNonNull(NamespacedKey.fromString("serverlayer:item_id"));

    public PackItem {
        Objects.requireNonNull(id);
        Objects.requireNonNull(base);
        Objects.requireNonNull(model);
        Objects.requireNonNull(name);
        lore = List.copyOf(lore);
        if (!base.isItem() || base.isAir()) throw new IllegalArgumentException("Base material must be an item");
        if (id.toString().length() > 128) throw new IllegalArgumentException("Item identifier is too long");
        if (lore.size() > 20) throw new IllegalArgumentException("At most 20 lore lines");
    }

    /** Creates a stack. A model, when supplied, is resolved by Minecraft through its active resource packs. */
    public ItemStack create(int amount) {
        if (amount < 1 || amount > base.getMaxStackSize()) throw new IllegalArgumentException("Invalid amount");
        var item = new ItemStack(base, amount);
        item.editMeta(meta -> {
            meta.itemName(name);
            meta.lore(lore);
            if (glint) meta.setEnchantmentGlintOverride(true);
            model.ifPresent(meta::setItemModel);
            meta.getPersistentDataContainer().set(ITEM_ID, PersistentDataType.STRING, id.toString());
        });
        return item;
    }

    /** Creates a preview layer using this item's base material and resource-pack model. */
    public Ui.ItemPreview preview(UiRect bounds) {
        return new Ui.ItemPreview(bounds.x(), bounds.y(), bounds.width(), bounds.height(),
            base.getKey().toString(), model.map(NamespacedKey::toString).orElse(""));
    }

    public boolean matches(ItemStack item) {
        return item != null && item.getType() == base && identify(item).filter(id::equals).isPresent();
    }

    /** Reads the ServerLayer identifier from a stack. The calling plugin should still validate its own definition. */
    public static Optional<NamespacedKey> identify(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        String value = stack.getPersistentDataContainer().get(ITEM_ID, PersistentDataType.STRING);
        if (value == null || value.length() > 128) return Optional.empty();
        return Optional.ofNullable(NamespacedKey.fromString(value));
    }
}
