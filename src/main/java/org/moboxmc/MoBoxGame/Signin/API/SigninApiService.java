package org.moboxmc.MoBoxGame.Signin.API;

import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.Service.DatabaseExecutor;
import org.moboxmc.MoBoxGame.Signin.Service.SigninProgress;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * SigninApi 的异步 SQLite 实现。
 */
public final class SigninApiService implements SigninApi {
    private final SigninRepository repository;
    private final DatabaseExecutor executor;
    private final Supplier<SigninSettings> settingsSupplier;
    private volatile boolean ready;

    public SigninApiService(SigninRepository repository,DatabaseExecutor executor,
                            Supplier<SigninSettings> settingsSupplier) {
        if (repository == null || executor == null || settingsSupplier == null) {
            throw new IllegalArgumentException("签到 API 依赖不能为空");
        }
        this.repository = repository;
        this.executor = executor;
        this.settingsSupplier = settingsSupplier;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }

    @Override
    public String getApiVersion() {
        return API_VERSION;
    }

    @Override
    public boolean isReady() {
        return ready && !executor.isShutdown();
    }

    @Override
    public CompletableFuture<SigninStatus> getStatus(final UUID playerId) {
        if (playerId == null) {
            return failed(new IllegalArgumentException("玩家 UUID 不能为空"));
        }
        return executor.submit(new Callable<SigninStatus>() {
            @Override
            public SigninStatus call() throws Exception {
                SigninSettings settings = settingsSupplier.get();
                SigninData data = repository.loadPlayerData(playerId,"");
                SigninView view = SigninProgress.evaluate(data,Instant.now(),settings);
                return view.getStatus();
            }
        });
    }

    @Override
    public CompletableFuture<Integer> getStreakDays(final UUID playerId) {
        return getStatus(playerId).thenApply(new Function<SigninStatus,Integer>() {
            @Override
            public Integer apply(SigninStatus status) {
                return Integer.valueOf(status.getStreakDays());
            }
        });
    }

    @Override
    public CompletableFuture<Boolean> hasSignedToday(final UUID playerId) {
        return getStatus(playerId).thenApply(new Function<SigninStatus,Boolean>() {
            @Override
            public Boolean apply(SigninStatus status) {
                return Boolean.valueOf(status.isSignedToday());
            }
        });
    }

    @Override
    public CompletableFuture<Boolean> resetPlayer(final UUID playerId) {
        if (playerId == null) {
            return failed(new IllegalArgumentException("玩家 UUID 不能为空"));
        }
        return executor.submit(new Callable<Boolean>() {
            @Override
            public Boolean call() throws Exception {
                return Boolean.valueOf(repository.resetPlayer(playerId));
            }
        });
    }

    private static <T> CompletableFuture<T> failed(Exception exception) {
        CompletableFuture<T> future = new CompletableFuture<T>();
        future.completeExceptionally(exception);
        return future;
    }
}
