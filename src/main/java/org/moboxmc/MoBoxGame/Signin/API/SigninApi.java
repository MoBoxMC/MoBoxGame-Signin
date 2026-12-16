package org.moboxmc.MoBoxGame.Signin.API;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * MoBoxGame-Signin 对外服务接口。
 *
 * 通过 Bukkit ServicesManager 获取：
 * SigninApi api = Bukkit.getServicesManager().load(SigninApi.class);
 * 所有查询和重置都在插件串行数据库线程执行，回调不保证位于主线程；
 * 在回调中操作 Bukkit 玩家、世界或背包前，请自行切回主线程。
 */
public interface SigninApi {
    String API_VERSION = "1.0";

    String getApiVersion();

    boolean isReady();

    /**
     * 查询玩家签到状态快照；从未签到的玩家返回零值状态，不创建数据库记录。
     */
    CompletableFuture<SigninStatus> getStatus(UUID playerId);

    /**
     * 查询玩家当前连续签到天数。
     */
    CompletableFuture<Integer> getStreakDays(UUID playerId);

    /**
     * 查询玩家按当前时区与重置点是否已在今天签到。
     */
    CompletableFuture<Boolean> hasSignedToday(UUID playerId);

    /**
     * 手动重置玩家的签到主记录和全部领取记录。
     *
     * @return 至少删除一条记录时为 true
     */
    CompletableFuture<Boolean> resetPlayer(UUID playerId);
}
