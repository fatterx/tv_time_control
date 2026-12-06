// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.platform.concurrent;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class AppWork {
    public interface Result<T> {
        void accept(T value);
    }

    private static final Executor DISK = Executors.newSingleThreadExecutor();
    private static final Executor SYSTEM = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppWork() {}

    public static <T> void disk(Callable<T> task, Result<T> result) {
        submit(DISK, task, result);
    }

    public static <T> void system(Callable<T> task, Result<T> result) {
        submit(SYSTEM, task, result);
    }

    private static <T> void submit(Executor executor, Callable<T> task, Result<T> result) {
        executor.execute(() -> {
            T value;
            try {
                value = task.call();
            } catch (Exception e) {
                Log.e("TvAppWork", "Background operation failed", e);
                value = null;
            }
            if (result != null) {
                T completed = value;
                MAIN.post(() -> result.accept(completed));
            }
        });
    }
}
