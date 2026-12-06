// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Base64;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.domain.model.Question;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSettings;
import com.cadenliu.android.tv.timecontrol.domain.repository.WatchRepository;
import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public final class PreferenceWatchRepository implements WatchRepository {
    private static final String KEY_MINUTES = "minutes";
    private static final String KEY_SUBJECTS = "subjects";
    private static final String KEY_GRADE = "school_grade";
    private static final String KEY_APPS = "apps";
    private static final String KEY_ARITHMETIC_PRACTICE = "arithmetic_practice";

    private static final String KEY_LEGACY_GRADE_BAND = "grade";
    private static final String KEY_ELAPSED = "elapsed";
    private static final String KEY_QUESTION = "question";
    private static final String KEY_REMAINING_CORRECT = "remaining_correct";
    private static final String KEY_ROUND_PRACTICE = "round_practice";
    private static final String KEY_PREVIOUS_PROMPT = "previous_prompt";
    private static final String KEY_PIN_SALT = "pin_salt";
    private static final String KEY_PIN_HASH = "pin_hash";
    private static final String KEY_PIN_FAILURES = "pin_failures";
    private static final String KEY_PIN_BLOCKED_UNTIL = "pin_blocked_until";
    private static final int PIN_ITERATIONS = 65_536;
    private static final int PIN_WAIT_SECONDS = 30;

    private final Context context;
    private final SharedPreferences prefs;
    private final QuestionCodec questionCodec;

    public PreferenceWatchRepository(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("tvcontroller", Context.MODE_PRIVATE);
        questionCodec = new QuestionCodec(this.context.getResources());
        prefs.getAll();
    }

    @Override
    public WatchSettings settings() {
        int grade = prefs.getInt(KEY_GRADE, 0);
        if (grade < 1 || grade > QuestionLevel.GRADE_COUNT) {
            int band = prefs.getInt(KEY_LEGACY_GRADE_BAND, 0);
            grade = 2 * Math.max(0, Math.min(2, band)) + 1;
        }
        int subjects = prefs.getInt(KEY_SUBJECTS, Subject.ALL) & Subject.ALL;
        return new WatchSettings(prefs.getInt(KEY_MINUTES, 10), subjects == 0 ? Subject.ALL : subjects,
                grade, new HashSet<>(prefs.getStringSet(KEY_APPS, Collections.emptySet())),
                prefs.getBoolean(KEY_ARITHMETIC_PRACTICE, false));
    }

    @Override
    public Runnable observeSettings(Runnable listener) {
        SharedPreferences.OnSharedPreferenceChangeListener observer = (preferences, key) -> {
            if (KEY_MINUTES.equals(key) || KEY_SUBJECTS.equals(key) || KEY_GRADE.equals(key)
                    || KEY_APPS.equals(key) || KEY_ARITHMETIC_PRACTICE.equals(key)) {
                listener.run();
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(observer);
        return () -> prefs.unregisterOnSharedPreferenceChangeListener(observer);
    }

    @Override
    public void saveSettings(int minutes, int subjects, int grade, boolean practice, Result result) {
        write(() -> prefs.edit().putInt(KEY_MINUTES, minutes).putInt(KEY_SUBJECTS, subjects)
                .putInt(KEY_GRADE, grade).putBoolean(KEY_ARITHMETIC_PRACTICE, practice).commit(), result);
    }

    @Override
    public void saveApps(Set<String> apps, Result result) {
        Set<String> selected = new HashSet<>(apps);
        write(() -> prefs.edit().putStringSet(KEY_APPS, selected).commit(), result);
    }

    @Override
    public long elapsed() {
        return prefs.getLong(KEY_ELAPSED, 0);
    }

    @Override
    public QuizRound round() {
        Question question = questionCodec.decode(prefs.getString(KEY_QUESTION, null));
        return question == null ? null
                : new QuizRound(question, Math.max(1, prefs.getLong(KEY_REMAINING_CORRECT, 1)),
                        prefs.getBoolean(KEY_ROUND_PRACTICE, false));
    }

    @Override
    public String previousPrompt() {
        return prefs.getString(KEY_PREVIOUS_PROMPT, null);
    }

    @Override
    public void saveElapsed(long millis) {
        write(() -> prefs.edit().putLong(KEY_ELAPSED, millis).commit(), null);
    }

    @Override
    public void saveRound(long elapsed, QuizRound round, Result result) {
        Question question = round.question();
        write(() -> prefs.edit().putLong(KEY_ELAPSED, elapsed).putString(KEY_QUESTION, QuestionCodec.encode(question))
                .putLong(KEY_REMAINING_CORRECT, round.remaining()).putBoolean(KEY_ROUND_PRACTICE, round.practice())
                .putString(KEY_PREVIOUS_PROMPT, question.prompt()).commit(), result);
    }

    @Override
    public void unlock(Result result) {
        write(() -> prefs.edit().putLong(KEY_ELAPSED, 0).remove(KEY_QUESTION)
                .remove(KEY_REMAINING_CORRECT).remove(KEY_ROUND_PRACTICE).commit(), result);
    }

    @Override
    public boolean hasPin() {
        return prefs.contains(KEY_PIN_HASH);
    }

    @Override
    public void setPin(String pin, Result result) {
        write(() -> {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            return prefs.edit().putString(KEY_PIN_SALT, encode(salt))
                    .putString(KEY_PIN_HASH, encode(derive(pin, salt)))
                    .remove(KEY_PIN_FAILURES).remove(KEY_PIN_BLOCKED_UNTIL).commit();
        }, result);
    }

    @Override
    public int pinWaitSeconds() {
        long remaining = prefs.getLong(KEY_PIN_BLOCKED_UNTIL, 0) - System.currentTimeMillis();
        return (int) Math.min(PIN_WAIT_SECONDS, Math.max(0, (remaining + 999) / 1_000));
    }

    @Override
    public void verifyPin(String pin, Result result) {
        write(() -> checkPin(pin), result);
    }

    private static void write(Callable<Boolean> task, Result result) {
        AppWork.disk(task, result == null ? null : result::accept);
    }

    private Boolean checkPin(String pin) {
        if (!hasPin() || pinWaitSeconds() > 0) {
            return false;
        }
        String saltValue = prefs.getString(KEY_PIN_SALT, null);
        String hashValue = prefs.getString(KEY_PIN_HASH, null);
        if (saltValue == null || hashValue == null) {
            return false;
        }
        byte[] salt = Base64.decode(saltValue, Base64.NO_WRAP);
        byte[] expected = Base64.decode(hashValue, Base64.NO_WRAP);
        if (salt.length == 0 || expected.length != 32) {
            return false;
        }
        boolean verified = MessageDigest.isEqual(expected, derive(pin, salt));
        SharedPreferences.Editor editor = prefs.edit();
        if (verified) {
            editor.remove(KEY_PIN_FAILURES).remove(KEY_PIN_BLOCKED_UNTIL);
        } else {
            int failures = prefs.getInt(KEY_PIN_FAILURES, 0) + 1;
            if (failures >= 5) {
                editor.remove(KEY_PIN_FAILURES)
                        .putLong(KEY_PIN_BLOCKED_UNTIL, System.currentTimeMillis() + PIN_WAIT_SECONDS * 1000L);
            } else {
                editor.putInt(KEY_PIN_FAILURES, failures);
            }
        }
        return editor.commit() ? verified : null;
    }

    private byte[] derive(String pin, byte[] salt) {
        try {
            return derivePin(pin, salt);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(context.getString(R.string.pin_derivation_failed), e);
        }
    }

    private static byte[] derivePin(String pin, byte[] salt) throws GeneralSecurityException {
        if (Build.VERSION.SDK_INT < 26) {
            return deriveLegacyPin(pin, salt);
        }
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] deriveLegacyPin(String pin, byte[] salt) throws GeneralSecurityException {
        // The requested 256 bits fit in one PBKDF2-HMAC-SHA256 block.
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(pin.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] saltAndBlock = new byte[salt.length + 4];
        System.arraycopy(salt, 0, saltAndBlock, 0, salt.length);
        saltAndBlock[saltAndBlock.length - 1] = 1;
        byte[] round = mac.doFinal(saltAndBlock);
        byte[] derived = round.clone();
        for (int i = 1; i < PIN_ITERATIONS; i++) {
            mac.update(round);
            mac.doFinal(round, 0);
            for (int j = 0; j < derived.length; j++) {
                derived[j] ^= round[j];
            }
        }
        return derived;
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }
}
