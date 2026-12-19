package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.entity.Player;

import java.util.Map;

/**
 * Signin 与 MoBoxGame-Menu 之间的隔离桥接。
 *
 * 主流程和命令只依赖本接口，Menu 缺失或 API 不兼容时不会触发 Menu 类解析。
 */
public interface SigninMenuBridge {
    boolean isAvailable();

    String getUnavailableReason();

    boolean open(Player viewer,Map<String,Object> state);

    boolean isOpen(Player viewer);

    boolean reloadProvider();

    void unregister();
}