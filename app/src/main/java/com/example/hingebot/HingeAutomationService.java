package com.example.hingebot;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityWindowInfo;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * SmartDiscovery Automation Controller Service.
 *
 * <p>Modular AccessibilityService that coordinates automation lifecycle and delegates
 * Right Swipes (Likes) to {@link RightSwipeExecutor} and Left Swipes (Rejections) to {@link LeftSwipeExecutor}.</p>
 */
public class HingeAutomationService extends AccessibilityService implements IAutomationController {

    // ── Broadcast contract ────────────────────────────────────────────────────
    public static final String ACTION_STATUS_UPDATE = "com.example.hingebot.STATUS_UPDATE";
    public static final String EXTRA_STATUS        = "status";
    public static final String EXTRA_RIGHT         = "right";
    public static final String EXTRA_LEFT          = "left";
    public static final String EXTRA_TOTAL         = "total";
    public static final String EXTRA_SESSION_STATE = "session_state";
    // Legacy keys kept for compatibility
    public static final String EXTRA_LIKES  = "likes";
    public static final String EXTRA_SKIPS  = "skips";

    private static final String TAG = "SmartDiscovery";

    // ── Static accessor ───────────────────────────────────────────────────────
    private static HingeAutomationService instance;

    public static HingeAutomationService getInstance() { return instance; }
    public static boolean isServiceEnabled()           { return instance != null; }

    // ── Core objects ──────────────────────────────────────────────────────────
    private AutomationStateMachine stateMachine;
    private InMemoryEventLogger    eventLogger;
    private SessionRepository      sessionRepository;

    private RightSwipeExecutor  rightSwipeExecutor;
    private LeftSwipeExecutor   leftSwipeExecutor;
    private ProfileScrollHelper profileScrollHelper;

    private final Handler handler  = new Handler(Looper.getMainLooper());
    private final Random  random   = new Random();

    private static final int MAX_CONSECUTIVE_LEFT_FAILURES = 5;
    private int consecutiveLeftFailures = 0;

    private static final int MAX_CONSECUTIVE_RIGHT_FAILURES = 6;
    private int consecutiveRightFailures = 0;

    private boolean stepInFlight = false;
    private int stepGeneration = 0;
    private long profileEvalCounter = 0;
    private AccessibilityNodeInfo lastEventRoot = null;
    private String currentSessionId = null;
    private long sessionStartTimestampMs = 0;
    private long lastHeartbeatSentMs = 0;
    private SessionState lastHeartbeatState = null;
    private int lastHeartbeatTotal = -1;

    // ── AccessibilityService lifecycle ────────────────────────────────────────

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;

        eventLogger        = new InMemoryEventLogger(this);
        sessionRepository  = new SessionRepository(this);
        stateMachine       = new AutomationStateMachine(
                SequenceConfig.SEQUENCE,
                SequenceConfig.MAX_RIGHT_ACTIONS,
                SequenceConfig.MAX_TOTAL_ACTIONS,
                eventLogger,
                true);

        rightSwipeExecutor  = new RightSwipeExecutor(this);
        leftSwipeExecutor   = new LeftSwipeExecutor(this);
        profileScrollHelper = new ProfileScrollHelper(this);

        // Register device on service connect
        BackendApiClient.registerDevice(this, null);

