package org.moboxmc.MoBoxGame.Signin.Integration;

/**
 * 插件运行期日志与全局消息前缀桥接。
 *
 * 默认使用插件自身 Logger 与本地前缀；安装 MoBoxGame-Lib 时切换为共享实现。
 */
public interface RuntimeBridge {
    void info(String message);

    void warn(String message);

    void error(String message);

    void error(String message, Throwable throwable);

    String getGlobalPrefix();

    boolean isLibAvailable();
}
