package org.moboxmc.MoBoxGame.Signin.Config;

import java.time.LocalTime;
import java.time.ZoneId;

/**
 * 签到插件运行期只读配置快照。
 */
public final class SigninSettings {
    public static final int CURRENT_CONFIG_VERSION = 1;

    private final int configVersion;
    private final String messagesFile;
    private final String databasePath;
    private final int busyTimeoutMillis;
    private final int queueCapacity;
    private final int shutdownTimeoutMillis;
    private final ZoneId timeZone;
    private final LocalTime resetTime;
    private final RewardCatalog rewards;
    private final GuiSettings gui;

    public SigninSettings(int configVersion,String messagesFile,String databasePath,
                          int busyTimeoutMillis,int queueCapacity,int shutdownTimeoutMillis,
                          ZoneId timeZone,LocalTime resetTime,RewardCatalog rewards,GuiSettings gui) {
        this.configVersion = configVersion;
        this.messagesFile = messagesFile;
        this.databasePath = databasePath;
        this.busyTimeoutMillis = busyTimeoutMillis;
        this.queueCapacity = queueCapacity;
        this.shutdownTimeoutMillis = shutdownTimeoutMillis;
        this.timeZone = timeZone;
        this.resetTime = resetTime;
        this.rewards = rewards;
        this.gui = gui;
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public String getMessagesFile() {
        return messagesFile;
    }

    public String getDatabasePath() {
        return databasePath;
    }

    public int getBusyTimeoutMillis() {
        return busyTimeoutMillis;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public int getShutdownTimeoutMillis() {
        return shutdownTimeoutMillis;
    }

    public ZoneId getTimeZone() {
        return timeZone;
    }

    public LocalTime getResetTime() {
        return resetTime;
    }

    public RewardCatalog getRewards() {
        return rewards;
    }

    public GuiSettings getGui() {
        return gui;
    }
}
