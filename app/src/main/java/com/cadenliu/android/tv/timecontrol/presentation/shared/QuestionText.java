// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.presentation.shared;

import android.content.Context;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;

public final class QuestionText {
    private QuestionText() {}

    public static String subject(Context context, Subject subject) {
        return context.getString(switch (subject) {
            case MATH -> R.string.subject_math;
            case ENGLISH -> R.string.subject_english;
            case LANGUAGE_ARTS -> R.string.subject_language_arts;
        });
    }

    public static String level(Context context, QuestionLevel level) {
        if (level == QuestionLevel.ARITHMETIC) {
            return context.getString(R.string.arithmetic_practice);
        }
        if (level.firstGrade() == level.lastGrade()) {
            return context.getString(R.string.school_grade, level.firstGrade());
        }
        return context.getString(R.string.school_grade_range, level.firstGrade(), level.lastGrade());
    }
}
