package org.moboxmc.MoBoxGame.Signin.Integration;

import org.bukkit.plugin.java.JavaPlugin;
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;

/**
 * 安装并启用 MoBoxGame-Lib 时使用的桥接实现。
 *
 * 该类只会在检测到 MoBoxGame-Lib 后由反射加载，避免未安装 Lib 时出现类加载错误。
 */
public final class LibRuntimeBridge implements RuntimeBridge {
    private final LibApi lib;
    private final LibLogger logger;

    public LibRuntimeBridge(JavaPlugin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.lib = plugin.getServer().getServicesManager().load(LibApi.class);
        if (lib == null || !lib.isStarted()) {
            throw new IllegalStateException("MoBoxGame-Lib 未提供已启动的 LibApi");
        }
        this.logger = lib.getPlatform().getLogger();
    }

    @Override
    public void info(String message) {
        logger.info(message);
    }

    @Override
    public void warn(String message) {
        logger.warn(message);
    }

    @Override
    public void error(String message) {
        logger.error(message);
    }

    @Override
    public void error(String message, Throwable throwable) {
        logger.error(message,throwable);
    }

    @Override
    public String getGlobalPrefix() {
        try {
            MessageService messages = lib.getMessages();
            if (messages == null) {
                return null;
            }
            String prefix = messages.prefix();
            if (prefix == null || prefix.trim().isEmpty()) {
                return null;
            }
            return prefix;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public boolean isLibAvailable() {
        return true;
    }
}
