package org.moboxmc.MoBoxGame.Signin.Service;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.MoBoxGameSignin;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimStatusUpdate;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimTransactionResult;
import org.moboxmc.MoBoxGame.Signin.Model.SigninTime;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;

/**
 * 玩家签到领取流程：先事务提交 SQLite，再在主线程发放奖励。
 *
 * 同一玩家的并发点击由内存集合与 SQLite 唯一约束双重拦截；数据库一旦提交，
 * 即使发放异常也不会自动重新发奖，优先保证不重复发放。
 */
public final class ClaimService {
    private final MoBoxGameSignin plugin;
    private final SigninRepository repository;
    private final DatabaseExecutor executor;
    private final RewardDeliveryService deliveryService;
    private final Set<UUID> inFlight = Collections.newSetFromMap(new ConcurrentHashMap<UUID,Boolean>());

    public ClaimService(MoBoxGameSignin plugin,SigninRepository repository,DatabaseExecutor executor,
                        RewardDeliveryService deliveryService) {
        if (plugin == null || repository == null || executor == null || deliveryService == null) {
            throw new IllegalArgumentException("签到领取服务依赖不能为空");
        }
        this.plugin = plugin;
        this.repository = repository;
        this.executor = executor;
        this.deliveryService = deliveryService;
    }

