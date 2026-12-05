package com.example.hingebot;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.ChipGroup;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class LogHistoryActivity extends AppCompatActivity {

    private TextView tvLogCount;
    private TextView tvEmptyState;
    private EditText etSearchLogs;
    private ImageButton btnClearLogs;
    private ImageButton btnExportLogs;
    private ChipGroup chipGroupFilter;
    private RecyclerView rvLogList;

    private LogAdapter adapter;
    private LogStorage logStorage;
    private List<SessionEvent> allLogs = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_log_history);

        logStorage = LogStorage.getInstance(this);

        bindViews();
        setupRecyclerView();
        setupFiltersAndSearch();
        setupNavigation();
        loadLogs();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadLogs();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_logs);
    }

    private void bindViews() {
        tvLogCount      = findViewById(R.id.tvLogCount);
        tvEmptyState    = findViewById(R.id.tvEmptyState);
        etSearchLogs    = findViewById(R.id.etSearchLogs);
        btnClearLogs    = findViewById(R.id.btnClearLogs);
        btnExportLogs   = findViewById(R.id.btnExportLogs);
        chipGroupFilter = findViewById(R.id.chipGroupFilter);
        rvLogList       = findViewById(R.id.rvLogList);
    }

    private void setupRecyclerView() {
        adapter = new LogAdapter();
        rvLogList.setLayoutManager(new LinearLayoutManager(this));
        rvLogList.setAdapter(adapter);
    }

    private void setupFiltersAndSearch() {
        etSearchLogs.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chipGroupFilter.setOnCheckedChangeListener((group, checkedId) -> applyFilters());

        btnClearLogs.setOnClickListener(v -> {
            logStorage.clearLogs();
            Toast.makeText(this, "Log history cleared", Toast.LENGTH_SHORT).show();
            loadLogs();
        });

        btnExportLogs.setOnClickListener(v -> exportLogs());
    }

    private void loadLogs() {
        allLogs = logStorage.getLogs();
        tvLogCount.setText(allLogs.size() + " events recorded");
        applyFilters();
    }

    private void applyFilters() {
        String searchQuery = etSearchLogs.getText() != null ? etSearchLogs.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        int checkedChipId = chipGroupFilter.getCheckedChipId();

        List<SessionEvent> filtered = new ArrayList<>();

        for (SessionEvent event : allLogs) {
            // Category check
            boolean matchesCategory = true;
            if (checkedChipId == R.id.chipFilterRights) {
                matchesCategory = (event.getType() == SessionEvent.Type.STEP_RIGHT);
            } else if (checkedChipId == R.id.chipFilterLefts) {
                matchesCategory = (event.getType() == SessionEvent.Type.STEP_LEFT);
            } else if (checkedChipId == R.id.chipFilterEvaluations) {
                matchesCategory = (event.getType() == SessionEvent.Type.PROFILE_EVALUATED);
            } else if (checkedChipId == R.id.chipFilterErrors) {
                matchesCategory = (event.getType() == SessionEvent.Type.SESSION_ERROR
                        || event.getType() == SessionEvent.Type.EVALUATION_FAILED
                        || event.getType() == SessionEvent.Type.SESSION_STOPPED);
            }

            // Search query check
            boolean matchesSearch = searchQuery.isEmpty()
                    || event.getDetail().toLowerCase(Locale.ROOT).contains(searchQuery)
                    || event.getType().name().toLowerCase(Locale.ROOT).contains(searchQuery);

            if (matchesCategory && matchesSearch) {
                filtered.add(event);
            }
        }

        adapter.setLogs(filtered);
        if (filtered.isEmpty()) {
            tvEmptyState.setVisibility(View.VISIBLE);
            rvLogList.setVisibility(View.GONE);
        } else {
            tvEmptyState.setVisibility(View.GONE);
            rvLogList.setVisibility(View.VISIBLE);
        }
    }

    private void exportLogs() {
        if (allLogs.isEmpty()) {
            Toast.makeText(this, "No logs available to export!", Toast.LENGTH_SHORT).show();
            return;
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        sb.append("📋 HingeBot Log History Export\n");
        sb.append("═════════════════════════════\n");
        sb.append("Exported: ").append(sdf.format(new Date())).append("\n");
        sb.append("Total Events: ").append(allLogs.size()).append("\n\n");

        for (SessionEvent event : allLogs) {
            sb.append("[").append(sdf.format(new Date(event.getTimestampMs()))).append("] ")
                    .append(event.getType().name()).append(": ")
                    .append(event.getDetail()).append("\n");
        }

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "HingeBot Log Export");
        shareIntent.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(shareIntent, "Export Logs via"));
    }

    private void setupNavigation() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_logs);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_dashboard) {
                Intent dashIntent = new Intent(this, MainActivity.class);
                dashIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(dashIntent);
                finish();
                return true;
            } else if (itemId == R.id.nav_preferences) {
                startActivity(new Intent(this, PreferenceActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_logs) {
                return true;
            } else if (itemId == R.id.nav_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }
}
