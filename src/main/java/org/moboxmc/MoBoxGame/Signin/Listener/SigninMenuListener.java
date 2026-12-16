package org.moboxmc.MoBoxGame.Signin.Listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.moboxmc.MoBoxGame.Signin.Menu.SigninMenuHolder;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;

import java.util.Collections;

/**
 * 处理签到 GUI 点击，只允许菜单持有者点击领取按钮。
 */
public final class SigninMenuListener implements Listener {
    private final MoBoxGameSignin plugin;

    public SigninMenuListener(MoBoxGameSignin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        Object rawHolder = top.getHolder();
        if (!(rawHolder instanceof SigninMenuHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        if (event.getRawSlot() < 0 || event.getRawSlot() >= top.getSize()) {
            return;
        }
        SigninMenuHolder holder = (SigninMenuHolder) rawHolder;
        if (event.getRawSlot() != holder.getClaimSlot()) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!player.getUniqueId().equals(holder.getViewerId())) {
            return;
        }
        if (holder.isViewOnly()) {
            plugin.send(player,"player.view-only",Collections.<String,Object>emptyMap());
            return;
        }
        plugin.getClaimService().claim(player);
    }
}
