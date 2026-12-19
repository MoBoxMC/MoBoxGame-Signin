package org.moboxmc.MoBoxGame.Signin;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.command.CommandExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.moboxmc.MoBoxGame.Signin.API.SigninApi;
import org.moboxmc.MoBoxGame.Signin.API.SigninApiService;
import org.moboxmc.MoBoxGame.Signin.Command.SigninAdminCommand;
import org.moboxmc.MoBoxGame.Signin.Command.SigninCommand;
import org.moboxmc.MoBoxGame.Signin.Config.ConfigException;
import org.moboxmc.MoBoxGame.Signin.Config.ConfigLoader;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.PluginTemplate;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninDatabase;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Database.SqliteDriverLoader;
import org.moboxmc.MoBoxGame.Signin.Integration.RuntimeBridge;
import org.moboxmc.MoBoxGame.Signin.Integration.RuntimeBridgeLoader;
import org.moboxmc.MoBoxGame.Signin.Integration.SigninMenuBridge;
import org.moboxmc.MoBoxGame.Signin.Integration.SigninMenuBridgeLoader;
import org.moboxmc.MoBoxGame.Signin.Menu.SigninMenuService;
import org.moboxmc.MoBoxGame.Signin.Service.ClaimService;
import org.moboxmc.MoBoxGame.Signin.Service.DatabaseExecutor;
import org.moboxmc.MoBoxGame.Signin.Service.RewardDeliveryService;
import org.moboxmc.MoBoxGame.Signin.Service.StatusService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * MoBoxGame-Signin 插件入口。
 */
public final class MoBoxGameSignin extends JavaPlugin {
    private volatile SigninSettings settings;
    private volatile MessageBundle messageBundle;
    private volatile boolean ready;
    private volatile boolean shuttingDown;

    private Path dataFolderPath;
    private RuntimeBridge runtimeBridge;
    private SqliteDriverLoader sqliteDriverLoader;
    private SigninDatabase database;
    private SigninRepository repository;
    private DatabaseExecutor databaseExecutor;
    private SigninApiService apiService;
    private ClaimService claimService;
    private SigninMenuService menuService;
    private StatusService statusService;
    private boolean apiRegistered;

