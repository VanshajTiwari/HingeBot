package com.example.hingebot;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;
import java.util.Random;

/**
 * Dedicated Profile Scroll & Gesture Helper.
 *
 * <p>Encapsulates screen scrolling mechanics, complete-profile scanning scrolls
 * (including horizontal vitals-strip scanning for Height/Habits),
 * random up/down idle browsing while the backend evaluates a profile, and
 * optional node-level scroll fallback actions.</p>
 */
public class ProfileScrollHelper {

    private static final String TAG = "ProfileScrollHelper";

    // ── Default Gesture Scroll Timing ─────────────────────────────────────────
    public static final long DEFAULT_SCROLL_DURATION_MS = 400;
    public static final long DEFAULT_SCROLL_SETTLE_MS   = 750;

    // ── Complete Profile Browse Settings ──────────────────────────────────────
    private static final int  MIN_COMPLETE_PROFILE_SCROLLS = 3;
    private static final int  MAX_COMPLETE_PROFILE_SCROLLS = 7;
    private static final long COMPLETE_SCROLL_MIN_MS       = 360;
    private static final long COMPLETE_SCROLL_MAX_MS       = 500;
    private static final long COMPLETE_SCROLL_SETTLE_MS    = 650;
    private static final long COMPLETE_STEP_PAUSE_MIN_MS   = 220;
    private static final long COMPLETE_STEP_PAUSE_MAX_MS   = 420;
    private static final long VITALS_HORIZONTAL_SETTLE_MS  = 500;

    // ── Idle Random Up/Down Scroll Settings (while waiting on backend) ────────
    private static final long IDLE_SCROLL_MIN_MS           = 340;
    private static final long IDLE_SCROLL_MAX_MS           = 620;
    private static final long IDLE_PAUSE_MIN_MS            = 300;
    private static final long IDLE_PAUSE_MAX_MS            = 750;
    private static final long IDLE_STOP_SETTLE_MS          = 180;

    // ── Screen ratios for profile down-scroll ─────────────────────────────────
    private static final float CENTER_X_RATIO = 0.50f;
    private static final float START_Y_RATIO  = 0.72f;
    private static final float END_Y_RATIO    = 0.30f;

    // ── Screen ratios for profile up-scroll ───────────────────────────────────
    private static final float UP_START_Y_RATIO = 0.34f;
    private static final float UP_END_Y_RATIO   = 0.70f;

    private final AccessibilityService service;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random   = new Random();

    private int browseGeneration = 0;
    private int idleGeneration   = 0;
    private boolean idleScrollingActive = false;
    private boolean gestureInFlight     = false;
    private boolean scannedVitalsBar    = false;
    private int relativeScrollDepth     = 4;
    private Runnable pendingIdleStopCallback = null;

    public interface ScrollCompletionCallback {
        void onScrollCompleted();
    }

    public interface RootNodeProvider {
        AccessibilityNodeInfo getRootNode();
    }

    public interface StateActiveCheck {
        boolean isStateActive();
    }

    public interface ProfileBrowseCallback {
        void onProgressUpdate(String statusMessage);
        void onProfileExtracted(ProfileTextData accumulatedData);
    }

    public ProfileScrollHelper(AccessibilityService service) {
        this.service = service;
    }

    /**
     * Cancels all pending browse and idle scroll operations.
     */
    public void cancel() {
        browseGeneration++;
        idleGeneration++;
        idleScrollingActive = false;
        pendingIdleStopCallback = null;
        handler.removeCallbacksAndMessages(null);
    }

    /**
     * Performs a human-like smooth profile scroll down gesture.
     */
    public void scrollDown(int sw, int sh) {
        scrollDown(sw, sh, DEFAULT_SCROLL_DURATION_MS, null);
    }

    /**
     * Performs a human-like smooth profile scroll down gesture with custom duration.
     */
    public void scrollDown(int sw, int sh, long durationMs) {
        scrollDown(sw, sh, durationMs, null);
    }

