// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.repository;

import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSettings;

import java.util.Set;

public interface WatchRepository {
    interface Result {
        /** A null value means the operation could not be performed. */
        void accept(Boolean value);
    }

    WatchSettings settings();

    /** Subscribes to settings changes and returns a callback that removes the subscription. */
    Runnable observeSettings(Runnable listener);

    void saveSettings(int minutes, int subjects, int grade, boolean practice, Result result);

    void saveApps(Set<String> apps, Result result);

    long elapsed();

    QuizRound round();

    String previousPrompt();

    void saveElapsed(long millis);

    void saveRound(long elapsed, QuizRound round, Result result);

    void unlock(Result result);

    boolean hasPin();

    void setPin(String pin, Result result);

    int pinWaitSeconds();

    void verifyPin(String pin, Result result);
}
