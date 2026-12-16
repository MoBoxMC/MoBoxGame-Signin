package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/**
 * 按运行环境选择本地日志实现或可选 MoBoxGame-Lib 实现。
 */
public final class RuntimeBridgeLoader {
    private static final String LIB_BRIDGE_CLASS = "org.moboxmc.MoBoxGame.Signin.Integration.LibRuntimeBridge";

    private RuntimeBridgeLoader() {
    }

    public static RuntimeBridge load(JavaPlugin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        try {
            if (plugin.getServer().getPluginManager().getPlugin("MoBoxGame-Lib") != null) {
                Class<?> bridgeClass = Class.forName(LIB_BRIDGE_CLASS,true,plugin.getClass().getClassLoader());
                Object instance = bridgeClass.getConstructor(JavaPlugin.class).newInstance(plugin);
                if (instance instanceof RuntimeBridge) {
                    return (RuntimeBridge) instance;
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().log(Level.WARNING,"MoBoxGame-Lib 桥接初始化失败，已回退到本地日志与前缀",throwable);
        }
        return new DefaultRuntimeBridge(plugin);
    }
}
