// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.data.local;

import android.content.Context;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;
import com.cadenliu.android.tv.timecontrol.domain.repository.QuestionRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

public final class AssetQuestionRepository implements QuestionRepository {
    private static final int MIN_QUESTIONS_PER_GRADE_AND_SUBJECT = 200;

    private final EnumMap<Subject, List<List<Question>>> questions = new EnumMap<>(Subject.class);

    public AssetQuestionRepository(Context context, String region) {
        for (Subject subject : Subject.values()) {
            List<List<Question>> grades = new ArrayList<>(QuestionLevel.GRADE_COUNT);
            for (int i = 0; i < QuestionLevel.GRADE_COUNT; i++) {
                grades.add(new ArrayList<>());
            }
            questions.put(subject, grades);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("questions/" + region + ".tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] fields = line.split("\t", -1);
                if (fields.length != 7 || fields[2].isEmpty() || fields[3].isEmpty() || fields[4].isEmpty()
                        || fields[5].isEmpty() || fields[6].isEmpty()) {
                    throw new IOException(context.getString(R.string.question_bank_invalid_entry));
                }
                Subject subject = Subject.valueOf(fields[0]);
                int grade = Integer.parseInt(fields[1]);
                questionsFor(subject, grade - 1).add(new Question(subject, QuestionLevel.forGrade(grade),
                        fields[2], Arrays.asList(fields[3], fields[4], fields[5], fields[6]), 0));
            }
        } catch (IOException e) {
            throw new IllegalStateException(context.getString(R.string.question_bank_load_failed), e);
        }
        for (List<List<Question>> grades : questions.values()) {
            for (List<Question> pool : grades) {
                if (pool.size() < MIN_QUESTIONS_PER_GRADE_AND_SUBJECT) {
                    throw new IllegalStateException(context.getResources().getQuantityString(
                            R.plurals.question_bank_too_small, MIN_QUESTIONS_PER_GRADE_AND_SUBJECT,
                            MIN_QUESTIONS_PER_GRADE_AND_SUBJECT));
                }
            }
        }
    }

    @Override
    public List<Question> questions(Subject subject, int grade) {
        return Collections.unmodifiableList(questionsFor(subject, grade - 1));
    }

    private List<Question> questionsFor(Subject subject, int gradeIndex) {
        return Objects.requireNonNull(questions.get(subject)).get(gradeIndex);
    }
}