    @Override
    public void onEnable() {
        shuttingDown = false;
        try {
            dataFolderPath = getDataFolder().toPath().toAbsolutePath().normalize();
            Files.createDirectories(dataFolderPath);
            PluginTemplate.copyIfMissing(this,dataFolderPath.resolve("config.yml"),ConfigLoader.CONFIG_RESOURCE);
            Path configPath = dataFolderPath.resolve("config.yml");
            YamlConfiguration rawConfig = ConfigLoader.loadYaml(configPath);
            String messagesFile = ConfigLoader.readMessagesFile(rawConfig);
            Path messagesPath = ConfigLoader.resolveInside(dataFolderPath,messagesFile,"messages.file");
            PluginTemplate.copyIfMissing(this,messagesPath,ConfigLoader.MESSAGES_RESOURCE);

            SigninSettings loadedSettings = ConfigLoader.loadSettings(rawConfig);
            MessageBundle loadedMessages = MessageBundle.load(messagesPath);
            this.settings = loadedSettings;
            this.messageBundle = loadedMessages;
            this.runtimeBridge = RuntimeBridgeLoader.load(this);

            this.sqliteDriverLoader = SqliteDriverLoader.load(dataFolderPath,getClass().getClassLoader());
            Path databasePath = ConfigLoader.resolveInside(dataFolderPath,
                    loadedSettings.getDatabasePath(),"database.path");
            this.database = new SigninDatabase(databasePath,loadedSettings.getBusyTimeoutMillis(),
                    sqliteDriverLoader);
            this.database.initialize();
            this.repository = new SigninRepository(database);
            this.databaseExecutor = new DatabaseExecutor(loadedSettings.getQueueCapacity(),
                    "MoBoxGame-Signin-DB");
            this.apiService = new SigninApiService(repository,databaseExecutor,
                    new Supplier<SigninSettings>() {
                        @Override
                        public SigninSettings get() {
                            return getSigninSettings();
                        }
                    });
            RewardDeliveryService deliveryService = new RewardDeliveryService(runtimeBridge);
            this.claimService = new ClaimService(this,repository,databaseExecutor,deliveryService);
            SigninMenuBridge menuBridge = SigninMenuBridgeLoader.load(this);
            this.menuService = new SigninMenuService(this,repository,databaseExecutor,menuBridge);
            this.statusService = new StatusService(this);

            SigninCommand signinCommand = new SigninCommand(this,statusService);
            SigninAdminCommand adminCommand = new SigninAdminCommand(this,statusService);
            registerCommand("signin",signinCommand,signinCommand);
            registerCommand("signinadmin",adminCommand,adminCommand);
            getServer().getServicesManager().register(SigninApi.class,apiService,this,ServicePriority.Normal);
            apiRegistered = true;
            apiService.setReady(true);
            ready = true;

            runtimeBridge.info("MoBoxGame-Signin 已启用，API " + SigninApi.API_VERSION
                    + "，SQLite=" + database.getDatabasePath()
                    + "，时区=" + loadedSettings.getTimeZone().getId()
                    + "，连续周期=" + loadedSettings.getRewards().getCycleLength() + " 天"
                    + "，SQLite JDBC=" + sqliteDriverLoader.getDriverVersion());
            if (runtimeBridge.isLibAvailable()) {
                runtimeBridge.info("已接入 MoBoxGame-Lib 日志与全局消息前缀");
            } else {
                runtimeBridge.info("未检测到 MoBoxGame-Lib，使用本地日志与消息前缀");
            }
            if (!menuService.isMenuAvailable()) {
                runtimeBridge.warn("签到 GUI 已禁用：" + menuService.getUnavailableReason());
            }
        } catch (Throwable throwable) {
            getLogger().log(Level.SEVERE,"MoBoxGame-Signin 初始化失败",throwable);
            cleanupResources();
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        ready = false;
        shuttingDown = true;
        if (apiRegistered && apiService != null) {
            getServer().getServicesManager().unregister(SigninApi.class,apiService);
            apiRegistered = false;
        }
        cleanupResources();
    }

    private void cleanupResources() {
        ready = false;
        if (menuService != null) {
            menuService.shutdown();
            menuService = null;
        }
        if (apiService != null) {
            apiService.setReady(false);
        }
        if (databaseExecutor != null) {
            long timeout = settings == null ? 5000L : settings.getShutdownTimeoutMillis();
            boolean finished = databaseExecutor.shutdown(timeout);
            if (!finished && runtimeBridge != null) {
                runtimeBridge.warn("等待签到数据库任务结束超时，已中断剩余队列");
            }
            databaseExecutor = null;
        }
        if (sqliteDriverLoader != null) {
            sqliteDriverLoader.close();
            sqliteDriverLoader = null;
        }
        database = null;
        repository = null;
    }

    private void registerCommand(String name,CommandExecutor executor,TabCompleter completer) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            throw new IllegalStateException("plugin.yml 未声明命令：" + name);
        }
        command.setExecutor(executor);
        command.setTabCompleter(completer);
    }

    /**
     * 热重载配置、奖励与消息；数据库路径、SQLite 超时、异步队列和 messages.file 需重启。
     */
    public boolean reloadPluginConfig() {
        if (shuttingDown || dataFolderPath == null || settings == null || runtimeBridge == null) {
            return false;
        }
        SigninSettings oldSettings = settings;
        try {
            Path configPath = dataFolderPath.resolve("config.yml");
            YamlConfiguration rawConfig = ConfigLoader.loadYaml(configPath);
            String newMessagesFile = ConfigLoader.readMessagesFile(rawConfig);
            if (!oldSettings.getMessagesFile().equals(newMessagesFile)) {
                runtimeBridge.warn("messages.file 修改后需要重启服务器，本次热重载已取消");
                return false;
            }
            SigninSettings newSettings = ConfigLoader.loadSettings(rawConfig);
            if (!oldSettings.getDatabasePath().equals(newSettings.getDatabasePath())
                    || oldSettings.getBusyTimeoutMillis() != newSettings.getBusyTimeoutMillis()
                    || oldSettings.getQueueCapacity() != newSettings.getQueueCapacity()
                    || oldSettings.getShutdownTimeoutMillis() != newSettings.getShutdownTimeoutMillis()) {
                runtimeBridge.warn("数据库路径、SQLite 超时或异步队列修改后需要重启服务器，本次热重载已取消");
                return false;
            }
            Path messagesPath = ConfigLoader.resolveInside(dataFolderPath,
                    newSettings.getMessagesFile(),"messages.file");
            MessageBundle newMessages = MessageBundle.load(messagesPath);
            this.settings = newSettings;
            this.messageBundle = newMessages;
            if (menuService != null && !menuService.reloadMenuRegistration()) {
                runtimeBridge.warn("签到配置已重载，但 MenuProvider 重新注册失败，GUI 暂时不可用");
            }
            runtimeBridge.info("MoBoxGame-Signin 配置、奖励与消息已重新加载，周期 "
                    + newSettings.getRewards().getCycleLength() + " 天，里程碑 "
                    + newSettings.getRewards().getEnabledMilestoneDays().size() + " 个");
            return true;
        } catch (ConfigException e) {
            runtimeBridge.error("MoBoxGame-Signin 配置重载失败",e);
            return false;
        } catch (RuntimeException e) {
            runtimeBridge.error("MoBoxGame-Signin 配置重载异常",e);
            return false;
        }
    }

    public boolean runSync(Runnable task) {
        if (task == null) {
            return false;
        }
        if (shuttingDown || !isEnabled()) {
            return false;
        }
        if (Bukkit.isPrimaryThread()) {
            task.run();
            return true;
        }
        try {
            Bukkit.getScheduler().runTask(this,task);
            return true;
        } catch (RuntimeException e) {
            if (runtimeBridge != null) {
                runtimeBridge.error("无法将签到回调调度到主线程",e);
            }
            return false;
        }
    }

    public void send(CommandSender sender,String key,Map<String,Object> placeholders) {
        if (sender == null) {
            return;
        }
        MessageBundle bundle = messageBundle;
        if (bundle == null) {
            return;
        }
        Map<String,Object> values = placeholders == null
                ? Collections.<String,Object>emptyMap() : placeholders;
        sender.sendMessage(bundle.getPrefix(runtimeBridge) + bundle.get(key,values));
    }

    public void sendList(CommandSender sender,String key,Map<String,Object> placeholders) {
        if (sender == null) {
            return;
        }
        MessageBundle bundle = messageBundle;
        if (bundle == null) {
            return;
        }
        Map<String,Object> values = placeholders == null
                ? Collections.<String,Object>emptyMap() : placeholders;
        String prefix = bundle.getPrefix(runtimeBridge);
        List<String> lines = bundle.getList(key,values);
        for (int i = 0; i < lines.size(); i++) {
            sender.sendMessage(prefix + lines.get(i));
        }
    }

    public void sendPlayer(UUID playerId,String key,Map<String,Object> placeholders) {
        if (playerId == null) {
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            send(player,key,placeholders);
        }
    }

    public void refreshOpenMenu(Player player) {
        if (!shuttingDown && player != null && player.isOnline() && menuService != null) {
            menuService.refreshOpenMenu(player);
        }
    }

    public SigninSettings getSigninSettings() {
        return settings;
    }

    public MessageBundle getMessageBundle() {
        return messageBundle;
    }

    public RuntimeBridge getRuntimeBridge() {
        return runtimeBridge;
    }

    public SigninRepository getRepository() {
        return repository;
    }

    public DatabaseExecutor getDatabaseExecutor() {
        return databaseExecutor;
    }

    public SigninApiService getApiService() {
        return apiService;
    }

    public ClaimService getClaimService() {
        return claimService;
    }

    public SigninMenuService getMenuService() {
        return menuService;
    }

    public boolean isMenuAvailable() {
        return menuService != null && menuService.isMenuAvailable();
    }

    public boolean isReady() {
        return ready;
    }
}
