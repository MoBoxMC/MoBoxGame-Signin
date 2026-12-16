package org.moboxmc.MoBoxGame.Signin.Service;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 签到数据库线程命名工厂。
 */
public final class SigninThreadFactory implements ThreadFactory {
    private final String prefix;
    private final AtomicInteger counter = new AtomicInteger(1);

    public SigninThreadFactory(String prefix) {
        this.prefix = prefix == null ? "MoBoxGame-Signin" : prefix;
    }

    @Override
    public Thread newThread(Runnable runnable) {
        Thread thread = new Thread(runnable,prefix + "-" + counter.getAndIncrement());
        thread.setDaemon(true);
        return thread;
    }
}
