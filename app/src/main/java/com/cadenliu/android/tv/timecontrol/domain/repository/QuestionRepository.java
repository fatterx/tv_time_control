// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.repository;

import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;

import java.util.List;

public interface QuestionRepository {
    /** Returns the preloaded question pool for a grade from 1 to 6. */
    List<Question> questions(Subject subject, int grade);
}
