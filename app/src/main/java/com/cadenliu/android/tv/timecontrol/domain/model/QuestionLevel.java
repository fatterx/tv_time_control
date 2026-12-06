// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.model;

public enum QuestionLevel {
    GRADE_1(1, 1), GRADE_2(2, 2), GRADE_3(3, 3),
    GRADE_4(4, 4), GRADE_5(5, 5), GRADE_6(6, 6),
    GRADES_1_2(1, 2), GRADES_3_4(3, 4), GRADES_5_6(5, 6),
    ARITHMETIC(0, 0);

    private static final QuestionLevel[] SCHOOL_GRADES = {
            GRADE_1, GRADE_2, GRADE_3, GRADE_4, GRADE_5, GRADE_6
    };
    public static final int GRADE_COUNT = SCHOOL_GRADES.length;

    private final int firstGrade;
    private final int lastGrade;

    QuestionLevel(int firstGrade, int lastGrade) {
        this.firstGrade = firstGrade;
        this.lastGrade = lastGrade;
    }

    public static QuestionLevel forGrade(int grade) {
        return SCHOOL_GRADES[grade - 1];
    }

    public int firstGrade() {
        return firstGrade;
    }

    public int lastGrade() {
        return lastGrade;
    }
}
