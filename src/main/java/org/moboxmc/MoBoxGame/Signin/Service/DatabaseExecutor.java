package org.moboxmc.MoBoxGame.Signin.Service;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 单线程串行 SQLite 执行器。
 *
 * 所有读写都排队到同一个工作线程，既避免 SQLite 多连接写锁竞争，
 * 又保证 Bukkit 主线程不会等待数据库 I/O。
 */
public final class DatabaseExecutor {
    private final ThreadPoolExecutor executor;

    public DatabaseExecutor(int queueCapacity,String threadName) {
        int capacity = Math.max(1,queueCapacity);
        this.executor = new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<Runnable>(capacity),new SigninThreadFactory(threadName),
                new ThreadPoolExecutor.AbortPolicy());
    }

    public <T> CompletableFuture<T> submit(final Callable<T> task) {
        final CompletableFuture<T> future = new CompletableFuture<T>();
        if (task == null) {
            future.completeExceptionally(new IllegalArgumentException("数据库任务不能为空"));
            return future;
        }
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        future.complete(task.call());
                    } catch (Exception e) {
                        future.completeExceptionally(e);
                    }
                }
            });
        } catch (RejectedExecutionException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    public boolean shutdown(long timeoutMillis) {
        executor.shutdown();
        boolean terminated = false;
        try {
            terminated = executor.awaitTermination(Math.max(1L,timeoutMillis),TimeUnit.MILLISECONDS);
            if (!terminated) {
                executor.shutdownNow();
                executor.awaitTermination(1000L,TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        return terminated;
    }

    public boolean isShutdown() {
        return executor.isShutdown();
    }

    public int getQueuedTaskCount() {
        return executor.getQueue().size();
    }
}
