package org.moboxmc.MoBoxGame.Signin.Util;

import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;

/**
 * CompletableFuture 异常拆包工具。
 */
public final class AsyncUtil {
    private AsyncUtil() {
    }

    public static Throwable unwrap(Throwable throwable) {
        Throwable cause = throwable;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    public static boolean isRejected(Throwable throwable) {
        return unwrap(throwable) instanceof RejectedExecutionException;
    }
}