        Log.i(TAG, "Service connected — SmartDiscovery ready.");
        broadcastStatus("Ready");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stepGeneration++;
        handler.removeCallbacksAndMessages(null);
        if (profileScrollHelper != null) profileScrollHelper.cancel();
        if (rightSwipeExecutor != null) rightSwipeExecutor.cancel();
        instance = null;
        lastEventRoot = null;
        Log.i(TAG, "Service destroyed.");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event != null) {
            AccessibilityNodeInfo source = event.getSource();
            if (source != null) {
                lastEventRoot = source;
            }
        }
    }

    @Override
    public void onInterrupt() {
        stopAutomation("Service interrupted");
    }

    // ── IAutomationController ─────────────────────────────────────────────────

    @Override
    public void startAutomation() {
        if (!isServiceEnabled()) {
            broadcastStatus("Error: Accessibility service not enabled");
            return;
        }
        if (stateMachine.getState() == SessionState.RUNNING) return; // idempotent

        if (stateMachine.getState() == SessionState.PAUSED) {
            resumeAutomation();
            return;
        }

        stepInFlight = false;
        stepGeneration++;
        consecutiveLeftFailures = 0;
        consecutiveRightFailures = 0;
        profileEvalCounter = 0;
        lastHeartbeatSentMs = 0;
        lastHeartbeatState = null;
        lastHeartbeatTotal = -1;
        currentSessionId = "sess_" + System.currentTimeMillis();
        sessionStartTimestampMs = System.currentTimeMillis();

        SwipeStrategy strategy = sessionRepository.getSwipeStrategy();
        stateMachine.setStrategy(strategy);

        stateMachine.start();
        sessionRepository.resetSession();
        sessionRepository.saveSessionState(SessionState.RUNNING);

        // Checklist Item 5: POST /sessions/start
        BackendApiClient.startSession(this, currentSessionId, null);

        broadcastStatus("Running");
        Log.i(TAG, "Automation started — session: " + currentSessionId);
        scheduleStep(SequenceConfig.INITIAL_DELAY_MS);
    }

    @Override
    public void pauseAutomation() {
        if (!stateMachine.isRunning()) return;
        stepGeneration++;
        handler.removeCallbacksAndMessages(null);
        profileScrollHelper.cancel();
        rightSwipeExecutor.cancel();
        stepInFlight = false;
        stateMachine.pause();
        sessionRepository.saveSessionState(SessionState.PAUSED);
        broadcastStatus("Paused");
        Log.i(TAG, "Automation paused.");
    }

    @Override
    public void resumeAutomation() {
        if (stateMachine.getState() != SessionState.PAUSED) return;
        stateMachine.resume();
        sessionRepository.saveSessionState(SessionState.RUNNING);
        broadcastStatus("Running");
        Log.i(TAG, "Automation resumed.");
        scheduleStep(SequenceConfig.INITIAL_DELAY_MS);
    }

    @Override
    public void stopAutomation(String reason) {
        if (stateMachine.getState() == SessionState.IDLE || stateMachine.getState() == SessionState.STOPPED) return;
        stepGeneration++;
        handler.removeCallbacksAndMessages(null);
        profileScrollHelper.cancel();
        rightSwipeExecutor.cancel();
        stepInFlight = false;
        stateMachine.stop(reason);
        sessionRepository.saveSessionState(SessionState.STOPPED);

        long durationSec = sessionStartTimestampMs > 0 ? (System.currentTimeMillis() - sessionStartTimestampMs) / 1000 : 0;
        String backendReason = "MANUAL_STOP";
        if (reason != null) {
            String lower = reason.toLowerCase(Locale.ROOT);
            if (lower.contains("cap") || lower.contains("limit")) backendReason = "CAP_REACHED";
            else if (lower.contains("daily")) backendReason = "DAILY_LIMIT";
            else if (lower.contains("error") || lower.contains("tries")) backendReason = "ERROR";
        }

        // Checklist Item 5: POST /sessions/stop
        if (currentSessionId != null) {
            BackendApiClient.stopSession(this, currentSessionId, backendReason, durationSec, null);
        }

        broadcastStatus("Stopped: " + reason);
        Log.i(TAG, "Automation stopped — " + reason);
    }

    @Override
    public boolean isAutomationRunning() {
        return stateMachine != null && stateMachine.isRunning();
    }

    // ── Step scheduling ───────────────────────────────────────────────────────

    private void scheduleStep(long delayMs) {
        if (!stateMachine.isRunning() || stepInFlight) return;
        stepInFlight = true;
        handler.postDelayed(this::executeStep, delayMs);
    }

    private void executeStep() {
        stepInFlight = true;

        if (!stateMachine.isRunning()) {
            stepInFlight = false;
            return;
        }

        if (stateMachine.isNextStepBlocked()) {
            stepInFlight = false;
            stopAutomation("Cap reached");
            return;
        }

        AccessibilityNodeInfo root = getBestRootNode();
        if (root == null) {
            stepInFlight = false;
            stateMachine.recordStepSkipped("Root window unavailable");
            scheduleStep(SequenceConfig.RETRY_DELAY_MS);
            return;
        }

        if (findNodeByPhrases(root, List.of("out of likes", "no likes left", "run out of likes", "get more likes")) != null) {
            stepInFlight = false;
            stopAutomation("Daily like limit reached");
            return;
        }

        final int stepToken = ++stepGeneration;
        final String sessionId = currentSessionId != null ? currentSessionId : "sess_" + System.currentTimeMillis();

        // Step 1: Scroll the complete profile and collect all text data before evaluating
        DisplayMetrics dm = getResources().getDisplayMetrics();
        profileScrollHelper.browseAndExtractProfile(
                root,
                dm,
                this::getBestRootNode,
                () -> stateMachine.isRunning() && stepToken == stepGeneration,
                new ProfileScrollHelper.ProfileBrowseCallback() {
                    @Override
                    public void onProgressUpdate(String statusMessage) {
                        if (stateMachine.isRunning() && stepToken == stepGeneration) {
                            broadcastStatus(statusMessage);
                        }
                    }

                    @Override
                    public void onProfileExtracted(ProfileTextData profileData) {
                        if (!stateMachine.isRunning() || stepToken != stepGeneration) {
                            stepInFlight = false;
                            return;
                        }

                        String nameStr = profileData.getName() != null ? profileData.getName() : "Unknown";
                        String hingeProfileId = "hinge_" + sessionId + "_" + (++profileEvalCounter)
                                + "_" + Long.toHexString(System.currentTimeMillis());

                        broadcastStatus("Evaluating " + nameStr + " (browsing while waiting)…");

                        // Step 2: Randomly scroll profile up and down while backend processes the data
                        profileScrollHelper.startIdleUpDownScrolling(
                                dm,
                                () -> stateMachine.isRunning() && stepToken == stepGeneration
                        );

                        // Step 3: Send collected profile data to backend for evaluation
                        BackendApiClient.evaluateProfile(
                                HingeAutomationService.this,
                                sessionId,
                                hingeProfileId,
                                profileData,
                                new BackendApiClient.Callback<SwipeDecision>() {
                                    @Override
                                    public void onSuccess(SwipeDecision decision) {
                                        handler.post(() -> {
                                            if (!stateMachine.isRunning() || stepToken != stepGeneration) {
                                                profileScrollHelper.cancel();
                                                stepInFlight = false;
                                                return;
                                            }

                                            profileScrollHelper.stopIdleScrolling(() -> {
                                                stepInFlight = false;
                                                if (!stateMachine.isRunning() || stepToken != stepGeneration) return;

                                                double rawScore = decision.getScore();
                                                double normalizedScore = rawScore > 1.0 ? rawScore / 100.0 : rawScore;

                                                UserPreferencesManager prefs = new UserPreferencesManager(HingeAutomationService.this);
                                                double minScore = prefs.getMinScore(); // e.g. 0.60
                                                int minScorePercent = prefs.getMinScorePercent();

                                                // Frontend decides based on score threshold (score >= minScore -> RIGHT, score < minScore -> LEFT)
                                                SwipeDirection frontendDecision = (normalizedScore >= minScore)
                                                        ? SwipeDirection.RIGHT : SwipeDirection.LEFT;

                                                eventLogger.log(new SessionEvent(SessionEvent.Type.PROFILE_EVALUATED,
                                                        "Score: " + String.format(Locale.US, "%.2f", normalizedScore)
                                                                + " (Threshold: " + minScorePercent + "%) -> Frontend Decision: " + frontendDecision
                                                                + " (" + decision.getReason() + ")"));

                                                AccessibilityNodeInfo activeRoot = getBestRootNode();
                                                AccessibilityNodeInfo targetRoot = activeRoot != null ? activeRoot : root;

                                                if (frontendDecision == SwipeDirection.LEFT) {
                                                    broadcastStatus("Score (" + Math.round(normalizedScore * 100) + "%) < Threshold (" + minScorePercent + "%) — PASS (" + nameStr + ")…");
                                                    executeLeftStep(targetRoot);
                                                } else {
                                                    broadcastStatus("Score (" + Math.round(normalizedScore * 100) + "%) >= Threshold (" + minScorePercent + "%) — RIGHT (" + nameStr + ")…");
                                                    executeRightStep(targetRoot, decision, profileData);
                                                }
                                            });
                                        });
                                    }

                                    @Override
                                    public void onError(String errorMessage) {
                                        handler.post(() -> {
                                            if (!stateMachine.isRunning() || stepToken != stepGeneration) {
                                                profileScrollHelper.cancel();
                                                stepInFlight = false;
                                                return;
                                            }

                                            profileScrollHelper.stopIdleScrolling(() -> {
                                                stepInFlight = false;
                                                if (!stateMachine.isRunning() || stepToken != stepGeneration) return;

                                                eventLogger.log(new SessionEvent(SessionEvent.Type.EVALUATION_FAILED,
                                                        "API evaluation failed: " + errorMessage + " -> falling back to local strategy"));

                                                SwipeDirection fallbackDir = stateMachine.peekNextDirection();
                                                AccessibilityNodeInfo activeRoot = getBestRootNode();
                                                AccessibilityNodeInfo targetRoot = activeRoot != null ? activeRoot : root;

                                                if (fallbackDir == SwipeDirection.LEFT) {
                                                    broadcastStatus("Fallback: LEFT — Rejecting (" + nameStr + ")…");
                                                    executeLeftStep(targetRoot);
                                                } else {
                                                    broadcastStatus("Fallback: RIGHT — Accepting (" + nameStr + ")…");
                                                    executeRightStep(targetRoot, null, profileData);
                                                }
                                            });
                                        });
                                    }
                                });
                    }
                });
    }

    // ── Delegated Step Execution ──────────────────────────────────────────────

    private void executeRightStep(AccessibilityNodeInfo root) {
        executeRightStep(root, null, null);
    }

    private void executeRightStep(AccessibilityNodeInfo root, SwipeDecision decision, ProfileTextData profileData) {
        Rect screenBounds = getActiveWindowBounds(root);
        broadcastStatus("RIGHT — 1st click (heart) & confirmation…");

        UserPreferencesManager prefs = new UserPreferencesManager(this);
        String commentToSend = null;
        if (prefs.isAutoCommentEnabled()) {
            if (decision != null && decision.getComment() != null && !decision.getComment().trim().isEmpty()) {
                commentToSend = decision.getComment().trim();
            } else {
                commentToSend = prefs.generateGenuineComment(profileData);
            }
        }

        rightSwipeExecutor.execute(root, screenBounds, commentToSend, (success, statusMessage) -> {
            if (success) {
                consecutiveRightFailures = 0;
                stateMachine.recordStepSuccess(SwipeDirection.RIGHT);
                sessionRepository.incrementRightCount();
                broadcastStatus("RIGHT ✓ (" + stateMachine.getRightCount() + " rights)");
            } else {
                // The like was NOT sent: do not advance, so the same profile is retried with RIGHT.
                stateMachine.recordStepSkipped(statusMessage);
                consecutiveRightFailures++;
                if (consecutiveRightFailures >= MAX_CONSECUTIVE_RIGHT_FAILURES) {
                    stopAutomation("Like could not be sent after " + consecutiveRightFailures
                            + " tries - see logcat tag RightSwipeExecutor");
                    return;
                }
                broadcastStatus(statusMessage + " (retry " + consecutiveRightFailures + "/"
                        + MAX_CONSECUTIVE_RIGHT_FAILURES + ")");
            }

            if (stateMachine.isRunning()) {
                scheduleStep(randomDelay());
            } else {
                broadcastStatus("Stopped: " + stateMachine.getState().name());
            }
        });
    }

    private void executeLeftStep(AccessibilityNodeInfo root) {
        Rect screenBounds = getActiveWindowBounds(root);

        broadcastStatus("LEFT — locating X (skip) button…");

        leftSwipeExecutor.execute(root, screenBounds, (success, statusMessage) -> {
            if (success) {
                consecutiveLeftFailures = 0;
                stateMachine.recordStepSuccess(SwipeDirection.LEFT);
                sessionRepository.incrementLeftCount();
                broadcastStatus("LEFT ✓ (" + stateMachine.getLeftCount() + " lefts, total "
                        + stateMachine.getTotalCount() + ")");
            } else {
                stateMachine.recordStepSkipped(statusMessage);
                consecutiveLeftFailures++;
                if (consecutiveLeftFailures >= MAX_CONSECUTIVE_LEFT_FAILURES) {
                    stopAutomation("X button not clickable after " + consecutiveLeftFailures
                            + " tries — see logcat tag LeftSwipeExecutor");
                    return;
                }
                broadcastStatus(statusMessage + " (" + consecutiveLeftFailures + "/"
                        + MAX_CONSECUTIVE_LEFT_FAILURES + ")");
            }

            if (stateMachine.isRunning()) {
                scheduleStep(randomDelay());
            } else {
                broadcastStatus("Stopped: " + stateMachine.getState().name());
            }
        });
    }

    // ── Root Recovery Helper ──────────────────────────────────────────────────

    private AccessibilityNodeInfo getBestRootNode() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) return root;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    if (window != null) {
                        AccessibilityNodeInfo wRoot = window.getRoot();
                        if (wRoot != null) return wRoot;
                    }
                }
            }
        }

        return lastEventRoot;
    }

    private Rect getActiveWindowBounds(AccessibilityNodeInfo root) {
        Rect bounds = new Rect();
        if (root != null) {
            root.getBoundsInScreen(bounds);
        }
        if (bounds.right <= 0 || bounds.bottom <= 0) {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (wm != null) {
                DisplayMetrics dm = new DisplayMetrics();
                wm.getDefaultDisplay().getMetrics(dm);
                bounds.set(0, 0, dm.widthPixels, dm.heightPixels);
            }
        }
        return bounds;
    }

    // ── UI Helpers ────────────────────────────────────────────────────────────

    private AccessibilityNodeInfo findNodeByPhrases(AccessibilityNodeInfo parent, List<String> phrases) {
        if (parent == null) return null;

        CharSequence text = parent.getText();
        CharSequence desc = parent.getContentDescription();
        String viewId     = parent.getViewIdResourceName();

        String t = text != null ? text.toString().toLowerCase(Locale.ROOT) : "";
        String d = desc != null ? desc.toString().toLowerCase(Locale.ROOT) : "";
        String v = viewId != null ? viewId.toLowerCase(Locale.ROOT) : "";

        for (String phrase : phrases) {
            String lower = phrase.toLowerCase(Locale.ROOT);
            if (t.contains(lower) || d.contains(lower) || v.contains(lower)) return parent;
        }

        for (int i = 0; i < parent.getChildCount(); i++) {
            AccessibilityNodeInfo child = parent.getChild(i);
            AccessibilityNodeInfo match = findNodeByPhrases(child, phrases);
            if (match != null) return match;
        }
        return null;
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    private long randomDelay() {
        long range = SequenceConfig.MAX_STEP_DELAY_MS - SequenceConfig.MIN_STEP_DELAY_MS;
        return SequenceConfig.MIN_STEP_DELAY_MS + (long) (random.nextFloat() * range);
    }

    private void broadcastStatus(String status) {
        Intent intent = new Intent(ACTION_STATUS_UPDATE);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_STATUS, status);
        int right = stateMachine != null ? stateMachine.getRightCount() : 0;
        int left  = stateMachine != null ? stateMachine.getLeftCount()  : 0;
        int total = stateMachine != null ? stateMachine.getTotalCount() : 0;
        intent.putExtra(EXTRA_RIGHT, right);
        intent.putExtra(EXTRA_LEFT,  left);
        intent.putExtra(EXTRA_TOTAL, total);
        intent.putExtra(EXTRA_LIKES, right);
        intent.putExtra(EXTRA_SKIPS, left);
        SessionState st = stateMachine != null ? stateMachine.getState() : SessionState.IDLE;
        intent.putExtra(EXTRA_SESSION_STATE, st.name());
        sendBroadcast(intent);

        // Checklist Item 4: POST /sessions/heartbeat (throttled for progress updates, immediate on state/count changes)
        long now = System.currentTimeMillis();
        boolean stateOrCountChanged = (st != lastHeartbeatState) || (total != lastHeartbeatTotal);
        if (currentSessionId != null && (stateOrCountChanged || (now - lastHeartbeatSentMs >= 3000))) {
            lastHeartbeatSentMs = now;
            lastHeartbeatState = st;
            lastHeartbeatTotal = total;
            long durationSec = sessionStartTimestampMs > 0 ? (now - sessionStartTimestampMs) / 1000 : 0;
            BackendApiClient.sendHeartbeat(this, currentSessionId, st, right, left, total, durationSec);
        }
    }
}