package com.example.hingebot;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public class SettingsActivity extends AppCompatActivity {

    private TextView tvAccountName, tvAccountEmail, tvDeviceId;
    private TextView tvApiUrl;
    private Button btnAuthAction;
    private Button btnAccessibilitySettings, btnOverlaySettings, btnToggleFloatingWidget;
    private Button btnTestApi, btnClearData;

    private AuthManager authManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        authManager = new AuthManager(this);

        bindViews();
        setupNavigation();
        loadAccountInfo();

        btnAuthAction.setOnClickListener(v -> handleAuthAction());
        btnAccessibilitySettings.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        btnOverlaySettings.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));

        Button btnSetDevUrl = findViewById(R.id.btnSetDevUrl);
        Button btnSetProdUrl = findViewById(R.id.btnSetProdUrl);

        if (btnSetDevUrl != null) {
            btnSetDevUrl.setOnClickListener(v -> {
                AppConfig.setBackendBaseUrl(this, AppConfig.DEV_BACKEND_URL);
                loadAccountInfo();
                Toast.makeText(this, "Set Backend to Dev: " + AppConfig.DEV_BACKEND_URL, Toast.LENGTH_SHORT).show();
            });
        }

        if (btnSetProdUrl != null) {
            btnSetProdUrl.setOnClickListener(v -> {
                AppConfig.setBackendBaseUrl(this, AppConfig.PROD_BACKEND_URL);
                loadAccountInfo();
                Toast.makeText(this, "Set Backend to Prod: " + AppConfig.PROD_BACKEND_URL, Toast.LENGTH_SHORT).show();
            });
        }

        btnToggleFloatingWidget.setOnClickListener(v -> toggleFloatingWidget());
        btnTestApi.setOnClickListener(v -> testApiConnection());
        btnClearData.setOnClickListener(v -> clearAllData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAccountInfo();
        syncOverlayButtonText();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_settings);
    }

    private void bindViews() {
        tvAccountName            = findViewById(R.id.tvAccountName);
        tvAccountEmail           = findViewById(R.id.tvAccountEmail);
        tvDeviceId               = findViewById(R.id.tvDeviceId);
        tvApiUrl                 = findViewById(R.id.tvApiUrl);
        btnAuthAction            = findViewById(R.id.btnAuthAction);
        btnAccessibilitySettings = findViewById(R.id.btnAccessibilitySettings);
        btnOverlaySettings       = findViewById(R.id.btnOverlaySettings);
        btnToggleFloatingWidget  = findViewById(R.id.btnToggleFloatingWidget);
        btnTestApi               = findViewById(R.id.btnTestApi);
        btnClearData             = findViewById(R.id.btnClearData);
    }

    private void loadAccountInfo() {
        if (authManager.isLoggedIn()) {
            tvAccountName.setText("User");
            tvAccountEmail.setText(authManager.getUsername());
            btnAuthAction.setText("Log Out");
        } else {
            tvAccountName.setText("Guest User");
            tvAccountEmail.setText("Not signed in");
            btnAuthAction.setText("Sign In / Register");
        }

        String devId = authManager.getDeviceId();
        tvDeviceId.setText("Device ID: " + (devId.length() > 12 ? devId.substring(0, 12) + "..." : devId));
        tvApiUrl.setText("Base URL: " + AppConfig.getBackendBaseUrl(this));
    }

    private void handleAuthAction() {
        if (authManager.isLoggedIn()) {
            authManager.logout();
            Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show();
            loadAccountInfo();
        } else {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        }
    }

    private void toggleFloatingWidget() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please grant Overlay Permission first!", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }

        Intent intent = new Intent(this, FloatingOverlayService.class);
        if (!FloatingOverlayService.isRunning()) {
            try {
                startService(intent);
                btnToggleFloatingWidget.setText("Hide Floating Widget");
                Toast.makeText(this, "Floating Overlay Widget Active", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Error starting overlay: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        } else {
            stopService(intent);
            btnToggleFloatingWidget.setText("Show Floating Widget");
            Toast.makeText(this, "Floating Overlay Widget Hidden", Toast.LENGTH_SHORT).show();
        }
    }

    private void syncOverlayButtonText() {
        if (btnToggleFloatingWidget == null) return;
        btnToggleFloatingWidget.setText(FloatingOverlayService.isRunning()
                ? "Hide Floating Widget"
                : "Show Floating Widget");
    }

    private void testApiConnection() {
        btnTestApi.setEnabled(false);
        btnTestApi.setText("Testing Connection…");

        BackendApiClient.registerDevice(this, new BackendApiClient.ApiCallback() {
            @Override
            public void onSuccess(String responseJson) {
                runOnUiThread(() -> {
                    btnTestApi.setEnabled(true);
                    btnTestApi.setText("Test Backend Connection");
                    Toast.makeText(SettingsActivity.this, "Backend Connection Successful!", Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    btnTestApi.setEnabled(true);
                    btnTestApi.setText("Test Backend Connection");
                    Toast.makeText(SettingsActivity.this, "Connection Failed: " + errorMessage, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void clearAllData() {
        LogStorage.getInstance(this).clearLogs();
        AppConfig.resetStats(this);
        SessionRepository repo = new SessionRepository(this);
        repo.resetSession();
        Toast.makeText(this, "All logs and session statistics cleared!", Toast.LENGTH_LONG).show();
    }

    private void setupNavigation() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_settings);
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
                startActivity(new Intent(this, LogHistoryActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_settings) {
                return true;
            }
            return false;
        });
    }
}
