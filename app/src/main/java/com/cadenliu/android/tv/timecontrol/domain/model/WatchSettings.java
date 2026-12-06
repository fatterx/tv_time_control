// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public record WatchSettings(int minutes, int subjects, int grade, Set<String> apps, boolean practice) {
    // List.of() is unavailable on Android 4.4.
    @SuppressWarnings("Java9CollectionFactory")
    public static final List<Integer> DURATIONS = Collections.unmodifiableList(
            Arrays.asList(1, 5, 10, 15, 20, 30, 45, 60));
    public long limitMillis() {
        return minutes * 60_000L;
    }
}
