// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.model;

public enum Subject {
    MATH, ENGLISH, LANGUAGE_ARTS;

    public static final int ALL = (1 << values().length) - 1;

    public int flag() {
        return 1 << ordinal();
    }
}
