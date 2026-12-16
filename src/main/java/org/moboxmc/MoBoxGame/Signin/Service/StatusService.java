package org.moboxmc.MoBoxGame.Signin.Service;

import org.bukkit.command.CommandSender;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.DatabaseStats;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Model.SigninTime;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Util.AsyncUtil;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * 管理员与命令行的签到状态文本输出。
 */
public final class StatusService {
    private final MoBoxGameSignin plugin;

    public StatusService(MoBoxGameSignin plugin) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件实例不能为空");
        }
        this.plugin = plugin;
    }

    public void sendDatabaseStatus(final CommandSender sender) {
        if (sender == null) {
            return;
        }
        final SigninSettings settings = plugin.getSigninSettings();
        final MessageBundle messages = plugin.getMessageBundle();
        CompletableFuture<DatabaseStats> future = plugin.getDatabaseExecutor().submit(
                new Callable<DatabaseStats>() {
                    @Override
                    public DatabaseStats call() throws Exception {
                        LocalDate today = SigninTime.effectiveDate(Instant.now(),
                                settings.getTimeZone(),settings.getResetTime());
                        return plugin.getRepository().loadStats(today);
                    }
                });
        future.whenComplete(new BiConsumer<DatabaseStats,Throwable>() {
            @Override
            public void accept(final DatabaseStats stats,final Throwable throwable) {
                plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (throwable != null) {
                            handleError(sender,"读取签到数据库状态失败",throwable);
                            return;
                        }
                        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                        placeholders.put("database",settings.getDatabasePath());
                        placeholders.put("ready",messages.get(plugin.getApiService().isReady()
                                ? "admin.status.ready-yes" : "admin.status.ready-no",
                                Collections.<String,Object>emptyMap()));
                        placeholders.put("players",String.valueOf(stats.getTotalPlayers()));
                        placeholders.put("today_signed",String.valueOf(stats.getSignedToday()));
                        placeholders.put("pending_claims",String.valueOf(stats.getPendingClaims()));
                        placeholders.put("failed_claims",String.valueOf(stats.getFailedClaims()));
                        send(sender,messages,"admin.status.database-header",placeholders);
                        send(sender,messages,"admin.status.database-line",placeholders);
                        send(sender,messages,"admin.status.stats-line",placeholders);
                    }
                });
            }
        });
    }

    public void sendTargetStatus(final CommandSender sender,final UUID targetId,final String targetName) {
        if (sender == null || targetId == null) {
            return;
        }
        final SigninSettings settings = plugin.getSigninSettings();
        final MessageBundle messages = plugin.getMessageBundle();
        CompletableFuture<SigninView> future = plugin.getDatabaseExecutor().submit(
                new Callable<SigninView>() {
                    @Override
                    public SigninView call() throws Exception {
                        SigninData data = plugin.getRepository().loadPlayerData(targetId,targetName);
                        return SigninProgress.evaluate(data,Instant.now(),settings);
                    }
                });
        future.whenComplete(new BiConsumer<SigninView,Throwable>() {
            @Override
            public void accept(final SigninView view,final Throwable throwable) {
                plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (throwable != null) {
                            handleError(sender,"读取玩家签到状态失败：" + targetName,throwable);
                            return;
                        }
                        String player = view.getStatus().getPlayerName();
                        if (player == null || player.trim().isEmpty()) {
                            player = targetName;
                        }
                        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                        placeholders.put("player",player);
                        placeholders.put("streak",String.valueOf(view.getStatus().getStreakDays()));
                        placeholders.put("total",String.valueOf(view.getStatus().getTotalDays()));
                        placeholders.put("today_status",messages.get(view.getStatus().isSignedToday()
                                ? "admin.status.today-signed" : "admin.status.today-unsigned",
                                Collections.<String,Object>emptyMap()));
                        placeholders.put("last_date",view.getStatus().getLastSigninDate() == null
                                ? messages.get("admin.status.never-signed",Collections.<String,Object>emptyMap())
                                : view.getStatus().getLastSigninDate().toString());
                        placeholders.put("cycle",String.valueOf(view.getCurrentCycle()));
                        placeholders.put("pending_claims",String.valueOf(view.getPendingClaims()));
                        placeholders.put("failed_claims",String.valueOf(view.getFailedClaims()));
                        send(sender,messages,"admin.status.player-header",placeholders);
                        send(sender,messages,"admin.status.player-line",placeholders);
                        send(sender,messages,"admin.status.claim-line",placeholders);
                    }
                });
            }
        });
    }

    private void handleError(CommandSender sender,String logMessage,Throwable throwable) {
        if (AsyncUtil.isRejected(throwable)) {
            send(sender,plugin.getMessageBundle(),"general.database-busy",Collections.<String,Object>emptyMap());
            return;
        }
        plugin.getRuntimeBridge().error(logMessage,AsyncUtil.unwrap(throwable));
        send(sender,plugin.getMessageBundle(),"general.database-error",Collections.<String,Object>emptyMap());
    }

    private void send(CommandSender sender,MessageBundle messages,String key,Map<String,Object> placeholders) {
        sender.sendMessage(messages.getPrefix(plugin.getRuntimeBridge()) + messages.get(key,placeholders));
    }
}