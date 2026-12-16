package org.moboxmc.MoBoxGame.Signin.Menu;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/**
 * 签到菜单的 InventoryHolder，用于识别点击来源和只读状态。
 */
public final class SigninMenuHolder implements InventoryHolder {
    private final UUID viewerId;
    private final UUID targetId;
    private final String targetName;
    private final boolean viewOnly;
    private final int claimSlot;
    private Inventory inventory;

    public SigninMenuHolder(UUID viewerId,UUID targetId,String targetName,boolean viewOnly,int claimSlot) {
        this.viewerId = viewerId;
        this.targetId = targetId;
        this.targetName = targetName;
        this.viewOnly = viewOnly;
        this.claimSlot = claimSlot;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public UUID getViewerId() {
        return viewerId;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getTargetName() {
        return targetName;
    }

    public boolean isViewOnly() {
        return viewOnly;
    }

    public int getClaimSlot() {
        return claimSlot;
    }
}
