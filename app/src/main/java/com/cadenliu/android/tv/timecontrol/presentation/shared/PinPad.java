// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.presentation.shared;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.repository.WatchRepository;

// Created in Java with callbacks for the active PIN operation.
@SuppressLint("ViewConstructor")
public final class PinPad extends FrameLayout {
    public interface OnEntered {
        void submit(String pin, Completion completion);
    }

    public interface Completion {
        void finish(String message, Runnable next);
    }

    private final StringBuilder entry = new StringBuilder(4);
    private final TextView dots;
    private final TextView feedback;
    private final Button firstKey;
    private final OnEntered onEntered;
    private final Runnable onBack;
    private boolean submitting;

    public PinPad(Context context, String title, String details, OnEntered onEntered, Runnable onBack) {
        super(context);
        this.onEntered = onEntered;
        this.onBack = onBack;
        setBackgroundColor(TvUi.BACKGROUND);
        boolean compact = TvUi.compact(context);
        int keyHeight = compact ? 38 : 48;

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        FrameLayout centered = new FrameLayout(context);
        scroll.addView(centered, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout content = TvUi.column(context);
        TvUi.panel(content, compact ? 13 : 22);
        centered.addView(content, new LayoutParams(TvUi.dp(context, 350), LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        TvUi.add(content, TvUi.heading(context, title, compact ? 24 : 29, TvUi.TEXT), 0);
        TvUi.add(content, TvUi.label(context, details, 15, TvUi.MUTED), 7);

        dots = TvUi.heading(context, "", 23, TvUi.ACCENT);
        dots.setGravity(Gravity.CENTER);
        updateDots();
        TvUi.add(content, dots, compact ? 10 : 16);

        feedback = TvUi.label(context, " ", 14, TvUi.WARNING);
        feedback.setGravity(Gravity.CENTER);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TvUi.add(content, feedback, 5);

        firstKey = TvUi.button(context, "1", false);
        for (int line = 0; line < 4; line++) {
            LinearLayout row = TvUi.row(context);
            TvUi.add(content, row, line == 0 ? 8 : 5);
            for (int column = 0; column < 3; column++) {
                int number = line * 3 + column + 1;
                if (number == 10) {
                    Button back = TvUi.button(context, context.getString(R.string.back), false);
                    back.setOnClickListener(view -> this.onBack.run());
                    TvUi.addWeighted(row, back, keyHeight, 0);
                } else if (number == 12) {
                    Button erase = TvUi.button(context, context.getString(R.string.pin_delete), false);
                    erase.setOnClickListener(view -> delete());
                    TvUi.addWeighted(row, erase, keyHeight, 5);
                } else {
                    int digit = number == 11 ? 0 : number;
                    Button key = digit == 1 ? firstKey : TvUi.button(context, Integer.toString(digit), false);
                    key.setOnClickListener(view -> append(digit));
                    TvUi.addWeighted(row, key, keyHeight, column == 0 ? 0 : 5);
                }
            }
        }
    }

    public static PinPad authenticate(
            Context context, WatchRepository store, String title, Runnable success, Runnable back) {
        return new PinPad(context, title, context.getString(R.string.enter_pin),
                (pin, completion) -> store.verifyPin(pin, verified -> {
                    if (Boolean.TRUE.equals(verified)) {
                        completion.finish(null, success);
                    } else {
                        int wait = store.pinWaitSeconds();
                        String message = verified == null ? context.getString(R.string.pin_verify_failed)
                                : wait > 0 ? context.getString(R.string.pin_retry_after, wait) : context.getString(R.string.pin_incorrect);
                        completion.finish(message, null);
                    }
                }), back);
    }

    public void focusKey() {
        firstKey.requestFocus();
    }

    public boolean handleKey(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            append(keyCode - KeyEvent.KEYCODE_0);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            delete();
            return true;
        }
        return false;
    }

    private void append(int digit) {
        if (submitting) {
            return;
        }
        entry.append(digit);
        updateDots();
        feedback.setText(" ");
        if (entry.length() == 4) {
            String pin = entry.toString();
            entry.setLength(0);
            updateDots();
            submitting = true;
            feedback.setText(R.string.pin_processing);
            onEntered.submit(pin, (message, next) -> {
                if (!isAttachedToWindow()) {
                    return;
                }
                submitting = false;
                feedback.setText(message == null ? " " : message);
                if (next != null) {
                    next.run();
                }
            });
        }
    }

    // StringBuilder.isEmpty() is unavailable on Android 4.4.
    @SuppressWarnings("SizeReplaceableByIsEmpty")
    private void delete() {
        if (entry.length() > 0) {
            entry.deleteCharAt(entry.length() - 1);
            updateDots();
        }
    }

    private void updateDots() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                text.append("   ");
            }
            text.append(i < entry.length() ? '●' : '○');
        }
        dots.setText(text);
        dots.setContentDescription(getContext().getString(R.string.pin_digits_entered, entry.length()));
    }
}
