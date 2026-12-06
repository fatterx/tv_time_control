// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.presentation.shared;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

public final class TvUi {
    public static final int BACKGROUND = Color.rgb(16, 25, 34);
    public static final int TEXT = Color.rgb(244, 248, 247);
    public static final int MUTED = Color.rgb(176, 192, 203);
    public static final int ACCENT = Color.rgb(173, 244, 210);
    public static final int WARNING = Color.rgb(255, 190, 155);

    private static final int PANEL = Color.rgb(25, 39, 51);
    private static final int CONTROL = Color.rgb(36, 54, 68);
    private static final int FOCUSED = Color.rgb(48, 75, 80);
    private static final int SELECTED = Color.rgb(53, 88, 80);
    private static final int BORDER = Color.rgb(65, 87, 99);

    private TvUi() {}

    public static void enterImmersiveMode(View view) {
        if (Build.VERSION.SDK_INT < 30) {
            enterLegacyImmersiveMode(view);
        } else if (view.isAttachedToWindow()) {
            hideSystemBars(view);
        } else {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View attached) {
                    attached.removeOnAttachStateChangeListener(this);
                    hideSystemBars(attached);
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View detached) {}
            });
        }
    }

    @RequiresApi(30)
    private static void hideSystemBars(View view) {
        WindowInsetsController controller = view.getWindowInsetsController();
        if (controller != null) {
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.systemBars());
        }
    }

    // API 19–29 use view flags to control immersive mode.
    @SuppressWarnings("deprecation")
    private static void enterLegacyImmersiveMode(View view) {
        view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static boolean compact(Context context) {
        return context.getResources().getConfiguration().screenHeightDp < 490;
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        return layout;
    }

    public static TextView label(Context context, CharSequence text, int size, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(context, 3), 1f);
        return view;
    }

    public static TextView heading(Context context, CharSequence text, int size, int color) {
        TextView view = label(context, text, size, color);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    public static Button button(Context context, CharSequence text, boolean primary) {
        Button button = new Button(context);
        button.setId(View.generateViewId());
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(18);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setIncludeFontPadding(false);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 5));
        if (Build.VERSION.SDK_INT >= 21) {
            button.setStateListAnimator(null);
            button.setBackgroundTintList(null);
        }
        button.setBackground(buttonBackground(context, primary));
        button.setTextColor(new ColorStateList(
                new int[][] { { -android.R.attr.state_enabled }, {} },
                new int[] { MUTED, primary ? BACKGROUND : TEXT }));
        button.setFocusable(true);
        return button;
    }

    public static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(parent.getContext(), top);
        parent.addView(child, params);
    }

    public static void addControl(LinearLayout parent, View child, int height, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(parent.getContext(), height));
        params.topMargin = dp(parent.getContext(), top);
        parent.addView(child, params);
    }

    public static void addWeighted(LinearLayout row, View child, int height, int left) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                height < 0 ? height : dp(row.getContext(), height), 1);
        params.leftMargin = dp(row.getContext(), left);
        row.addView(child, params);
    }

    public static void panel(View view, int padding) {
        Context context = view.getContext();
        view.setBackground(shape(context, PANEL, BORDER, 1, 18));
        int inset = dp(context, padding);
        view.setPadding(inset, inset, inset, inset);
    }

    private static StateListDrawable buttonBackground(Context context, boolean primary) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {-android.R.attr.state_enabled}, shape(context, PANEL, BORDER, 1, 12));
        states.addState(new int[] {android.R.attr.state_focused, android.R.attr.state_selected},
                shape(context, SELECTED, ACCENT, 3, 12));
        states.addState(new int[] {android.R.attr.state_focused},
                shape(context, primary ? Color.rgb(213, 255, 232) : FOCUSED, ACCENT, 3, 12));
        states.addState(new int[] {android.R.attr.state_selected},
                shape(context, SELECTED, ACCENT, 1, 12));
        states.addState(new int[] {}, shape(context, primary ? ACCENT : CONTROL, BORDER, primary ? 0 : 1, 12));
        return states;
    }

    private static GradientDrawable shape(Context context, int color, int stroke, int width, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        if (width > 0) {
            drawable.setStroke(dp(context, width), stroke);
        }
        return drawable;
    }
}
