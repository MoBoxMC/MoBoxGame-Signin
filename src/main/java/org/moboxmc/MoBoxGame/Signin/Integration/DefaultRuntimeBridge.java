package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/**
 * 未安装 MoBoxGame-Lib 时使用的本地日志实现。
 */
public final class DefaultRuntimeBridge implements RuntimeBridge {
    private final Plugin plugin;

    public DefaultRuntimeBridge(Plugin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.plugin = plugin;
    }

    @Override
    public void info(String message) {
        plugin.getLogger().info(message);
    }

    @Override
    public void warn(String message) {
        plugin.getLogger().warning(message);
    }

    @Override
    public void error(String message) {
        plugin.getLogger().log(Level.SEVERE,message);
    }

    @Override
    public void error(String message, Throwable throwable) {
        plugin.getLogger().log(Level.SEVERE,message,throwable);
    }

    @Override
    public String getGlobalPrefix() {
        return null;
    }

    @Override
    public boolean isLibAvailable() {
        return false;
    }
}
