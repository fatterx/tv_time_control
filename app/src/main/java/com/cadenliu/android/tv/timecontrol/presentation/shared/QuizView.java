// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.presentation.shared;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;

// Created in Java with the active quiz round and its answer callback.
@SuppressLint("ViewConstructor")
public final class QuizView extends FrameLayout {
    public interface AnswerListener {
        void answered(QuizView view, boolean correct);
    }

    private final Button firstAnswer;
    private final TextView progress;
    private final TextView feedback;
    private final boolean preview;

    public QuizView(Context context, QuizRound round, String message, AnswerListener onAnswer,
            String secondaryLabel, Runnable onSecondary, boolean preview) {
        super(context);
        this.preview = preview;
        Question question = round.question();
        setBackgroundColor(TvUi.BACKGROUND);
        boolean compact = TvUi.compact(context);
        int inset = TvUi.dp(context, compact ? 24 : 42);
        int verticalInset = TvUi.dp(context, compact ? 10 : 14);
        setPadding(inset, verticalInset, inset, verticalInset);

        int width = Math.min(context.getResources().getDisplayMetrics().widthPixels - inset * 2,
                TvUi.dp(context, 810));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        addView(scroll, new LayoutParams(width, LayoutParams.MATCH_PARENT, Gravity.CENTER));

        LinearLayout content = TvUi.column(context);
        content.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(content, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        String category = context.getString(R.string.quiz_category,
                QuestionText.subject(context, question.subject()), QuestionText.level(context, question.level()));
        TvUi.add(content, TvUi.heading(context, category, 16, TvUi.ACCENT), 0);
        progress = TvUi.heading(context, "", compact ? 29 : 35, TvUi.TEXT);
        updateProgress(round.remaining());
        TvUi.add(content, progress, 9);

        LinearLayout card = TvUi.column(context);
        TvUi.panel(card, compact ? 15 : 20);
        TvUi.add(content, card, compact ? 12 : 18);
        TvUi.add(card, TvUi.heading(context, question.prompt(), compact ? 23 : 27, TvUi.TEXT), 0);
        LinearLayout top = TvUi.row(context);
        LinearLayout bottom = TvUi.row(context);
        TvUi.add(card, top, compact ? 12 : 17);
        TvUi.add(card, bottom, 8);

        feedback = TvUi.label(context, message == null ? context.getString(R.string.choose_answer) : message,
                15, message == null ? TvUi.MUTED : TvUi.ACCENT);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        Button[] answers = new Button[4];
        for (int i = 0; i < answers.length; i++) {
            int choice = i;
            Button answer = TvUi.button(context, question.options().get(i), false);
            answer.setMaxLines(2);
            answer.setOnClickListener(view -> onAnswer.answered(this, choice == question.correct()));
            answers[i] = answer;
            TvUi.addWeighted(i < 2 ? top : bottom, answer, compact ? 47 : 62, i % 2 == 0 ? 0 : 10);
        }
        firstAnswer = answers[0];
        TvUi.add(card, feedback, compact ? 9 : 12);

        Button secondary = TvUi.button(context, secondaryLabel, false);
        secondary.setTextSize(15);
        secondary.setOnClickListener(view -> onSecondary.run());
        secondary.setMinimumWidth(TvUi.dp(context, 145));
        LinearLayout.LayoutParams secondaryParams = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, TvUi.dp(context, compact ? 40 : 44));
        secondaryParams.gravity = Gravity.END;
        secondaryParams.topMargin = TvUi.dp(context, 10);
        content.addView(secondary, secondaryParams);

        answers[0].setNextFocusUpId(answers[0].getId());
        answers[1].setNextFocusUpId(answers[1].getId());
        answers[0].setNextFocusRightId(answers[1].getId());
        answers[1].setNextFocusLeftId(answers[0].getId());
        answers[2].setNextFocusRightId(answers[3].getId());
        answers[3].setNextFocusLeftId(answers[2].getId());
        answers[0].setNextFocusDownId(answers[2].getId());
        answers[1].setNextFocusDownId(answers[3].getId());
        answers[2].setNextFocusUpId(answers[0].getId());
        answers[3].setNextFocusUpId(answers[1].getId());
        answers[2].setNextFocusDownId(secondary.getId());
        answers[3].setNextFocusDownId(secondary.getId());
        secondary.setNextFocusUpId(answers[3].getId());
        secondary.setNextFocusDownId(secondary.getId());
    }

    public void showWrongAnswer(long remaining) {
        updateProgress(remaining);
        feedback.setText(R.string.answer_incorrect);
        feedback.setTextColor(TvUi.WARNING);
    }

    private void updateProgress(long remaining) {
        int quantity = (int) Math.min(remaining, Integer.MAX_VALUE);
        String requiredAnswers = getResources().getQuantityString(R.plurals.quiz_progress, quantity, remaining);
        progress.setText(preview ? getContext().getString(R.string.quiz_preview_progress, requiredAnswers) : requiredAnswers);
    }

    public void focusAnswer() {
        firstAnswer.requestFocus();
    }
}