    /**
     * Performs a human-like smooth profile scroll down gesture and notifies when complete.
     */
    public void scrollDown(int sw, int sh, long durationMs, ScrollCompletionCallback callback) {
        dispatchScrollGesture(sw, sh, CENTER_X_RATIO, START_Y_RATIO, END_Y_RATIO, durationMs, DEFAULT_SCROLL_SETTLE_MS, callback);
    }

    /**
     * Performs a human-like smooth profile scroll up gesture and notifies when complete.
     */
    public void scrollUp(int sw, int sh, long durationMs, ScrollCompletionCallback callback) {
        dispatchScrollGesture(sw, sh, CENTER_X_RATIO, UP_START_Y_RATIO, UP_END_Y_RATIO, durationMs, DEFAULT_SCROLL_SETTLE_MS, callback);
    }

    private void dispatchScrollGesture(int sw, int sh, float xRatio, float startYRatio, float endYRatio,
                                       long durationMs, long settleMs, ScrollCompletionCallback callback) {
        if (sw <= 0 || sh <= 0 || service == null) {
            if (callback != null) callback.onScrollCompleted();
            return;
        }

        dispatchLineGesture(sw * xRatio, sh * startYRatio, sw * xRatio, sh * endYRatio,
                durationMs, settleMs, callback);
    }

    private void dispatchLineGesture(float startX, float startY, float endX, float endY,
                                     long durationMs, long settleMs, ScrollCompletionCallback callback) {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            if (callback != null) callback.onScrollCompleted();
            return;
        }

