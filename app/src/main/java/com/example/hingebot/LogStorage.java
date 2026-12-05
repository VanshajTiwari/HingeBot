package com.example.hingebot;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Thread-safe persistent storage for {@link SessionEvent} log entries.
 */
public class LogStorage {

    private static final String PREF_NAME  = "hingebot_log_storage";
    private static final String KEY_LOGS   = "logs_json_array";
    private static final int    MAX_LOGS   = 1000;

    private static LogStorage instance;
    private final SharedPreferences prefs;

    private LogStorage(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized LogStorage getInstance(Context context) {
        if (instance == null) {
            instance = new LogStorage(context);
        }
        return instance;
    }

    public synchronized void addLog(SessionEvent event) {
        if (event == null) return;
        List<SessionEvent> logs = getLogs();
        if (logs.size() >= MAX_LOGS) {
            logs.remove(0); // drop oldest
        }
        logs.add(event);
        saveLogs(logs);
    }

    public synchronized List<SessionEvent> getLogs() {
        List<SessionEvent> list = new ArrayList<>();
        String jsonStr = prefs.getString(KEY_LOGS, "[]");
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                long timestamp = obj.optLong("timestamp", System.currentTimeMillis());
                String typeStr = obj.optString("type", SessionEvent.Type.SESSION_STARTED.name());
                String detail  = obj.optString("detail", "");

                SessionEvent.Type type;
                try {
                    type = SessionEvent.Type.valueOf(typeStr);
                } catch (IllegalArgumentException e) {
                    type = SessionEvent.Type.SESSION_STARTED;
                }
                list.add(new SessionEvent(timestamp, type, detail));
            }
        } catch (JSONException e) {
            // Return empty list on parse error
        }
        return list;
    }

    public synchronized void saveLogs(List<SessionEvent> logs) {
        JSONArray arr = new JSONArray();
        if (logs != null) {
            for (SessionEvent event : logs) {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("timestamp", event.getTimestampMs());
                    obj.put("type", event.getType().name());
                    obj.put("detail", event.getDetail());
                    arr.put(obj);
                } catch (JSONException ignored) {}
            }
        }
        prefs.edit().putString(KEY_LOGS, arr.toString()).apply();
    }

    public synchronized void clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply();
    }
}
