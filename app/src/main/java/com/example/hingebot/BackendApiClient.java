package com.example.hingebot;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Java implementation of the HingeBot Backend Client matching:
 * - PUT  /api/v1/preferences/:deviceId
 * - POST /api/v1/analysis/evaluate
 * - Device registration & session lifecycle endpoints
 */
public class BackendApiClient {

    private static final String TAG = "BackendApiClient";
    private static final int DEFAULT_TIMEOUT_MS  = 8000;
    private static final int EVALUATE_TIMEOUT_MS = 25000;
    private static final int MAX_PROMPTS_JSON_CHARS = 11500; // backend limit is 12,000 chars

    private static final ExecutorService apiExecutor       = Executors.newCachedThreadPool();
    private static final ExecutorService heartbeatExecutor = Executors.newSingleThreadExecutor();

    public interface ApiCallback {
        void onSuccess(String responseJson);
        void onError(String errorMessage);
    }

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String errorMessage);
    }

    public static String buildEndpointUrl(String rawBaseUrl, String rawPath) {
        String base = rawBaseUrl != null ? rawBaseUrl.trim() : "";
        int baseLen = base.length();
        while (baseLen > 0 && base.charAt(baseLen - 1) == '/') {
            baseLen--;
        }
        String cleanBase = base.substring(0, baseLen);

        String path = rawPath != null ? rawPath.trim() : "";
        int pathStart = 0;
        int pathLen = path.length();
        while (pathStart < pathLen && path.charAt(pathStart) == '/') {
            pathStart++;
        }
        String cleanPath = path.substring(pathStart);

        return cleanPath.isEmpty() ? cleanBase : cleanBase + "/" + cleanPath;
    }

    public static boolean is404Error(String errorMessage) {
        if (errorMessage == null) return false;
        String upper = errorMessage.toUpperCase(Locale.US);
        return upper.contains("404") || upper.contains("NOT FOUND");
    }

    // ── 1. User Login ─────────────────────────────────────────────────────────

    public static void login(Context context, String username, String password, ApiCallback callback) {
        apiExecutor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("username", username);
                json.put("password", password);

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/users/login");
                sendPostRequest(endpoint, json, false, context, DEFAULT_TIMEOUT_MS, new ApiCallback() {
                    @Override
                    public void onSuccess(String responseJson) {
                        AuthManager auth = new AuthManager(context);
                        auth.setUsername(username);
                        registerDevice(context, null); // Automatically register device after login
                        if (callback != null) callback.onSuccess(responseJson);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (callback != null) callback.onError(errorMessage);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error in login", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    // ── User Register ─────────────────────────────────────────────────────────

    public static void register(Context context, String name, String username, String password, ApiCallback callback) {
        registerUser(context, username, password, callback);
    }

    public static void registerUser(Context context, String username, String password, ApiCallback callback) {
        apiExecutor.execute(() -> {
            try {
                JSONObject json = new JSONObject();
                json.put("username", username);
                json.put("password", password);

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/users/register");
                sendPostRequest(endpoint, json, false, context, DEFAULT_TIMEOUT_MS, new ApiCallback() {
                    @Override
                    public void onSuccess(String responseJson) {
                        AuthManager auth = new AuthManager(context);
                        auth.setUsername(username);
                        registerDevice(context, null);
                        if (callback != null) callback.onSuccess(responseJson);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (callback != null) callback.onError(errorMessage);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error in registerUser", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    // ── 2. Register Device ────────────────────────────────────────────────────

    public static void registerDevice(Context context, ApiCallback callback) {
        apiExecutor.execute(() -> {
            try {
                AuthManager auth = new AuthManager(context);
                String deviceId = auth.getDeviceId();
                String username = auth.getUsername();

                JSONObject json = new JSONObject();
                json.put("deviceId", deviceId);
                json.put("username", username != null ? username : "");
                json.put("name", Build.MANUFACTURER + " " + Build.MODEL);
                json.put("model", Build.MODEL);
                json.put("androidVersion", Build.VERSION.RELEASE);
                json.put("appVersion", "1.0.0");

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/devices/register");
                sendPostRequest(endpoint, json, false, context, DEFAULT_TIMEOUT_MS, new ApiCallback() {
                    @Override
                    public void onSuccess(String responseJson) {
                        try {
                            JSONObject root = new JSONObject(responseJson);
                            String token = "";
                            if (root.has("data")) {
                                JSONObject data = root.optJSONObject("data");
                                if (data != null) token = data.optString("apiToken", "");
                            }
                            if (token.isEmpty()) {
                                token = root.optString("apiToken", root.optString("token", "registered"));
                            }
                            auth.setApiToken(token);
                            Log.i(TAG, "Device registered successfully. apiToken saved.");
                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing device register response", e);
                        }
                        if (callback != null) callback.onSuccess(responseJson);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        Log.e(TAG, "Device registration failed: " + errorMessage);
                        if (callback != null) callback.onError(errorMessage);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error in registerDevice", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    // ── 3. Save / Update Preferences (PUT /api/v1/preferences/:deviceId) ─────

    public static void updatePreferences(Context context, UserPreferencesManager prefs, ApiCallback callback) {
        if (context == null || prefs == null) {
            if (callback != null) callback.onError("Context or preferences missing");
            return;
        }
        apiExecutor.execute(() -> {
            try {
                AuthManager auth = new AuthManager(context);
                String token = auth.getApiToken();
                if (token == null || token.trim().isEmpty()) {
                    // Register device first so x-api-token is populated
                    registerDevice(context, new ApiCallback() {
                        @Override
                        public void onSuccess(String responseJson) {
                            sendPreferencesPut(context, prefs, callback);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            // Still attempt PUT with x-device-id fallback
                            sendPreferencesPut(context, prefs, callback);
                        }
                    });
                } else {
                    sendPreferencesPut(context, prefs, callback);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error updating preferences", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    private static void sendPreferencesPut(Context context, UserPreferencesManager prefs, ApiCallback callback) {
        sendPreferencesPut(context, prefs, true, callback);
    }

    private static void sendPreferencesPut(Context context, UserPreferencesManager prefs, boolean allowRetryOn404, ApiCallback callback) {
        try {
            AuthManager auth = new AuthManager(context);
            String deviceId = auth.getDeviceId();
            JSONObject payload = buildPreferencesPayload(prefs);

            String baseUrl = AppConfig.getBackendBaseUrl(context);
            String primaryEndpoint = buildEndpointUrl(baseUrl, "/preferences/me");
            sendRequest("PUT", primaryEndpoint, payload, true, context, DEFAULT_TIMEOUT_MS, new ApiCallback() {
                @Override
                public void onSuccess(String responseJson) {
                    if (callback != null) callback.onSuccess(responseJson);
                }

                @Override
                public void onError(String primaryErr) {
                    String fallbackEndpoint = buildEndpointUrl(baseUrl, "/preferences/" + Uri.encode(deviceId));
                    sendRequest("PUT", fallbackEndpoint, payload, true, context, DEFAULT_TIMEOUT_MS, new ApiCallback() {
                        @Override
                        public void onSuccess(String responseJson) {
                            if (callback != null) callback.onSuccess(responseJson);
                        }

                        @Override
                        public void onError(String fallbackErr) {
                            if (allowRetryOn404 && context != null && is404Error(fallbackErr)) {
                                Log.i(TAG, "PUT preferences returned 404. Registering device first and retrying PUT preferences.");
                                registerDevice(context, new ApiCallback() {
                                    @Override
                                    public void onSuccess(String regResp) {
                                        sendPreferencesPut(context, prefs, false, callback);
                                    }

                                    @Override
                                    public void onError(String regErr) {
                                        if (callback != null) callback.onError(fallbackErr);
                                    }
                                });
                                return;
                            }
                            if (callback != null) callback.onError(fallbackErr);
                        }
                    });
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in sendPreferencesPut", e);
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    static JSONObject buildPreferencesPayload(UserPreferencesManager prefs) throws JSONException {
        JSONObject payload = new JSONObject();

        JSONObject ageRange = new JSONObject();
        ageRange.put("min", prefs.getMinAge());
        ageRange.put("max", prefs.getMaxAge());
        payload.put("ageRange", ageRange);

        JSONObject heightRange = new JSONObject();
        heightRange.put("minInches", prefs.getMinHeightInches());
        heightRange.put("maxInches", prefs.getMaxHeightInches());
        payload.put("heightRange", heightRange);

        JSONObject habits = new JSONObject();
        habits.put("smokingDealbreakers", toJsonArray(prefs.getSmokingDealbreakersList()));
        habits.put("drugsDealbreakers", toJsonArray(prefs.getDrugsDealbreakersList()));
        habits.put("alcoholDealbreakers", toJsonArray(prefs.getAlcoholDealbreakersList()));
        payload.put("habits", habits);

        payload.put("promptKeywords", toJsonArray(prefs.getPromptKeywordsList()));
        payload.put("personaStyle", prefs.getPersonaStyle());
        payload.put("useKeywordPrefs", prefs.isKeywordPrefEnabled());
        payload.put("minScore", prefs.getMinScore());
        payload.put("minScorePercent", prefs.getMinScorePercent());
        return payload;
    }

    private static JSONArray toJsonArray(List<String> items) {
        JSONArray arr = new JSONArray();
        if (items != null) {
            for (String item : items) {
                if (item != null && !item.trim().isEmpty()) {
                    arr.put(item.trim());
                }
            }
        }
        return arr;
    }

    // ── 4. Heartbeat Sync ─────────────────────────────────────────────────────

    public static void sendHeartbeat(Context context, String sessionId, SessionState state,
                                     int rightCount, int leftCount, int totalCount, long durationSeconds) {
        heartbeatExecutor.execute(() -> {
            try {
                AuthManager auth = new AuthManager(context);
                JSONObject json = new JSONObject();
                json.put("sessionId", sessionId != null ? sessionId : "sess_" + System.currentTimeMillis());
                json.put("deviceId", auth.getDeviceId());
                json.put("state", state != null ? state.name() : "RUNNING");
                json.put("rightCount", rightCount);
                json.put("leftCount", leftCount);
                json.put("totalCount", totalCount);
                json.put("durationSeconds", durationSeconds);

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/sessions/heartbeat");
                sendPostRequest(endpoint, json, true, context, DEFAULT_TIMEOUT_MS, null);
            } catch (Exception e) {
                Log.e(TAG, "Error sending heartbeat", e);
            }
        });
    }

    // ── 5. Start and Stop Session Hooks ───────────────────────────────────────

    public static void startSession(Context context, String sessionId, ApiCallback callback) {
        apiExecutor.execute(() -> {
            try {
                AuthManager auth = new AuthManager(context);
                JSONObject json = new JSONObject();
                json.put("sessionId", sessionId);
                json.put("deviceId", auth.getDeviceId());

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/sessions/start");
                sendPostRequest(endpoint, json, true, context, DEFAULT_TIMEOUT_MS, callback);
            } catch (Exception e) {
                Log.e(TAG, "Error starting session", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    public static void stopSession(Context context, String sessionId, String stopReason, long durationSeconds, ApiCallback callback) {
        apiExecutor.execute(() -> {
            try {
                AuthManager auth = new AuthManager(context);
                JSONObject json = new JSONObject();
                json.put("sessionId", sessionId);
                json.put("deviceId", auth.getDeviceId());
                json.put("stopReason", stopReason != null ? stopReason : "MANUAL_STOP");
                json.put("durationSeconds", durationSeconds);

                String baseUrl = AppConfig.getBackendBaseUrl(context);
                String endpoint = buildEndpointUrl(baseUrl, "/sessions/stop");
                sendPostRequest(endpoint, json, true, context, DEFAULT_TIMEOUT_MS, callback);
            } catch (Exception e) {
                Log.e(TAG, "Error stopping session", e);
                if (callback != null) callback.onError(e.getMessage());
            }
        });
    }

    // ── 6. Profile Evaluation API (POST /api/v1/analysis/evaluate) ────────────

    public static void evaluateProfile(ProfileTextData data, Callback<SwipeDecision> callback) {
        evaluateProfile(HingeAutomationService.getInstance(), null, null, data, callback);
    }

    public static void evaluateProfile(Context context, ProfileTextData data, Callback<SwipeDecision> callback) {
        evaluateProfile(context, null, null, data, callback);
    }

    public static void evaluateProfile(Context context, String sessionId, String hingeProfileId,
                                       ProfileTextData data, Callback<SwipeDecision> callback) {
        apiExecutor.execute(() -> executeEvaluateProfile(context, sessionId, hingeProfileId, data, true, callback));
    }

    private static void executeEvaluateProfile(Context context, String sessionId, String hingeProfileId,
                                               ProfileTextData data, boolean allowPreferenceAutoSeed,
                                               Callback<SwipeDecision> callback) {
        try {
            String deviceId = "unknown-device";
            if (context != null) {
                AuthManager auth = new AuthManager(context);
                String resolved = auth.getDeviceId();
                if (resolved != null && !resolved.trim().isEmpty()) {
                    deviceId = resolved.trim();
                }
            }

            UserPreferencesManager prefs = context != null ? new UserPreferencesManager(context) : null;
            JSONObject json = buildEvaluationPayload(deviceId, sessionId, hingeProfileId, data, prefs);

            String baseUrl = AppConfig.getBackendBaseUrl(context);
            String url = buildEndpointUrl(baseUrl, "/analysis/evaluate");
            sendPostRequest(url, json, true, context, EVALUATE_TIMEOUT_MS, new ApiCallback() {
                @Override
                public void onSuccess(String responseJson) {
                    try {
                        SwipeDecision decision = parseEvaluationResponse(responseJson);
                        if (callback != null) callback.onSuccess(decision);
                    } catch (Exception e) {
                        Log.e(TAG, "Error parsing evaluate response", e);
                        if (callback != null) callback.onError("Parse error: " + e.getMessage());
                    }
                }

                @Override
                public void onError(String errorMessage) {
                    // If backend returns 404 (missing device or missing preferences in backend DB),
                    // register device and auto-sync preferences, then retry evaluation.
                    if (allowPreferenceAutoSeed && context != null && is404Error(errorMessage)) {
                        Log.i(TAG, "Backend returned 404 (missing device/preferences). Registering device, syncing preferences, and retrying evaluation.");
                        registerDevice(context, new ApiCallback() {
                            @Override
                            public void onSuccess(String regResp) {
                                UserPreferencesManager prefs = new UserPreferencesManager(context);
                                updatePreferences(context, prefs, new ApiCallback() {
                                    @Override
                                    public void onSuccess(String prefResp) {
                                        executeEvaluateProfile(context, sessionId, hingeProfileId, data, false, callback);
                                    }

                                    @Override
                                    public void onError(String prefErr) {
                                        if (callback != null) callback.onError(errorMessage + " (pref sync failed: " + prefErr + ")");
                                    }
                                });
                            }

                            @Override
                            public void onError(String regErr) {
                                UserPreferencesManager prefs = new UserPreferencesManager(context);
                                updatePreferences(context, prefs, new ApiCallback() {
                                    @Override
                                    public void onSuccess(String prefResp) {
                                        executeEvaluateProfile(context, sessionId, hingeProfileId, data, false, callback);
                                    }

                                    @Override
                                    public void onError(String prefErr) {
                                        if (callback != null) callback.onError(errorMessage + " (device reg failed: " + regErr + ")");
                                    }
                                });
                            }
                        });
                        return;
                    }
                    if (callback != null) callback.onError(errorMessage);
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in evaluateProfile", e);
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    /**
     * Builds the structured JSON request body required by POST /api/v1/analysis/evaluate.
     */
    static JSONObject buildEvaluationPayload(String deviceId, String sessionId, String hingeProfileId,
                                             ProfileTextData data) throws JSONException {
        return buildEvaluationPayload(deviceId, sessionId, hingeProfileId, data, null);
    }

    static JSONObject buildEvaluationPayload(String deviceId, String sessionId, String hingeProfileId,
                                             ProfileTextData data, UserPreferencesManager prefs) throws JSONException {
        JSONObject payload = new JSONObject();

        String safeDeviceId = (deviceId != null && !deviceId.trim().isEmpty()) ? deviceId.trim() : "unknown-device";
        String safeSessionId = (sessionId != null && !sessionId.trim().isEmpty())
                ? sessionId.trim()
                : "sess_" + System.currentTimeMillis();
        String safeProfileId = (hingeProfileId != null && !hingeProfileId.trim().isEmpty())
                ? hingeProfileId.trim()
                : "hinge_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8);

        payload.put("deviceId", safeDeviceId);
        payload.put("sessionId", safeSessionId);
        payload.put("hingeProfileId", safeProfileId);

        if (prefs != null) {
            payload.put("personaStyle", prefs.getPersonaStyle());
            payload.put("useKeywordPrefs", prefs.isKeywordPrefEnabled());
            payload.put("minScore", prefs.getMinScore());
            payload.put("minScorePercent", prefs.getMinScorePercent());
            if (prefs.isKeywordPrefEnabled() || !prefs.getPromptKeywordsList().isEmpty()) {
                payload.put("promptKeywords", toJsonArray(prefs.getPromptKeywordsList()));
            }
        }

        JSONObject extractedData = new JSONObject();
        if (data != null) {
            if (data.getAge() != null && data.getAge() >= 0) {
                extractedData.put("age", data.getAge());
            }

            String validHeight = ProfileExtractor.normalizeAndValidateHeight(data.getHeight());
            if (validHeight != null && !validHeight.isEmpty()) {
                extractedData.put("height", validHeight);
            }

            JSONObject habits = new JSONObject();
            putHabitIfPresent(habits, "smoking", data.getSmoking());
            putHabitIfPresent(habits, "drugs", data.getDrugs());
            putHabitIfPresent(habits, "alcohol", data.getAlcohol());
            if (habits.length() > 0) {
                extractedData.put("habits", habits);
            }

            JSONArray promptsArr = buildPromptsArray(data);
            if (promptsArr.length() > 0) {
                extractedData.put("prompts", promptsArr);
            }
        }

        payload.put("extractedData", extractedData);
        return payload;
    }

    private static void putHabitIfPresent(JSONObject habits, String key, String value) throws JSONException {
        if (value != null) {
            String trimmed = value.trim().toLowerCase(Locale.US);
            if (!trimmed.isEmpty()) {
                habits.put(key, trimmed);
            }
        }
    }

    private static JSONArray buildPromptsArray(ProfileTextData data) throws JSONException {
        JSONArray promptsArr = new JSONArray();
        List<ProfileTextData.PromptEntry> entries = data.getPromptEntries();

        if (entries != null && !entries.isEmpty()) {
            for (ProfileTextData.PromptEntry entry : entries) {
                if (entry == null) continue;
                Object item;
                if (entry.hasQuestionAndAnswer()) {
                    JSONObject obj = new JSONObject();
                    obj.put("question", entry.getQuestion());
                    obj.put("answer", entry.getAnswer());
                    item = obj;
                } else if (entry.getText() != null && !entry.getText().isEmpty()) {
                    item = entry.getText();
                } else {
                    continue;
                }

                promptsArr.put(item);
                if (promptsArr.toString().length() > MAX_PROMPTS_JSON_CHARS) {
                    promptsArr.remove(promptsArr.length() - 1);
                    break;
                }
            }
        } else if (data.getPrompts() != null) {
            for (String p : data.getPrompts()) {
                if (p == null || p.trim().isEmpty()) continue;
                promptsArr.put(p.trim());
                if (promptsArr.toString().length() > MAX_PROMPTS_JSON_CHARS) {
                    promptsArr.remove(promptsArr.length() - 1);
                    break;
                }
            }
        }

        return promptsArr;
    }

    /**
     * Parses the JSON response from POST /api/v1/analysis/evaluate.
     */
    static SwipeDecision parseEvaluationResponse(String responseJson) throws JSONException {
        JSONObject root = new JSONObject(responseJson);
        JSONObject targetObj = root;
        if (root.has("data")) {
            JSONObject dataObj = root.optJSONObject("data");
            if (dataObj != null) {
                targetObj = dataObj;
            }
        }

        String rawDecision = targetObj.optString("decision", targetObj.optString("action", "RIGHT"));
        if (rawDecision == null || rawDecision.trim().isEmpty()) rawDecision = "RIGHT";

        double score = targetObj.optDouble("score", targetObj.optDouble("confidence", 0.0));
        String analysisId = targetObj.optString("analysisId", "");
        if (analysisId == null) analysisId = "";

        String matchMode = targetObj.optString("matchMode", "");
        if (matchMode == null) matchMode = "";

        String comment = targetObj.optString("comment", targetObj.optString("suggestedComment", targetObj.optString("generatedComment", "")));
        if (comment == null) comment = "";

        String persona = targetObj.optString("persona", targetObj.optString("detectedPersona", targetObj.optString("personaType", "")));
        if (persona == null) persona = "";

        if (UserPreferencesManager.isFillerComment(comment)) {
            comment = "";
        }

        String reason = "";
        JSONArray reasonsArr = targetObj.optJSONArray("reasons");
        if (reasonsArr != null && reasonsArr.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < reasonsArr.length(); i++) {
                String r = reasonsArr.optString(i, "").trim();
                if (!r.isEmpty()) {
                    if (sb.length() > 0) sb.append("; ");
                    sb.append(r);
                }
            }
            reason = sb.toString();
        }
        if (reason.isEmpty()) {
            reason = targetObj.optString("reason", targetObj.optString("message", "API Evaluation"));
        }

        SwipeDirection direction = SwipeDirection.RIGHT;
        String upper = rawDecision.toUpperCase(Locale.US);
        if (upper.contains("LEFT") || upper.contains("SKIP") || upper.contains("PASS") || upper.contains("REJECT")) {
            direction = SwipeDirection.LEFT;
        }

        return new SwipeDecision(direction, score, reason, analysisId, matchMode, comment, persona);
    }

    // ── Helper HTTP Request with Headers ──────────────────────────────────────

    private static void sendPostRequest(String endpointUrl, JSONObject jsonPayload, boolean requireAuth,
                                        Context context, int timeoutMs, ApiCallback callback) {
        sendRequest("POST", endpointUrl, jsonPayload, requireAuth, context, timeoutMs, callback);
    }

    private static void sendRequest(String method, String endpointUrl, JSONObject jsonPayload, boolean requireAuth,
                                    Context context, int timeoutMs, ApiCallback callback) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpointUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");

            if (context != null) {
                AuthManager auth = new AuthManager(context);
                conn.setRequestProperty("x-device-id", auth.getDeviceId());
                if (requireAuth) {
                    String token = auth.getApiToken();
                    if (token != null && !token.isEmpty()) {
                        conn.setRequestProperty("x-api-token", token);
                        conn.setRequestProperty("Authorization", "Bearer " + token);
                    }
                }
            }

            conn.setConnectTimeout(DEFAULT_TIMEOUT_MS);
            conn.setReadTimeout(timeoutMs);
            conn.setDoOutput(true);

            byte[] input = jsonPayload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(input, 0, input.length);
            }

            int responseCode = conn.getResponseCode();
            Log.d(TAG, method + " " + endpointUrl + " -> Response Code: " + responseCode);

            InputStream stream = responseCode >= 200 && responseCode < 300
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            StringBuilder response = new StringBuilder();
            if (stream != null) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        response.append(line.trim());
                    }
                }
            }

            String responseStr = response.toString();
            if (responseCode >= 200 && responseCode < 300) {
                if (callback != null) callback.onSuccess(responseStr);
            } else {
                if (callback != null) callback.onError("HTTP " + responseCode + ": " + responseStr);
            }
        } catch (Exception e) {
            Log.w(TAG, "Backend request failed (" + method + " " + endpointUrl + "): " + e.getMessage());
            if (callback != null) callback.onError(e.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