        Path scrollPath = new Path();
        scrollPath.moveTo(startX, startY);
        scrollPath.lineTo(endX, endY);

        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(scrollPath, 0, durationMs))
                .build();

        gestureInFlight = true;
        AccessibilityService.GestureResultCallback resultCallback = new AccessibilityService.GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                gestureInFlight = false;
                if (settleMs > 0) {
                    handler.postDelayed(() -> {
                        if (callback != null) callback.onScrollCompleted();
                    }, settleMs);
                } else if (callback != null) {
                    callback.onScrollCompleted();
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                gestureInFlight = false;
                if (callback != null) {
                    handler.post(callback::onScrollCompleted);
                }
            }
        };

        boolean dispatched = service.dispatchGesture(gesture, resultCallback, handler);
        if (!dispatched) {
            gestureInFlight = false;
            Log.w(TAG, "Scroll gesture could not be dispatched.");
            if (callback != null) callback.onScrollCompleted();
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  1. Complete Profile Scroll & Extraction
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Scrolls the complete Hinge profile from top to bottom (and scans the horizontal
     * vitals bar when visible to capture Height/Habits) before invoking
     * {@link ProfileBrowseCallback#onProfileExtracted(ProfileTextData)}.
     */
    public void browseAndExtractProfile(AccessibilityNodeInfo initialRoot,
                                        DisplayMetrics dm,
                                        RootNodeProvider rootProvider,
                                        StateActiveCheck activeCheck,
                                        ProfileBrowseCallback callback) {
        final int token = ++browseGeneration;
        final ProfileTextData accumulatedData = new ProfileTextData();
        String initialFingerprint = "";
        scannedVitalsBar = false;

        if (initialRoot != null) {
            accumulatedData.mergeFrom(ProfileExtractor.extractProfileData(initialRoot));
            initialFingerprint = ProfileExtractor.computeViewportFingerprint(initialRoot);
        }

        final int sw = dm != null ? dm.widthPixels : 1080;
        final int sh = dm != null ? dm.heightPixels : 1920;
        relativeScrollDepth = 0;

        performCompleteScrollStep(token, 0, sw, sh, initialFingerprint, 0,
                accumulatedData, rootProvider, activeCheck, callback);
    }

    private void performCompleteScrollStep(int token,
                                           int currentScroll,
                                           int sw,
                                           int sh,
                                           String prevFingerprint,
                                           int unchangedCount,
                                           ProfileTextData accumulatedData,
                                           RootNodeProvider rootProvider,
                                           StateActiveCheck activeCheck,
                                           ProfileBrowseCallback callback) {
        if (token != browseGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
            return;
        }

        if (currentScroll >= MAX_COMPLETE_PROFILE_SCROLLS) {
            Log.i(TAG, "Complete profile scan finished (max scrolls " + MAX_COMPLETE_PROFILE_SCROLLS + " reached).");
            if (callback != null) callback.onProfileExtracted(accumulatedData);
            return;
        }

        if (callback != null) {
            callback.onProgressUpdate("Scanning full profile (" + (currentScroll + 1) + ") & collecting text…");
        }

        long duration = randomBetween(COMPLETE_SCROLL_MIN_MS, COMPLETE_SCROLL_MAX_MS);
        float xJitter = 0.46f + random.nextFloat() * 0.08f;

        dispatchScrollGesture(sw, sh, xJitter, START_Y_RATIO, END_Y_RATIO, duration, COMPLETE_SCROLL_SETTLE_MS, () -> {
            if (token != browseGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
                return;
            }

            relativeScrollDepth = Math.min(6, relativeScrollDepth + 1);
            AccessibilityNodeInfo currentRoot = rootProvider != null ? rootProvider.getRootNode() : null;
            String newFingerprint = "";

            if (currentRoot != null) {
                accumulatedData.mergeFrom(ProfileExtractor.extractProfileData(currentRoot));
                newFingerprint = ProfileExtractor.computeViewportFingerprint(currentRoot);
            }

            // If we see the horizontal vitals strip (Age/Gender/Sexuality) and Height/Habits are still missing,
            // swipe that row horizontally to reveal Height, Smoking, Drinking, and Drugs before continuing down.
            if (!scannedVitalsBar && currentRoot != null
                    && (accumulatedData.getHeight() == null || accumulatedData.getSmoking() == null || accumulatedData.getAlcohol() == null)) {
                Integer vitalsY = findVitalsRowCenterY(currentRoot, sh);
                if (vitalsY != null) {
                    scannedVitalsBar = true;
                    final String fpSnapshot = newFingerprint;
                    scanHorizontalVitalsStrip(token, 0, sw, sh, vitalsY, accumulatedData, rootProvider, activeCheck, () -> {
                        continueAfterVerticalExtraction(token, currentScroll, sw, sh,
                                prevFingerprint, fpSnapshot, unchangedCount,
                                accumulatedData, rootProvider, activeCheck, callback);
                    });
                    return;
                }
            }

            continueAfterVerticalExtraction(token, currentScroll, sw, sh,
                    prevFingerprint, newFingerprint, unchangedCount,
                    accumulatedData, rootProvider, activeCheck, callback);
        });
    }

    private void continueAfterVerticalExtraction(int token,
                                                 int currentScroll,
                                                 int sw,
                                                 int sh,
                                                 String prevFingerprint,
                                                 String newFingerprint,
                                                 int unchangedCount,
                                                 ProfileTextData accumulatedData,
                                                 RootNodeProvider rootProvider,
                                                 StateActiveCheck activeCheck,
                                                 ProfileBrowseCallback callback) {
        if (token != browseGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
            return;
        }

        int nextUnchanged = unchangedCount;
        if (!newFingerprint.isEmpty() && newFingerprint.equals(prevFingerprint)) {
            nextUnchanged++;
        } else {
            nextUnchanged = 0;
        }

        // Stop once we have scrolled at least MIN_COMPLETE_PROFILE_SCROLLS and hit 2 consecutive identical screens
        if (currentScroll >= MIN_COMPLETE_PROFILE_SCROLLS && nextUnchanged >= 2) {
            Log.i(TAG, "Bottom of profile detected after " + (currentScroll + 1) + " scroll(s).");
            if (callback != null) callback.onProfileExtracted(accumulatedData);
            return;
        }

        final String fpToPass = !newFingerprint.isEmpty() ? newFingerprint : prevFingerprint;
        final int unchangedToPass = nextUnchanged;
        long pause = randomBetween(COMPLETE_STEP_PAUSE_MIN_MS, COMPLETE_STEP_PAUSE_MAX_MS);

        handler.postDelayed(() -> performCompleteScrollStep(
                token, currentScroll + 1, sw, sh, fpToPass, unchangedToPass,
                accumulatedData, rootProvider, activeCheck, callback), pause);
    }

    private void scanHorizontalVitalsStrip(int token,
                                           int swipeIdx,
                                           int sw,
                                           int sh,
                                           int vitalsY,
                                           ProfileTextData accumulatedData,
                                           RootNodeProvider rootProvider,
                                           StateActiveCheck activeCheck,
                                           Runnable onDone) {
        if (token != browseGeneration || (activeCheck != null && !activeCheck.isStateActive()) || swipeIdx >= 2) {
            onDone.run();
            return;
        }

        Log.d(TAG, "Swiping horizontal vitals bar (" + (swipeIdx + 1) + "/2) at y=" + vitalsY + " to extract Height/Habits.");
        float startX = sw * 0.80f;
        float endX   = sw * 0.20f;
        float safeY  = Math.max(sh * 0.18f, Math.min(sh * 0.82f, vitalsY));

        dispatchLineGesture(startX, safeY, endX, safeY, 320, VITALS_HORIZONTAL_SETTLE_MS, () -> {
            if (token != browseGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
                return;
            }
            if (rootProvider != null) {
                AccessibilityNodeInfo updated = rootProvider.getRootNode();
                if (updated != null) {
                    accumulatedData.mergeFrom(ProfileExtractor.extractProfileData(updated));
                }
            }
            scanHorizontalVitalsStrip(token, swipeIdx + 1, sw, sh, vitalsY,
                    accumulatedData, rootProvider, activeCheck, onDone);
        });
    }

    private Integer findVitalsRowCenterY(AccessibilityNodeInfo node, int sh) {
        if (node == null) return null;

        CharSequence pkg = node.getPackageName();
        if (pkg != null && pkg.toString().toLowerCase(Locale.US).contains("systemui")) {
            return null;
        }

        if (node.isVisibleToUser()) {
            String t = node.getText() != null ? node.getText().toString().trim().toLowerCase(Locale.US) : "";
            String d = node.getContentDescription() != null ? node.getContentDescription().toString().trim().toLowerCase(Locale.US) : "";
            String label = !t.isEmpty() ? t : d;

            if ((label.equals("age") || label.equals("gender") || label.equals("sexuality")
                    || label.equals("woman") || label.equals("man") || label.equals("straight"))
                    && !label.contains("filter")) {
                Rect b = new Rect();
                node.getBoundsInScreen(b);
                int cy = b.centerY();
                if (cy > sh * 0.18f && cy < sh * 0.82f) {
                    return cy;
                }
            }
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            Integer found = findVitalsRowCenterY(node.getChild(i), sh);
            if (found != null) return found;
        }
        return null;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  2. Random Up-and-Down Scrolling While Backend Processes Data
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Continuously scrolls the profile up and down in a random human-like fashion
     * until {@link #stopIdleScrolling(Runnable)} or {@link #cancel()} is called.
     */
    public void startIdleUpDownScrolling(DisplayMetrics dm, StateActiveCheck activeCheck) {
        final int token = ++idleGeneration;
        idleScrollingActive = true;
        pendingIdleStopCallback = null;

        final int sw = dm != null ? dm.widthPixels : 1080;
        final int sh = dm != null ? dm.heightPixels : 1920;

        Log.d(TAG, "Starting random up/down idle scrolling while backend processes profile.");
        scheduleNextIdleScroll(token, sw, sh, activeCheck, 150);
    }

    /**
     * Stops random up/down idle scrolling and invokes {@code onStopped} once any
     * currently in-flight scroll gesture has safely completed.
     */
    public void stopIdleScrolling(Runnable onStopped) {
        idleScrollingActive = false;
        idleGeneration++;

        if (!gestureInFlight) {
            pendingIdleStopCallback = null;
            if (onStopped != null) onStopped.run();
        } else {
            pendingIdleStopCallback = onStopped;
        }
    }

    private void scheduleNextIdleScroll(int token, int sw, int sh, StateActiveCheck activeCheck, long delayMs) {
        handler.postDelayed(() -> performIdleScrollStep(token, sw, sh, activeCheck), delayMs);
    }

    private void performIdleScrollStep(int token, int sw, int sh, StateActiveCheck activeCheck) {
        if (!idleScrollingActive || token != idleGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
            flushPendingIdleStop();
            return;
        }

        // Choose UP or DOWN randomly, gently bounded so we don't keep mashing an edge
        boolean scrollUp;
        if (relativeScrollDepth <= 0) {
            scrollUp = false; // at top -> scroll down
        } else if (relativeScrollDepth >= 6) {
            scrollUp = true;  // at bottom -> scroll up
        } else {
            scrollUp = random.nextBoolean();
        }

        float delta = 0.20f + random.nextFloat() * 0.18f; // 20%..38% of screen
        float startY;
        float endY;
        if (scrollUp) {
            startY = 0.30f + random.nextFloat() * 0.08f;
            endY = Math.min(0.74f, startY + delta);
            relativeScrollDepth = Math.max(0, relativeScrollDepth - 1);
        } else {
            startY = 0.64f + random.nextFloat() * 0.08f;
            endY = Math.max(0.28f, startY - delta);
            relativeScrollDepth = Math.min(6, relativeScrollDepth + 1);
        }

        float xRatio = 0.44f + random.nextFloat() * 0.12f;
        long duration = randomBetween(IDLE_SCROLL_MIN_MS, IDLE_SCROLL_MAX_MS);

        dispatchScrollGesture(sw, sh, xRatio, startY, endY, duration, 0, () -> {
            if (!idleScrollingActive || token != idleGeneration || (activeCheck != null && !activeCheck.isStateActive())) {
                flushPendingIdleStop();
                return;
            }
            long pause = randomBetween(IDLE_PAUSE_MIN_MS, IDLE_PAUSE_MAX_MS);
            scheduleNextIdleScroll(token, sw, sh, activeCheck, pause);
        });
    }

    private void flushPendingIdleStop() {
        Runnable cb = pendingIdleStopCallback;
        pendingIdleStopCallback = null;
        if (cb != null) {
            handler.postDelayed(cb, IDLE_STOP_SETTLE_MS);
        }
    }

    private long randomBetween(long minMs, long maxMs) {
        if (maxMs <= minMs) return minMs;
        return minMs + (long) (random.nextFloat() * (maxMs - minMs));
    }

    /**
     * Performs a node-level scroll forward action if available on a scrollable accessibility node.
     *
     * @param node The node to scroll
     * @return true if ACTION_SCROLL_FORWARD was performed successfully
     */
    public boolean performNodeScrollForward(AccessibilityNodeInfo node) {
        if (node != null && node.isScrollable()) {
            return node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
        }
        return false;
    }

    /**
     * Performs a node-level scroll backward action if available on a scrollable accessibility node.
     *
     * @param node The node to scroll
     * @return true if ACTION_SCROLL_BACKWARD was performed successfully
     */
    public boolean performNodeScrollBackward(AccessibilityNodeInfo node) {
        if (node != null && node.isScrollable()) {
            return node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
        return false;
    }
}
