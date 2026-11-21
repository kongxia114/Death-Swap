package com.deathswap.spectator;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 观战传送菜单的标识 + 槽位到玩家的映射。
 */
public final class SpectatorMenuHolder implements InventoryHolder {

    private final Map<Integer, UUID> targets = new HashMap<>();
    private Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public void bind(int slot, UUID uuid) {
        targets.put(slot, uuid);
    }

    public UUID targetAt(int slot) {
        return targets.get(slot);
    }
}
