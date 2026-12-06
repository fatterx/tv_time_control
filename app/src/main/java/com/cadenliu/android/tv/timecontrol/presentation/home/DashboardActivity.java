// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.presentation.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.app.AppData;
import com.cadenliu.android.tv.timecontrol.domain.model.QuestionLevel;
import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;
import com.cadenliu.android.tv.timecontrol.domain.model.Subject;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSettings;
import com.cadenliu.android.tv.timecontrol.domain.repository.WatchRepository;
import com.cadenliu.android.tv.timecontrol.domain.usecase.QuizUseCase;
import com.cadenliu.android.tv.timecontrol.platform.accessibility.WatchAccessibilityService;
import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;
import com.cadenliu.android.tv.timecontrol.presentation.shared.PinPad;
import com.cadenliu.android.tv.timecontrol.presentation.shared.QuestionText;
import com.cadenliu.android.tv.timecontrol.presentation.shared.QuizView;
import com.cadenliu.android.tv.timecontrol.presentation.shared.TvUi;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public abstract class DashboardActivity extends Activity {
    private enum Screen { LOADING, DASHBOARD, PIN, SETTINGS, CHOOSE_APPS, OPEN_APPS, PREVIEW, ACCESSIBILITY_HELP }

    private record TvApp(String packageName, String label) {}

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = new Runnable() {
        @Override
        public void run() {
            if (screen == Screen.DASHBOARD) {
                updateDashboard();
            } else if (screen == Screen.ACCESSIBILITY_HELP && WatchAccessibilityService.isConnected()) {
                showDashboard();
            }
            handler.postDelayed(this, 1_000);
        }
    };

    private WatchRepository store;
    private Screen screen;
    private View currentView;
    private TextView dashboardStatus;
    private TextView dashboardTime;
    private TextView dashboardSummary;
    private Button enableButton;
    private Button accessibilityHelpButton;
    private Button openButton;
    private int minutes;
    private int subjects;
    private int grade;
    private boolean arithmeticPractice;
    private Set<String> appSelection;
    private String previousPreview;
    private QuizUseCase quizzes;
    private QuizRound previewRound;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TvUi.enterImmersiveMode(getWindow().getDecorView());
        LinearLayout loading = page(Screen.LOADING);
        TvUi.add(loading, TvUi.heading(this, getString(R.string.loading_data), 26, TvUi.TEXT), 0);
        AppData.load(this, data -> {
            if (isDestroyed() || isFinishing()) {
                return;
            }
            if (data == null) {
                loading.removeAllViews();
                TvUi.add(loading, TvUi.label(this, getString(R.string.loading_data_failed), 19, TvUi.WARNING), 0);
                action(loading, getString(R.string.back), true, 20, this::finish).requestFocus();
                return;
            }
            store = data.store();
            quizzes = data.quizzes();
            showDashboard();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(update);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(update);
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (screen == Screen.PIN || screen == Screen.SETTINGS || screen == Screen.CHOOSE_APPS) {
            showDashboard();
        }
        super.onStop();
    }

    // This Activity handles the TV remote Back key on API 19 and preserves the default task behavior.
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (screen == Screen.CHOOSE_APPS) {
            showSettings(false);
        } else if (screen == Screen.DASHBOARD || screen == Screen.LOADING) {
            super.onBackPressed();
        } else {
            showDashboard();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (currentView instanceof PinPad pad && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0 && pad.handleKey(event.getKeyCode())) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void showDashboard() {
        LinearLayout content = page(Screen.DASHBOARD);
        TvUi.add(content, TvUi.heading(this, getString(R.string.app_name), TvUi.compact(this) ? 41 : 52, TvUi.TEXT), 0);
        TvUi.add(content, TvUi.label(this, getString(R.string.dashboard_intro), 19, TvUi.MUTED), 10);

        LinearLayout columns = TvUi.row(this);
        TvUi.add(content, columns, 24);
        LinearLayout status = TvUi.column(this);
        TvUi.panel(status, 19);
        TvUi.addWeighted(columns, status, LinearLayout.LayoutParams.MATCH_PARENT, 0);
        dashboardStatus = TvUi.heading(this, "", 17, TvUi.ACCENT);
        TvUi.add(status, dashboardStatus, 0);
        dashboardTime = TvUi.heading(this, "", 39, TvUi.TEXT);
        TvUi.add(status, dashboardTime, 14);
        dashboardSummary = TvUi.label(this, "", 16, TvUi.MUTED);
        TvUi.add(status, dashboardSummary, 9);

        LinearLayout actions = TvUi.column(this);
        TvUi.addWeighted(columns, actions, LinearLayout.LayoutParams.WRAP_CONTENT, 17);
        enableButton = action(actions, getString(R.string.enable_accessibility), true, 0, this::openAccessibilitySettings);
        openButton = action(actions, getString(R.string.open_watched_app), true, 0, () -> showApps(false));
        Button parent = action(actions, getString(R.string.parent_settings), false, 8, this::openParentSettings);
        action(actions, getString(R.string.preview_quiz), false, 8, this::showPreview);
        accessibilityHelpButton = action(actions, getString(R.string.accessibility_help), false, 8, this::showAccessibilityHelp);

        updateDashboard();
        if (enableButton.getVisibility() == View.VISIBLE) {
            enableButton.requestFocus();
        } else if (openButton.isEnabled()) {
            openButton.requestFocus();
        } else {
            parent.requestFocus();
        }
    }

    private void updateDashboard() {
        WatchSettings config = store.settings();
        boolean active = WatchAccessibilityService.isConnected();
        int appCount = config.apps().size();
        int status;
        if (!active) {
            status = R.string.status_enable_accessibility;
        } else if (appCount == 0) {
            status = R.string.status_choose_apps;
        } else if (WatchAccessibilityService.isCounting()) {
            status = R.string.status_counting;
        } else {
            status = R.string.status_open_app;
        }
        dashboardStatus.setText(status);
        long remaining = Math.max(0, config.limitMillis() - WatchAccessibilityService.elapsed(store));
        long seconds = (remaining + 999) / 1_000;
        dashboardTime.setText(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
        dashboardSummary.setText(getString(R.string.dashboard_summary, config.minutes(), appCount));
        enableButton.setVisibility(active ? View.GONE : View.VISIBLE);
        accessibilityHelpButton.setVisibility(active ? View.GONE : View.VISIBLE);
        openButton.setVisibility(active ? View.VISIBLE : View.GONE);
        openButton.setEnabled(appCount > 0);
    }

    private void openParentSettings() {
        if (store.hasPin()) {
            showPin(PinPad.authenticate(this, store, getString(R.string.parent_settings),
                    () -> showSettings(true), this::showDashboard));
        } else {
            showPin(new PinPad(this, getString(R.string.create_pin), getString(R.string.create_pin_details),
                    (pin, completion) -> completion.finish(null,
                            () -> confirmPin(pin, () -> showSettings(true), this::showDashboard)),
                    this::showDashboard));
        }
    }

    private void confirmPin(String firstPin, Runnable success, Runnable back) {
        showPin(new PinPad(this, getString(R.string.confirm_pin), getString(R.string.confirm_pin_details), (pin, completion) -> {
            if (!firstPin.equals(pin)) {
                completion.finish(getString(R.string.pin_mismatch), null);
                return;
            }
            store.setPin(pin, saved -> {
                if (Boolean.TRUE.equals(saved)) {
                    completion.finish(null, success);
                } else {
                    completion.finish(getString(R.string.pin_save_failed), null);
                }
            });
        }, back));
    }

    private void showPin(PinPad pad) {
        setScreen(Screen.PIN, pad);
        pad.focusKey();
    }

    private void showSettings(boolean readSavedValues) {
        if (readSavedValues) {
            WatchSettings saved = store.settings();
            minutes = saved.minutes();
            subjects = saved.subjects();
            grade = saved.grade();
            arithmeticPractice = saved.practice();
        }
        LinearLayout content = page(Screen.SETTINGS);
        header(content, getString(R.string.parent_settings), this::showDashboard);
        TvUi.add(content, TvUi.label(this, getString(R.string.watch_duration), 19, TvUi.MUTED), 20);

        List<Button> durationButtons = new ArrayList<>();
        LinearLayout row = TvUi.row(this);
        TvUi.add(content, row, 9);
        for (int duration : WatchSettings.DURATIONS) {
            if (durationButtons.size() == 4) {
                row = TvUi.row(this);
                TvUi.add(content, row, 7);
            }
            Button choice = TvUi.button(this, getString(R.string.duration_minutes, duration), false);
            choice.setSelected(duration == minutes);
            choice.setOnClickListener(view -> {
                minutes = duration;
                selectOnly(durationButtons, choice);
            });
            TvUi.addWeighted(row, choice, 45, row.getChildCount() == 0 ? 0 : 8);
            durationButtons.add(choice);
        }

        TvUi.add(content, TvUi.label(this, getString(R.string.quiz_mode), 19, TvUi.MUTED), 16);
        LinearLayout modeRow = TvUi.row(this);
        TvUi.add(content, modeRow, 8);
        Button gradeMode = TvUi.button(this, getString(R.string.grade_mode), false);
        Button practiceMode = TvUi.button(this, getString(R.string.arithmetic_mode), false);
        TvUi.addWeighted(modeRow, gradeMode, 45, 0);
        TvUi.addWeighted(modeRow, practiceMode, 45, 8);

        LinearLayout gradeFilters = TvUi.column(this);
        TvUi.add(content, gradeFilters, 0);
        Runnable renderMode = () -> {
            gradeMode.setSelected(!arithmeticPractice);
            practiceMode.setSelected(arithmeticPractice);
            gradeFilters.setVisibility(arithmeticPractice ? View.GONE : View.VISIBLE);
        };
        gradeMode.setOnClickListener(view -> {
            arithmeticPractice = false;
            renderMode.run();
        });
        practiceMode.setOnClickListener(view -> {
            arithmeticPractice = true;
            renderMode.run();
        });
        renderMode.run();

        TvUi.add(gradeFilters, TvUi.label(this, getString(R.string.subjects_multi_select), 19, TvUi.MUTED), 16);
        LinearLayout subjectRow = TvUi.row(this);
        TvUi.add(gradeFilters, subjectRow, 8);
        for (Subject subject : Subject.values()) {
            Button choice = TvUi.button(this, QuestionText.subject(this, subject), false);
            markSubject(choice, subject);
            choice.setOnClickListener(view -> {
                int updated = subjects ^ subject.flag();
                if (updated == 0) {
                    Toast.makeText(this, getString(R.string.keep_one_subject), Toast.LENGTH_SHORT).show();
                    return;
                }
                subjects = updated;
                markSubject(choice, subject);
            });
            TvUi.addWeighted(subjectRow, choice, 45, subjectRow.getChildCount() == 0 ? 0 : 8);
        }

        TvUi.add(gradeFilters, TvUi.label(this, getString(R.string.grade), 19, TvUi.MUTED), 16);
        LinearLayout gradeRow = TvUi.row(this);
        TvUi.add(gradeFilters, gradeRow, 8);
        List<Button> gradeButtons = new ArrayList<>();
        for (int i = 0; i < QuestionLevel.GRADE_COUNT; i++) {
            int selectedGrade = i + 1;
            Button choice = TvUi.button(this, getString(R.string.school_grade, selectedGrade), false);
            choice.setSelected(grade == selectedGrade);
            choice.setOnClickListener(view -> {
                grade = selectedGrade;
                selectOnly(gradeButtons, choice);
            });
            TvUi.addWeighted(gradeRow, choice, 45, i == 0 ? 0 : 8);
            gradeButtons.add(choice);
        }

        LinearLayout controls = TvUi.row(this);
        TvUi.add(content, controls, 18);
        Button choose = TvUi.button(this, getString(R.string.choose_apps_count, store.settings().apps().size()), false);
        choose.setOnClickListener(view -> showApps(true));
        TvUi.addWeighted(controls, choose, 49, 0);
        Button save = TvUi.button(this, getString(R.string.save_settings), true);
        save.setOnClickListener(view -> {
            View page = currentView;
            save.setEnabled(false);
            store.saveSettings(minutes, subjects, grade, arithmeticPractice,
                    saved -> finishSave(page, save, saved, this::showDashboard, getString(R.string.settings_saved)));
        });
        TvUi.addWeighted(controls, save, 49, 8);

        for (int i = 0; i < WatchSettings.DURATIONS.size(); i++) {
            if (minutes == WatchSettings.DURATIONS.get(i)) {
                durationButtons.get(i).requestFocus();
                break;
            }
        }
    }

    private void markSubject(Button button, Subject subject) {
        boolean selected = (subjects & subject.flag()) != 0;
        button.setSelected(selected);
        String label = QuestionText.subject(this, subject);
        button.setText(selected ? getString(R.string.selected_label, label) : label);
    }

    private void selectOnly(List<Button> options, Button choice) {
        for (Button option : options) {
            option.setSelected(option == choice);
        }
    }

    private void showApps(boolean edit) {
        Runnable back = edit ? () -> showSettings(false) : this::showDashboard;
        LinearLayout content = page(edit ? Screen.CHOOSE_APPS : Screen.OPEN_APPS);
        header(content, edit ? getString(R.string.choose_watched_apps) : getString(R.string.open_watched_app), back);
        Set<String> savedApps = store.settings().apps();
        appSelection = new HashSet<>(savedApps);
        TextView loading = TvUi.label(this, getString(R.string.loading_apps), 19, TvUi.MUTED);
        TvUi.add(content, loading, 18);
        View page = currentView;
        AppWork.system(this::installedApps, apps -> {
            if (isPageInactive(page)) {
                return;
            }
            content.removeView(loading);
            if (apps == null) {
                TvUi.add(content, TvUi.label(this, getString(R.string.loading_apps_failed), 19, TvUi.WARNING), 18);
                return;
            }
            showAppChoices(content, edit, savedApps, apps);
        });
    }

    private void showAppChoices(LinearLayout content, boolean edit, Set<String> savedApps, List<TvApp> apps) {
        if (!edit) {
            Iterator<TvApp> iterator = apps.iterator();
            while (iterator.hasNext()) {
                if (!savedApps.contains(iterator.next().packageName())) {
                    iterator.remove();
                }
            }
        }
        if (apps.isEmpty()) {
            TvUi.add(content, TvUi.label(this, edit ? getString(R.string.no_launchable_apps)
                    : getString(R.string.selected_apps_unavailable), 19, TvUi.MUTED), 18);
            return;
        }
        if (edit) {
            TvUi.add(content, TvUi.label(this, getString(R.string.watched_apps_explanation), 17, TvUi.MUTED), 12);
        }

        Button first = null;
        for (TvApp app : apps) {
            Button choice = TvUi.button(this, app.label(), false);
            choice.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            if (edit) {
                markApp(choice, app);
                choice.setOnClickListener(view -> {
                    if (!appSelection.add(app.packageName())) {
                        appSelection.remove(app.packageName());
                    }
                    markApp(choice, app);
                });
            } else {
                choice.setOnClickListener(view -> launch(app.packageName()));
            }
            TvUi.addControl(content, choice, 47, 8);
            if (first == null) {
                first = choice;
            }
        }
        if (edit) {
            Button save = TvUi.button(this, getString(R.string.save_app_selection), true);
            save.setOnClickListener(view -> {
                View page = currentView;
                save.setEnabled(false);
                store.saveApps(appSelection, saved -> finishSave(page, save, saved,
                        () -> showSettings(false), getString(R.string.app_selection_saved)));
            });
            TvUi.addControl(content, save, 49, 14);
        }
        if (first != null) {
            first.requestFocus();
        }
    }

    private boolean isPageInactive(View page) {
        return currentView != page || isDestroyed() || isFinishing();
    }

    private void finishSave(View page, Button button, Boolean saved, Runnable next, String message) {
        if (isPageInactive(page)) {
            return;
        }
        if (Boolean.TRUE.equals(saved)) {
            next.run();
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        } else {
            button.setEnabled(true);
            button.requestFocus();
            Toast.makeText(this, getString(R.string.save_failed), Toast.LENGTH_SHORT).show();
        }
    }

    private void markApp(Button button, TvApp app) {
        boolean selected = appSelection.contains(app.packageName());
        button.setSelected(selected);
        button.setText(selected ? getString(R.string.selected_label, app.label()) : app.label());
    }

    private List<TvApp> installedApps() {
        PackageManager manager = getPackageManager();
        Map<String, TvApp> apps = new HashMap<>();
        String[] categories = Build.VERSION.SDK_INT >= 21
                ? new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}
                : new String[] {Intent.CATEGORY_LAUNCHER};
        for (String category : categories) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            List<ResolveInfo> matches = manager.queryIntentActivities(query, 0);
            for (ResolveInfo info : matches) {
                ActivityInfo activity = info == null ? null : info.activityInfo;
                if (activity == null || activity.packageName == null) {
                    continue;
                }
                String name = activity.packageName;
                if (!getPackageName().equals(name) && !apps.containsKey(name)) {
                    apps.put(name, new TvApp(name, info.loadLabel(manager).toString()));
                }
            }
        }
        List<TvApp> sorted = new ArrayList<>(apps.values());
        Collator labels = Collator.getInstance();
        Collections.sort(sorted, (left, right) -> {
            int byLabel = labels.compare(left.label(), right.label());
            return byLabel == 0 ? left.packageName().compareTo(right.packageName()) : byLabel;
        });
        return sorted;
    }

    private void launch(String packageName) {
        PackageManager manager = getPackageManager();
        Intent intent = Build.VERSION.SDK_INT >= 21 ? manager.getLeanbackLaunchIntentForPackage(packageName) : null;
        if (intent == null) {
            intent = manager.getLaunchIntentForPackage(packageName);
        }
        if (intent != null) {
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // The app can be disabled or removed after the list is built.
            }
        }
        Toast.makeText(this, getString(R.string.app_launch_failed), Toast.LENGTH_SHORT).show();
    }

    private void openAccessibilitySettings() {
        if (!tryOpenSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
            showAccessibilityHelp();
        }
    }

    private void showAccessibilityHelp() {
        LinearLayout content = page(Screen.ACCESSIBILITY_HELP);
        header(content, getString(R.string.enable_accessibility), this::showDashboard);
        TvUi.add(content, TvUi.label(this, getString(R.string.accessibility_help_enable, getString(R.string.app_name)),
                19, TvUi.TEXT), 20);
        TvUi.add(content, TvUi.label(this, getString(R.string.accessibility_help_location),
                17, TvUi.MUTED), 10);
        if (Build.VERSION.SDK_INT >= 33) {
            TvUi.add(content, TvUi.label(this, getString(R.string.accessibility_help_restricted),
                    17, TvUi.MUTED), 10);
        }
        TvUi.add(content, TvUi.label(this, getString(R.string.accessibility_help_adb),
                17, TvUi.MUTED), 10);
        Button settingsButton = action(content, getString(R.string.open_tv_settings), true, 20, this::openTelevisionSettings);
        settingsButton.requestFocus();
    }

    private void openTelevisionSettings() {
        if (tryOpenSettings(new Intent(Settings.ACTION_SETTINGS))) {
            return;
        }
        Intent xiaomiSettings = new Intent("com.xiaomi.mitv.settings.SETTINGS")
                .setPackage("com.xiaomi.mitv.settings");
        if (!tryOpenSettings(xiaomiSettings)) {
            Toast.makeText(this, getString(R.string.open_settings_with_remote), Toast.LENGTH_LONG).show();
        }
    }

    private boolean tryOpenSettings(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private void showPreview() {
        WatchSettings config = store.settings();
        previewRound = quizzes.start(config, previousPreview);
        showPreviewQuestion(config, null);
    }

    private void showPreviewQuestion(WatchSettings config, String message) {
        previousPreview = previewRound.question().prompt();
        QuizView quiz = new QuizView(this, previewRound, message, (view, correct) -> {
            if (isPageInactive(view) || previewRound == null) {
                return;
            }
            previewRound = quizzes.answer(previewRound, correct, config);
            if (previewRound == null) {
                showDashboard();
                Toast.makeText(this, getString(R.string.preview_completed), Toast.LENGTH_SHORT).show();
            } else if (correct) {
                showPreviewQuestion(config, getString(R.string.answer_correct));
            } else {
                view.showWrongAnswer(previewRound.remaining());
            }
        }, getString(R.string.exit_preview), this::showDashboard, true);
        setScreen(Screen.PREVIEW, quiz);
        quiz.focusAnswer();
    }

    private LinearLayout page(Screen next) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(TvUi.BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, TvUi.dp(this, 1_040));
        root.addView(scroll, new FrameLayout.LayoutParams(
                width, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
        LinearLayout content = TvUi.column(this);
        int inset = TvUi.dp(this, TvUi.compact(this) ? 24 : 40);
        content.setPadding(inset, inset, inset, inset);
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setScreen(next, root);
        return content;
    }

    private void header(LinearLayout content, String title, Runnable back) {
        LinearLayout row = TvUi.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TvUi.add(content, row, 0);
        TvUi.addWeighted(row, TvUi.heading(this, title, 32, TvUi.TEXT),
                LinearLayout.LayoutParams.WRAP_CONTENT, 0);
        Button button = TvUi.button(this, getString(R.string.back), false);
        button.setOnClickListener(view -> back.run());
        row.addView(button, new LinearLayout.LayoutParams(TvUi.dp(this, 100), TvUi.dp(this, 44)));
    }

    private Button action(LinearLayout content, String label, boolean primary, int top, Runnable click) {
        Button button = TvUi.button(this, label, primary);
        button.setOnClickListener(view -> click.run());
        TvUi.addControl(content, button, 49, top);
        return button;
    }

    private void setScreen(Screen next, View view) {
        screen = next;
        currentView = view;
        setContentView(view);
    }
}
