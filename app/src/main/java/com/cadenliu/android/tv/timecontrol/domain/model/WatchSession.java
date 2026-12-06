// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.model;

public final class WatchSession {
    private long elapsed;
    private long countingFrom = -1;

    public WatchSession(long elapsed) {
        this.elapsed = elapsed;
    }

    public boolean update(long now, boolean shouldCount, long limit) {
        boolean wasCounting = countingFrom >= 0;
        if (wasCounting) {
            elapsed += now - countingFrom;
        }
        boolean limitReached = (wasCounting || shouldCount) && elapsed >= limit;
        countingFrom = shouldCount && !limitReached ? now : -1;
        return limitReached;
    }

    public boolean isCounting() {
        return countingFrom >= 0;
    }

    public long elapsed() {
        return elapsed;
    }
}
