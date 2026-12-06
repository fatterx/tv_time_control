// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.platform.accessibility;

import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.RequiresApi;

import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;

import java.util.List;
import java.util.Locale;

final class PlaybackPause {
    private static final String TAG = "TvPlaybackPause";
    private static final String[] PAUSE_SEARCH_TERMS = {
            "暂停", "pause", "一時停止", "일시 중지", "일시 정지", "일시중지", "일시정지",
            "暫停", "ชั่วคราว", "jeda", "पॉज़", "रोकें", "pausa"
    };

    private final AudioManager audio;
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {};
    private Runnable releaseFocus;
    private volatile boolean cancelled;

    PlaybackPause(AudioManager audio) {
        this.audio = audio;
    }

    void pause(String selectedPackage, AccessibilityNodeInfo root) {
        boolean clicked = false;
        if (root != null) {
            try {
                if (!cancelled && TextUtils.equals(root.getPackageName(), selectedPackage)) {
                    for (String term : PAUSE_SEARCH_TERMS) {
                        if (cancelled) {
                            break;
                        }
                        clicked = clickPauseControl(root, term);
                        if (clicked) {
                            break;
                        }
                    }
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to use the player's pause control", e);
            } finally {
                AccessibilityNodes.recycle(root);
            }
        }

        if (cancelled) {
            return;
        }
        if (!clicked) {
            try {
                audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
                audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to send the media pause key", e);
            }
        }
        if (!cancelled && releaseFocus == null) {
            try {
                releaseFocus = Build.VERSION.SDK_INT >= 26 ? requestFocus() : requestLegacyFocus();
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to request audio focus", e);
            }
        }
    }

    void cancel() {
        cancelled = true;
        AppWork.system(() -> {
            release();
            return null;
        }, null);
    }

    @RequiresApi(26)
    private Runnable requestFocus() {
        AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setOnAudioFocusChangeListener(focusListener)
                .build();
        if (audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return () -> audio.abandonAudioFocusRequest(request);
        }
        return null;
    }

    // API 19–25 identify an audio focus request by its listener.
    @SuppressWarnings("deprecation")
    private Runnable requestLegacyFocus() {
        if (audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return () -> audio.abandonAudioFocus(focusListener);
        }
        return null;
    }

    private void release() {
        if (releaseFocus != null) {
            try {
                releaseFocus.run();
            } catch (RuntimeException e) {
                Log.w(TAG, "Unable to release audio focus", e);
            } finally {
                releaseFocus = null;
            }
        }
    }

    private boolean clickPauseControl(AccessibilityNodeInfo root, String search) {
        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(search);
        if (matches == null) {
            return false;
        }
        try {
            for (AccessibilityNodeInfo node : matches) {
                if (cancelled || node == null || !node.isVisibleToUser() || !node.isEnabled()) {
                    continue;
                }
                if ((isPauseLabel(node.getContentDescription(), node.getViewIdResourceName())
                        || isPauseLabel(node.getText(), node.getViewIdResourceName()))
                        && AccessibilityNodes.supportsClick(node)
                        && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true;
                }
            }
            return false;
        } finally {
            for (AccessibilityNodeInfo node : matches) {
                if (node != null) {
                    AccessibilityNodes.recycle(node);
                }
            }
        }
    }

    private static boolean isPauseLabel(CharSequence label, String resourceId) {
        if (label == null) {
            return false;
        }
        String text = label.toString().trim().toLowerCase(Locale.ROOT);
        return switch (text) {
            case "暂停播放", "暂停视频", "暫停播放", "暫停影片", "pause playback", "pause video",
                    "再生を一時停止", "動画を一時停止", "재생 일시 중지", "재생 일시 정지",
                    "재생 일시중지", "재생 일시정지", "หยุดเล่นชั่วคราว", "jeda pemutaran", "jeda main balik",
                    "jeda video", "वीडियो पॉज़ करें", "प्लेबैक पॉज़ करें", "pausar reprodução",
                    "pausar a reprodução", "pausar reproducción", "pausar la reproducción",
                    "pausar vídeo", "pausar o vídeo", "pausar video", "pausar el video" -> true;
            case "暂停", "暫停", "pause", "一時停止", "일시 중지", "일시 정지", "일시중지", "일시정지",
                    "หยุดชั่วคราว", "jeda", "पॉज़", "रोकें", "pausa", "pausar" ->
                    isPlayerControl(resourceId);
            default -> false;
        };
    }

    private static boolean isPlayerControl(String resourceId) {
        if (resourceId == null) {
            return false;
        }
        String id = resourceId.substring(resourceId.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        return id.equals("exo_pause") || id.contains("play_pause") || id.contains("playpause");
    }
}
