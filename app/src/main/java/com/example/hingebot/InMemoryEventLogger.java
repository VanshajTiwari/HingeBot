package com.example.hingebot;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thread-safe implementation of {@link IEventLogger}.
 *
 * <p>Supports optional disk persistence via {@link LogStorage} when initialized
 * with an Android {@link Context}, while maintaining no-arg constructor compatibility
 * for unit tests.</p>
 */
public class InMemoryEventLogger implements IEventLogger {

    private static final int MAX_EVENTS = 500;

    private final List<SessionEvent> events = new ArrayList<>();
    private final LogStorage logStorage;

    public InMemoryEventLogger() {
        this.logStorage = null;
    }

    public InMemoryEventLogger(Context context) {
        this.logStorage = context != null ? LogStorage.getInstance(context) : null;
        if (this.logStorage != null) {
            events.addAll(this.logStorage.getLogs());
        }
    }

    @Override
    public synchronized void log(SessionEvent event) {
        if (events.size() >= MAX_EVENTS) {
            events.remove(0); // drop oldest to prevent unbounded growth
        }
        events.add(event);

        if (logStorage != null) {
            logStorage.addLog(event);
        }
    }

    @Override
    public synchronized List<SessionEvent> getEvents() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    @Override
    public synchronized void clear() {
        events.clear();
        if (logStorage != null) {
            logStorage.clearLogs();
        }
    }
}
