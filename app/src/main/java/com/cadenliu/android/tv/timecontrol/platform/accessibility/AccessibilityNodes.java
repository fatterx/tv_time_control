// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.platform.accessibility;

import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;

final class AccessibilityNodes {
    private AccessibilityNodes() {}

    // API 19–20 expose supported actions as a bit mask.
    @SuppressWarnings("deprecation")
    static boolean supportsClick(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT >= 21) {
            return node.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
        }
        return (node.getActions() & AccessibilityNodeInfo.ACTION_CLICK) != 0;
    }

    // Node objects were pooled through API 32.
    @SuppressWarnings("deprecation")
    static void recycle(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT < 33) {
            node.recycle();
        }
    }
}
