package io.github.realscripter.serverlayer.api;

import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;

/** Uses namespaced item models supplied by a Minecraft resource pack. */
public record PackModel(Material base, NamespacedKey model) {
    public PackModel {
        Objects.requireNonNull(base);
        Objects.requireNonNull(model);
        if (!base.isItem() || base.isAir()) throw new IllegalArgumentException("Base material must be an item");
    }

    public ItemStack item(int amount) {
        if (amount < 1 || amount > base.getMaxStackSize()) throw new IllegalArgumentException("Invalid amount");
        ItemStack item = new ItemStack(base, amount);
        item.editMeta(meta -> meta.setItemModel(model));
        return item;
    }

    /**
     * Spawns a visual model at the center of the containing block. The calling plugin owns its
     * collision, interaction, persistence and removal. Call from the main thread.
     */
    public ItemDisplay blockVisual(Location location) {
        var world = Objects.requireNonNull(location.getWorld());
        Location center = new Location(world, location.getBlockX() + .5, location.getBlockY() + .5, location.getBlockZ() + .5);
        return world.spawn(center, ItemDisplay.class, display -> {
            display.setItemStack(item(1));
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            display.setPersistent(false);
        });
    }
}
