package org.moboxmc.MoBoxGame.Signin.Service;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Util.AsyncUtil;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BiConsumer;

/**
 * 先匹配在线玩家，再查询 SQLite 最近用户名，最后回退到离线玩家缓存。
 */
public final class TargetResolver {
    public interface Callback {
        void onFound(UUID playerId,String playerName,boolean online);

        void onNotFound(String input);

        void onError(Throwable throwable);
    }

    private TargetResolver() {
    }

    public static void resolve(MoBoxGameSignin plugin,final String rawName,final Callback callback) {
        if (plugin == null || callback == null) {
            throw new IllegalArgumentException("玩家解析参数不能为空");
        }
        final String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            callback.onNotFound(name);
            return;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            callback.onFound(online.getUniqueId(),online.getName(),true);
            return;
        }

        OfflinePlayer offlinePlayer = null;
        boolean playedBefore = false;
        String offlineName = name;
        try {
            offlinePlayer = Bukkit.getOfflinePlayer(name);
            if (offlinePlayer != null) {
                playedBefore = offlinePlayer.hasPlayedBefore();
                if (offlinePlayer.getName() != null && !offlinePlayer.getName().trim().isEmpty()) {
                    offlineName = offlinePlayer.getName();
                }
            }
        } catch (RuntimeException e) {
            plugin.getRuntimeBridge().warn("读取离线玩家缓存失败：" + name);
        }
        final UUID offlineId = offlinePlayer == null ? null : offlinePlayer.getUniqueId();
        final boolean offlinePlayed = playedBefore;
        final String resolvedOfflineName = offlineName;

        CompletableFuture<SigninRecord> future = plugin.getDatabaseExecutor().submit(new Callable<SigninRecord>() {
            @Override
            public SigninRecord call() throws Exception {
                return plugin.getRepository().findRecordByName(name);
            }
        });
        future.whenComplete(new BiConsumer<SigninRecord,Throwable>() {
            @Override
            public void accept(final SigninRecord record,final Throwable throwable) {
                boolean scheduled = plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        if (throwable != null) {
                            callback.onError(AsyncUtil.unwrap(throwable));
                            return;
                        }
                        if (record != null) {
                            callback.onFound(record.getPlayerId(),record.getPlayerName(),false);
                            return;
                        }
                        if (offlinePlayed && offlineId != null) {
                            callback.onFound(offlineId,resolvedOfflineName,false);
                            return;
                        }
                        callback.onNotFound(name);
                    }
                });
                if (!scheduled) {
                    Throwable cause = throwable == null ? null : AsyncUtil.unwrap(throwable);
                    if (cause != null) {
                        plugin.getRuntimeBridge().error("玩家解析回调无法调度到主线程：" + name,cause);
                    }
                }
            }
        });
    }
}
