package com.example.hingebot;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * RecyclerView Adapter for displaying structured {@link SessionEvent} logs.
 */
public class LogAdapter extends RecyclerView.Adapter<LogAdapter.LogViewHolder> {

    private final List<SessionEvent> logList = new ArrayList<>();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("hh:mm:ss a", Locale.getDefault());

    public void setLogs(List<SessionEvent> events) {
        logList.clear();
        if (events != null) {
            // Newest logs at the top
            for (int i = events.size() - 1; i >= 0; i--) {
                logList.add(events.get(i));
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_log_entry, parent, false);
        return new LogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
        SessionEvent event = logList.get(position);
        holder.bind(event, dateFormat);
    }

    @Override
    public int getItemCount() {
        return logList.size();
    }

    public List<SessionEvent> getDisplayedLogs() {
        return logList;
    }

    static class LogViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvLogTypeBadge;
        private final TextView tvLogTime;
        private final TextView tvLogDetail;

        public LogViewHolder(@NonNull View itemView) {
            super(itemView);
            tvLogTypeBadge = itemView.findViewById(R.id.tvLogTypeBadge);
            tvLogTime      = itemView.findViewById(R.id.tvLogTime);
            tvLogDetail    = itemView.findViewById(R.id.tvLogDetail);
        }

        public void bind(SessionEvent event, SimpleDateFormat dateFormat) {
            tvLogTypeBadge.setText(event.getType().name());
            tvLogTime.setText(dateFormat.format(new Date(event.getTimestampMs())));
            tvLogDetail.setText(event.getDetail());

            // Color coding based on event type
            int badgeColor;
            switch (event.getType()) {
                case STEP_RIGHT:
                case SESSION_STARTED:
                    badgeColor = ContextCompat.getColor(itemView.getContext(), R.color.status_green);
                    break;
                case SESSION_ERROR:
                case EVALUATION_FAILED:
                    badgeColor = ContextCompat.getColor(itemView.getContext(), R.color.status_red);
                    break;
                case PROFILE_EVALUATED:
                    badgeColor = ContextCompat.getColor(itemView.getContext(), R.color.brand_text);
                    break;
                case STEP_LEFT:
                case STEP_SKIPPED:
                    badgeColor = Color.parseColor("#4A5568");
                    break;
                case CAP_REACHED:
                case SESSION_STOPPED:
                default:
                    badgeColor = Color.parseColor("#718096");
                    break;
            }
            ViewCompat.setBackgroundTintList(tvLogTypeBadge, ColorStateList.valueOf(badgeColor));
        }
    }
}