    public void claim(final Player player) {
        if (player == null) {
            return;
        }
        final UUID playerId = player.getUniqueId();
        if (!inFlight.add(playerId)) {
            plugin.send(player,"player.claim-busy",Collections.<String,Object>emptyMap());
            return;
        }
        final String playerName = player.getName();
        final SigninSettings settings = plugin.getSigninSettings();
        final MessageBundle messages = plugin.getMessageBundle();
        CompletableFuture<ClaimTransactionResult> future = executor.submit(new Callable<ClaimTransactionResult>() {
            @Override
            public ClaimTransactionResult call() throws Exception {
                return repository.claim(playerId,playerName,Instant.now(),settings.getTimeZone(),
                        settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            }
        });
        future.whenComplete(new BiConsumer<ClaimTransactionResult,Throwable>() {
            @Override
            public void accept(final ClaimTransactionResult result,final Throwable throwable) {
                boolean scheduled = plugin.runSync(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            finish(playerId,result,throwable,settings,messages);
                        } finally {
                            inFlight.remove(playerId);
                        }
                    }
                });
                if (!scheduled) {
                    inFlight.remove(playerId);
                    if (throwable != null) {
                        plugin.getRuntimeBridge().error("签到完成回调无法调度到主线程：player=" + playerName,
                                unwrap(throwable));
                    }
                }
            }
        });
    }

    private void finish(UUID playerId,ClaimTransactionResult result,Throwable throwable,
                        SigninSettings settings,MessageBundle messages) {
        if (throwable != null) {
            Throwable cause = unwrap(throwable);
            if (cause instanceof RejectedExecutionException) {
                plugin.sendPlayer(playerId,"general.database-busy",Collections.<String,Object>emptyMap());
            } else {
                plugin.getRuntimeBridge().error("提交签到事务失败：player=" + playerId,cause);
                plugin.sendPlayer(playerId,"general.database-error",Collections.<String,Object>emptyMap());
            }
            return;
        }
        if (result == null || result.getRecord() == null) {
            plugin.getRuntimeBridge().error("签到事务返回空结果：player=" + playerId);
            plugin.sendPlayer(playerId,"general.internal-error",Collections.<String,Object>emptyMap());
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        SigninRecord record = result.getRecord();
        if (result.isAlreadySigned()) {
            if (player != null) {
                Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
                placeholders.put("player",record.getPlayerName());
                placeholders.put("streak",String.valueOf(record.getStreakDays()));
                placeholders.put("total",String.valueOf(record.getTotalDays()));
                send(player,messages,"player.already-signed",placeholders);
                plugin.refreshOpenMenu(player);
            }
            return;
        }
        if (player == null) {
            markOfflineDeliveryFailed(playerId,record,result.getGrants(),settings);
            plugin.getRuntimeBridge().warn("玩家在签到事务提交后离线，本次奖励标记为发放异常：player="
                    + record.getPlayerName() + " uuid=" + playerId);
            return;
        }

        Map<String,Object> summary = new LinkedHashMap<String,Object>();
        summary.put("player",player.getName());
        summary.put("streak",String.valueOf(record.getStreakDays()));
        summary.put("total",String.valueOf(record.getTotalDays()));
        summary.put("date",record.getLastSigninDate() == null ? "" : record.getLastSigninDate().toString());
        send(player,messages,"player.claim-success",summary);

        List<ClaimGrant> grants = result.getGrants();
        List<ClaimStatusUpdate> updates = new ArrayList<ClaimStatusUpdate>();
        boolean allDelivered = true;
        for (int i = 0; i < grants.size(); i++) {
            ClaimGrant grant = grants.get(i);
            boolean delivered = deliveryService.deliver(player,record,grant,settings,messages);
            updates.add(new ClaimStatusUpdate(grant,delivered
                    ? SigninRepository.STATUS_GRANTED : SigninRepository.STATUS_DELIVERY_FAILED));
            if (!delivered) {
                allDelivered = false;
                continue;
            }
            Map<String,Object> rewardPlaceholders = deliveryService.createPlaceholders(
                    player,record,grant,settings,messages);
            RewardDefinition reward = grant.getReward();
            if (reward.getMessage() != null && !reward.getMessage().trim().isEmpty()) {
                sendRaw(player,messages,reward.getMessage(),rewardPlaceholders);
            } else {
                send(player,messages,rewardMessageKey(grant),rewardPlaceholders);
            }
        }
        if (!allDelivered) {
            send(player,messages,"player.claim-delivery-warning",Collections.<String,Object>emptyMap());
        }
        submitStatusUpdates(playerId,updates);
        plugin.refreshOpenMenu(player);
    }

    private void markOfflineDeliveryFailed(UUID playerId,SigninRecord record,List<ClaimGrant> grants,
                                           SigninSettings settings) {
        List<ClaimStatusUpdate> updates = new ArrayList<ClaimStatusUpdate>();
        for (int i = 0; i < grants.size(); i++) {
            updates.add(new ClaimStatusUpdate(grants.get(i),SigninRepository.STATUS_DELIVERY_FAILED));
        }
        submitStatusUpdates(playerId,updates);
    }

    private void submitStatusUpdates(final UUID playerId,final List<ClaimStatusUpdate> updates) {
        if (updates.isEmpty()) {
            return;
        }
        final long updatedAt = System.currentTimeMillis();
        CompletableFuture<Integer> future = executor.submit(new Callable<Integer>() {
            @Override
            public Integer call() throws Exception {
                return Integer.valueOf(repository.updateClaimStatuses(playerId,updates,updatedAt));
            }
        });
        future.whenComplete(new BiConsumer<Integer,Throwable>() {
            @Override
            public void accept(Integer count,Throwable throwable) {
                if (throwable != null) {
                    plugin.getRuntimeBridge().error("更新签到领取状态失败：player=" + playerId,unwrap(throwable));
                }
            }
        });
    }

    private static String rewardMessageKey(ClaimGrant grant) {
        if (ClaimGrant.TYPE_BASE.equals(grant.getClaimType())) {
            return "reward.daily";
        }
        if (ClaimGrant.TYPE_CYCLE.equals(grant.getClaimType())) {
            return "reward.streak";
        }
        return "reward.milestone";
    }

    private void send(Player player,MessageBundle messages,String key,Map<String,Object> placeholders) {
        player.sendMessage(messages.getPrefix(plugin.getRuntimeBridge()) + messages.get(key,placeholders));
    }

    private void sendRaw(Player player,MessageBundle messages,String template,Map<String,Object> placeholders) {
        player.sendMessage(messages.getPrefix(plugin.getRuntimeBridge()) + messages.formatRaw(template,placeholders));
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable cause = throwable;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
