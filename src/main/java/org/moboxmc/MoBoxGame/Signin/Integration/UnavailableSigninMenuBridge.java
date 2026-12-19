package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.entity.Player;

import java.util.Map;

/**
 * Menu 不可用时拒绝所有 GUI 操作的显式降级实现。
 */
public final class UnavailableSigninMenuBridge implements SigninMenuBridge {
    private final String reason;

    public UnavailableSigninMenuBridge(String reason) {
        this.reason = reason == null || reason.trim().isEmpty()
                ? "MoBoxGame-Menu 未安装、未启用或 MenuApi 不兼容" : reason;
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public String getUnavailableReason() {
        return reason;
    }

    @Override
    public boolean open(Player viewer,Map<String,Object> state) {
        return false;
    }

    @Override
    public boolean isOpen(Player viewer) {
        return false;
    }

    @Override
    public boolean reloadProvider() {
        return false;
    }

    @Override
    public void unregister() {
        //没有需要注销的 Menu Provider
    }
}