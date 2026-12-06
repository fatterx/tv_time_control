// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.usecase;

import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSettings;
import com.cadenliu.android.tv.timecontrol.domain.repository.QuestionRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class QuizUseCase {
    private final QuestionRepository questions;
    private final Random random = new Random();

    public QuizUseCase(QuestionRepository questions) {
        this.questions = questions;
    }

    public QuizRound start(WatchSettings settings, String previousPrompt) {
        boolean practice = settings.practice();
        return new QuizRound(draw(settings, practice, previousPrompt), practice ? 10 : 1, practice);
    }

    /** Returns the updated round, or null when the viewer has completed it. */
    public QuizRound answer(QuizRound round, boolean correct, WatchSettings settings) {
        if (!correct) {
            return new QuizRound(round.question(), round.remaining() + 1, round.practice());
        }
        if (round.remaining() == 1) {
            return null;
        }
        Question next = draw(settings, round.practice(), round.question().prompt());
        return new QuizRound(next, round.remaining() - 1, round.practice());
    }

    private Question draw(WatchSettings settings, boolean practice, String previousPrompt) {
        return practice ? nextArithmetic(previousPrompt) : next(settings.subjects(), settings.grade(), previousPrompt);
    }

    private Question next(int subjectMask, int grade, String previousPrompt) {
        List<Subject> subjects = new ArrayList<>();
        for (Subject subject : Subject.values()) {
            if ((subjectMask & subject.flag()) != 0) {
                subjects.add(subject);
            }
        }
        Subject subject = subjects.get(random.nextInt(subjects.size()));
        List<Question> pool = questions.questions(subject, grade);
        Question question;
        do {
            question = pool.get(random.nextInt(pool.size()));
        } while (question.prompt().equals(previousPrompt));

        return shuffle(question);
    }

    private Question nextArithmetic(String previousPrompt) {
        String prompt;
        int answer;
        do {
            boolean addition = random.nextBoolean();
            int left = 1 + random.nextInt(addition ? 19 : 20);
            int right = 1 + random.nextInt(addition ? 20 - left : left);
            prompt = left + (addition ? " ＋ " : " − ") + right + " = ?";
            answer = addition ? left + right : left - right;
        } while (prompt.equals(previousPrompt));

        List<String> options = new ArrayList<>(4);
        int start = Math.max(0, Math.min(17, answer - random.nextInt(4)));
        for (int value = start; value < start + 4; value++) {
            options.add(Integer.toString(value));
        }
        return shuffle(new Question(Subject.MATH, QuestionLevel.ARITHMETIC, prompt, options, answer - start));
    }

    private Question shuffle(Question question) {
        List<String> shuffled = new ArrayList<>(question.options());
        Collections.shuffle(shuffled, random);
        String correct = question.options().get(question.correct());
        return new Question(question.subject(), question.level(), question.prompt(), shuffled, shuffled.indexOf(correct));
    }
}
