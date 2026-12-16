package org.moboxmc.MoBoxGame.Signin.Config;

/**
 * 配置、消息或模板加载异常。
 */
public final class ConfigException extends RuntimeException {
    public ConfigException(String message) {
        super(message);
    }

    public ConfigException(String message, Throwable cause) {
        super(message,cause);
    }
}
