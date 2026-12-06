// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.data.local;

import android.content.res.Resources;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class QuestionCodec {
    // Keep this mapping in the same order as the original serialized labels.
    private static final QuestionLevel[] LEGACY_LEVELS = {
            QuestionLevel.GRADE_1, QuestionLevel.GRADE_2, QuestionLevel.GRADE_3,
            QuestionLevel.GRADE_4, QuestionLevel.GRADE_5, QuestionLevel.GRADE_6,
            QuestionLevel.GRADES_1_2, QuestionLevel.GRADES_3_4, QuestionLevel.GRADES_5_6,
            QuestionLevel.ARITHMETIC
    };

    private final String[] legacyLabels;

    QuestionCodec(Resources resources) {
        legacyLabels = resources.getStringArray(R.array.legacy_question_level_labels);
    }

    static String encode(Question question) {
        try {
            return new JSONObject()
                    .put("subject", question.subject().name())
                    .put("level", question.level().name())
                    .put("prompt", question.prompt())
                    .put("options", new JSONArray(question.options()))
                    .put("correct", question.correct())
                    .toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    Question decode(String encoded) {
        if (encoded == null) {
            return null;
        }
        try {
            JSONObject json = new JSONObject(encoded);
            JSONArray choices = json.getJSONArray("options");
            if (choices.length() != 4) {
                return null;
            }
            List<String> options = new ArrayList<>(4);
            for (int i = 0; i < choices.length(); i++) {
                options.add(choices.getString(i));
            }
            QuestionLevel level = decodeLevel(json);
            int correct = json.getInt("correct");
            if (level == null || correct < 0 || correct >= options.size()) {
                return null;
            }
            String subject = json.getString("subject");
            return new Question("CHINESE".equals(subject) ? Subject.LANGUAGE_ARTS : Subject.valueOf(subject), level,
                    json.getString("prompt"), options, correct);
        } catch (JSONException | IllegalArgumentException e) {
            return null;
        }
    }

    private QuestionLevel decodeLevel(JSONObject json) throws JSONException {
        if (json.has("level")) {
            return QuestionLevel.valueOf(json.getString("level"));
        }
        String label = json.optString("grade_label");
        for (int i = 0; i < legacyLabels.length; i++) {
            if (legacyLabels[i].equals(label)) {
                return LEGACY_LEVELS[i];
            }
        }
        return switch (json.optInt("grade", -1)) {
            case 0 -> QuestionLevel.GRADES_1_2;
            case 1 -> QuestionLevel.GRADES_3_4;
            case 2 -> QuestionLevel.GRADES_5_6;
            default -> null;
        };
    }
}
