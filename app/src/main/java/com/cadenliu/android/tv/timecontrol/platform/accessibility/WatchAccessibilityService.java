// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.platform.accessibility;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.app.LocaleManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.RequiresApi;
import androidx.annotation.StringRes;

import com.cadenliu.android.tv.timecontrol.R;
import com.cadenliu.android.tv.timecontrol.app.AppData;
import com.cadenliu.android.tv.timecontrol.domain.model.QuizRound;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSession;
import com.cadenliu.android.tv.timecontrol.domain.model.WatchSettings;
import com.cadenliu.android.tv.timecontrol.domain.repository.WatchRepository;
import com.cadenliu.android.tv.timecontrol.domain.usecase.QuizUseCase;
import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;
import com.cadenliu.android.tv.timecontrol.presentation.shared.PinPad;
import com.cadenliu.android.tv.timecontrol.presentation.shared.QuizView;
import com.cadenliu.android.tv.timecontrol.presentation.shared.TvUi;

import java.util.List;
import java.util.Set;

public abstract class WatchAccessibilityService extends AccessibilityService {
    private static final String TAG = "TvWatchService";
    private static final long SAMPLE_INTERVAL = 1_000;
    private static final long CHECKPOINT_INTERVAL = 3_000;

    private static WatchAccessibilityService connected;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshWindows = this::sample;
    private final Runnable pulse = new Runnable() {
        @Override
        public void run() {
            sample();
            handler.postDelayed(this, SAMPLE_INTERVAL);
        }
    };
    private final BroadcastReceiver screenEvents = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) {
                hideOverlay();
                refreshQuestionBank();
            } else {
                foregroundRevision++;
            }
            sample();
        }
    };
    private Runnable stopObservingSettings;
    private WatchRepository store;
    private WatchSettings settings;
    private WatchSession session;
    private QuizUseCase quizzes;
    private QuizRound round;
    private PlaybackPause playback;
    private int connection;
    private int foregroundRevision;
    private int questionBankRevision;
    private boolean loading;
    private boolean checkingForeground;
    private boolean savingRound;
    private boolean refreshingQuestionBank;
    private String measuredPackage;
    private PowerManager power;
    private KeyguardManager keyguard;
    private WindowManager windowManager;
    private FrameLayout overlay;
    private PinPad pinPad;
    private long lastCheckpoint;
    private String legacyWindowPackage;

    public static boolean isConnected() {
        return connected != null;
    }

    public static boolean isCounting() {
        return connected != null && connected.session.isCounting();
    }

    public static long elapsed(WatchRepository store) {
        return connected == null ? store.elapsed() : connected.session.elapsed();
    }

    @Override
    protected void onServiceConnected() {
        if (connected == this || loading) {
            return;
        }
        loading = true;
        int id = ++connection;
        AppData.load(this, data -> {
            if (id != connection) {
                return;
            }
            loading = false;
            if (data == null) {
                Log.e(TAG, "Monitoring could not load application data");
                return;
            }
            connect(data);
        });
    }

    private void connect(AppData data) {
        store = data.store();
        quizzes = data.quizzes();
        settings = store.settings();
        session = new WatchSession(store.elapsed());
        round = store.round();
        power = (PowerManager) getSystemService(POWER_SERVICE);
        keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (power == null || windowManager == null) {
            Log.e(TAG, "Monitoring could not access the required system services");
            return;
        }
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_LOCALE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenEvents, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenEvents, filter);
        }
        stopObservingSettings = store.observeSettings(this::onSettingsChanged);
        connected = this;
        handler.post(pulse);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (connected != this) {
            return;
        }
        if (Build.VERSION.SDK_INT < 21 && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence name = event.getPackageName();
            if (name != null) {
                legacyWindowPackage = name.toString();
            }
        }
        if (round == null && !settings.apps().isEmpty()) {
            foregroundRevision++;
            handler.removeCallbacks(refreshWindows);
            handler.postDelayed(refreshWindows, 30);
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (connected != this || round == null) {
            return false;
        }
        return switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND,
                    KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
                    KeyEvent.KEYCODE_MEDIA_STEP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> true;
            default -> false;
        };
    }

    @Override
    public boolean onUnbind(Intent intent) {
        disconnect();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        connection++;
        loading = false;
        if (connected != this) {
            return;
        }
        connected = null;
        checkingForeground = false;
        savingRound = false;
        refreshingQuestionBank = false;
        measuredPackage = null;
        handler.removeCallbacksAndMessages(null);
        stopObservingSettings.run();
        stopObservingSettings = null;
        unregisterReceiver(screenEvents);
        if (round == null && session.isCounting()) {
            session.update(SystemClock.uptimeMillis(), false, settings.limitMillis());
            store.saveElapsed(session.elapsed());
        }
        hideOverlay();
        releasePlayback();
    }

    private void onSettingsChanged() {
        if (connected == this) {
            settings = store.settings();
            sample();
        }
    }

    private void refreshQuestionBank() {
        refreshingQuestionBank = true;
        int id = connection;
        int revision = ++questionBankRevision;
        AppData.load(this, data -> {
            if (id != connection || revision != questionBankRevision) {
                return;
            }
            refreshingQuestionBank = false;
            if (data != null) {
                quizzes = data.quizzes();
            }
            sample();
        });
    }

    private boolean screenReady() {
        boolean interactive = Build.VERSION.SDK_INT >= 20 ? power.isInteractive() : isLegacyScreenOn(power);
        return interactive && (keyguard == null || !keyguard.isKeyguardLocked());
    }

    // API 19 exposes screen state through this method.
    @SuppressWarnings("deprecation")
    private static boolean isLegacyScreenOn(PowerManager power) {
        return power.isScreenOn();
    }

    private void sample() {
        if (connected != this) {
            return;
        }
        boolean ready = screenReady();
        if (round != null) {
            if (ready) {
                showOverlay();
            } else {
                hideOverlay();
            }
            return;
        }
        if (refreshingQuestionBank) {
            return;
        }
        if (!ready || settings.apps().isEmpty()) {
            updateSession(false);
            return;
        }
        if (checkingForeground) {
            return;
        }
        checkingForeground = true;
        int id = connection;
        int revision = foregroundRevision;
        String legacyPackage = legacyWindowPackage;
        AppWork.system(() -> {
            String name = packageName(applicationRoot());
            return name == null ? legacyPackage : name;
        }, foreground -> {
            if (id != connection) {
                return;
            }
            checkingForeground = false;
            if (revision != foregroundRevision) {
                sample();
            } else if (round == null && !refreshingQuestionBank) {
                measuredPackage = foreground;
                updateSession(screenReady() && settings.apps().contains(foreground));
            }
        });
    }

    private void updateSession(boolean counting) {
        long now = SystemClock.uptimeMillis();
        boolean wasCounting = session.isCounting();
        if (session.update(now, counting, settings.limitMillis())) {
            round = quizzes.start(settings, store.previousPrompt());
            store.saveRound(session.elapsed(), round, null);
            if (screenReady()) {
                showOverlay();
            }
        } else if (wasCounting && (!counting || now - lastCheckpoint >= CHECKPOINT_INTERVAL)) {
            store.saveElapsed(session.elapsed());
            lastCheckpoint = now;
        }
    }

    private AccessibilityNodeInfo applicationRoot() {
        if (Build.VERSION.SDK_INT >= 21) {
            AccessibilityNodeInfo root = ApplicationWindows.applicationRoot(this);
            if (root != null) {
                return root;
            }
        }
        return getRootInActiveWindow();
    }

    @RequiresApi(21)
    private static final class ApplicationWindows {
        static AccessibilityNodeInfo applicationRoot(AccessibilityService service) {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows == null) {
                return null;
            }
            AccessibilityWindowInfo topApplication = null;
            try {
                for (AccessibilityWindowInfo window : windows) {
                    if (window == null || window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION
                            || (Build.VERSION.SDK_INT >= 26 && window.isInPictureInPictureMode())) {
                        continue;
                    }
                    if (window.isFocused()) {
                        return window.getRoot();
                    }
                    if (topApplication == null || window.getLayer() > topApplication.getLayer()) {
                        topApplication = window;
                    }
                }
                return topApplication == null ? null : topApplication.getRoot();
            } finally {
                for (AccessibilityWindowInfo window : windows) {
                    if (window != null) {
                        window.recycle();
                    }
                }
            }
        }
    }

    private static String packageName(AccessibilityNodeInfo root) {
        if (root == null) {
            return null;
        }
        try {
            CharSequence name = root.getPackageName();
            return name == null ? null : name.toString();
        } finally {
            AccessibilityNodes.recycle(root);
        }
    }

    private void pausePlayback() {
        if (playback != null) {
            return;
        }
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio == null) {
            return;
        }
        PlaybackPause request = new PlaybackPause(audio);
        playback = request;
        Set<String> watched = settings.apps();
        String lastPackage = measuredPackage;
        AppWork.system(() -> {
            AccessibilityNodeInfo root = applicationRoot();
            CharSequence pkg = root == null ? null : root.getPackageName();
            String foreground = pkg == null ? null : pkg.toString();
            if (Build.VERSION.SDK_INT < 21 && (foreground == null || getPackageName().equals(foreground))) {
                foreground = lastPackage;
            }
            if (watched.contains(foreground)) {
                request.pause(foreground, root);
            } else if (root != null) {
                AccessibilityNodes.recycle(root);
            }
            return null;
        }, null);
    }

    private void releasePlayback() {
        if (playback != null) {
            playback.cancel();
            playback = null;
        }
    }

    private void showOverlay() {
        if (overlay != null) {
            return;
        }
        pausePlayback();
        Context context = Build.VERSION.SDK_INT >= 33 ? quizContext() : this;
        FrameLayout layer = createOverlayView(context);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(), overlayFlags(), PixelFormat.OPAQUE);
        params.gravity = Gravity.FILL;
        params.setTitle(context.getString(R.string.quiz_window_title, context.getString(R.string.app_name)));
        if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            params.setFitInsetsTypes(0);
        }
        try {
            windowManager.addView(layer, params);
            overlay = layer;
        } catch (WindowManager.BadTokenException | WindowManager.InvalidDisplayException | SecurityException e) {
            Log.w(TAG, "Quiz window could not be attached", e);
            return;
        }
        showQuiz();
    }

    // The accessibility window uses the system locale unless its views apply the app locale.
    @RequiresApi(33)
    private Context quizContext() {
        LocaleManager manager = getSystemService(LocaleManager.class);
        LocaleList locales = manager == null ? LocaleList.getEmptyLocaleList() : manager.getApplicationLocales();
        if (locales.isEmpty()) {
            return this;
        }
        Configuration overrides = new Configuration();
        overrides.setLocales(locales);
        ContextThemeWrapper context = new ContextThemeWrapper(this, R.style.AppTheme);
        context.applyOverrideConfiguration(overrides);
        return context;
    }

    private FrameLayout createOverlayView(Context context) {
        FrameLayout layer = new FrameLayout(context) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                int key = event.getKeyCode();
                if (key == KeyEvent.KEYCODE_BACK) {
                    if (event.getAction() == KeyEvent.ACTION_UP && pinPad != null) {
                        showQuiz();
                    }
                    return true;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                        && pinPad != null && pinPad.handleKey(key)) {
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        layer.setBackgroundColor(TvUi.BACKGROUND);
        TvUi.enterImmersiveMode(layer);
        return layer;
    }

    // API 19–21 predate TYPE_ACCESSIBILITY_OVERLAY.
    @SuppressWarnings("deprecation")
    private static int overlayType() {
        return Build.VERSION.SDK_INT >= 22 ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
    }

    // API 19–29 rely on the window flag in addition to immersive view flags.
    @SuppressWarnings("deprecation")
    private static int overlayFlags() {
        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if (Build.VERSION.SDK_INT < 30) {
            flags |= WindowManager.LayoutParams.FLAG_FULLSCREEN;
        }
        return flags;
    }

    private void showQuiz() {
        showQuiz(null);
    }

    private void showQuiz(String message) {
        pinPad = null;
        Context context = overlay.getContext();
        QuizView quiz = new QuizView(context, round, message, this::answerQuiz,
                context.getString(R.string.parent_unlock), this::showParentPin, false);
        replaceOverlayContent(quiz);
        quiz.focusAnswer();
    }

    private void answerQuiz(QuizView view, boolean correct) {
        if (round == null || savingRound || overlay == null || view.getParent() != overlay) {
            return;
        }
        if (correct && round.remaining() > 1 && !round.practice() && refreshingQuestionBank) {
            Toast.makeText(view.getContext(), R.string.loading_data, Toast.LENGTH_SHORT).show();
            return;
        }
        QuizRound next = quizzes.answer(round, correct, settings);
        if (next == null) {
            unlock(R.string.quiz_completed);
            return;
        }

        savingRound = true;
        int id = connection;
        Context context = view.getContext();
        store.saveRound(session.elapsed(), next, saved -> {
            if (id != connection) {
                return;
            }
            savingRound = false;
            if (!Boolean.TRUE.equals(saved)) {
                Toast.makeText(context, R.string.quiz_save_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            round = next;
            if (overlay != null && pinPad == null) {
                if (correct || view.getParent() != overlay) {
                    showQuiz(correct ? overlay.getContext().getString(R.string.answer_correct) : null);
                } else {
                    view.showWrongAnswer(round.remaining());
                }
            }
        });
    }

    private void showParentPin() {
        if (overlay == null || round == null || savingRound) {
            return;
        }
        Context context = overlay.getContext();
        pinPad = PinPad.authenticate(context, store, context.getString(R.string.parent_unlock),
                () -> unlock(R.string.parent_unlocked), this::showQuiz);
        replaceOverlayContent(pinPad);
        pinPad.focusKey();
    }

    private void replaceOverlayContent(View view) {
        overlay.removeAllViews();
        overlay.addView(view, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void hideOverlay() {
        if (overlay != null) {
            FrameLayout previous = overlay;
            overlay = null;
            pinPad = null;
            try {
                windowManager.removeViewImmediate(previous);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Quiz window was already removed", e);
            }
        }
    }

    private void unlock(@StringRes int feedback) {
        if (savingRound || round == null || overlay == null) {
            return;
        }
        savingRound = true;
        int id = connection;
        Context context = overlay.getContext();
        store.unlock(saved -> {
            if (id != connection) {
                return;
            }
            savingRound = false;
            if (!Boolean.TRUE.equals(saved)) {
                Toast.makeText(context, R.string.unlock_save_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            round = null;
            session = new WatchSession(0);
            lastCheckpoint = SystemClock.uptimeMillis();
            hideOverlay();
            releasePlayback();
            Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show();
            handler.post(refreshWindows);
        });
    }
}
