package com.example.hingebot;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class PreferenceActivity extends AppCompatActivity {

    private EditText etMinAge, etMaxAge;
    private EditText etMinHeight, etMaxHeight;
    private EditText etMinScore;
    private EditText etRequiredKeywords;
    private EditText etSmokingDealbreakers, etDrugsDealbreakers, etAlcoholDealbreakers;
    private EditText etMaxLikes, etMaxSwipes;
    private SwitchMaterial switchAutoComment;
    private SwitchMaterial switchKeywordPrefs;
    private android.widget.AutoCompleteTextView actvPersonaStyle;
    private EditText etCustomComment;
    private MaterialButtonToggleGroup toggleGroupSmoking;
    private MaterialButtonToggleGroup toggleGroupDrugs;
    private MaterialButtonToggleGroup toggleGroupAlcohol;
    private Button btnSavePreferences, btnResetDefaults;

    private UserPreferencesManager prefsManager;
    private boolean suppressToggleAutoFill = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_preferences);

        prefsManager = new UserPreferencesManager(this);

        bindViews();
        setupPersonaDropdown();
        setupNavigation();
        setupHabitToggles();
        loadPreferences();

        btnSavePreferences.setOnClickListener(v -> savePreferences());
        btnResetDefaults.setOnClickListener(v -> {
            prefsManager.resetToDefaults();
            loadPreferences();
            syncPreferencesToBackend("Preferences reset & synced to backend!");
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_preferences);
    }

    private void bindViews() {
        etMinAge              = findViewById(R.id.etMinAge);
        etMaxAge              = findViewById(R.id.etMaxAge);
        etMinHeight           = findViewById(R.id.etMinHeight);
        etMaxHeight           = findViewById(R.id.etMaxHeight);
        etMinScore            = findViewById(R.id.etMinScore);
        etRequiredKeywords    = findViewById(R.id.etRequiredKeywords);
        etSmokingDealbreakers = findViewById(R.id.etSmokingDealbreakers);
        etDrugsDealbreakers   = findViewById(R.id.etDrugsDealbreakers);
        etAlcoholDealbreakers = findViewById(R.id.etAlcoholDealbreakers);
        etMaxLikes            = findViewById(R.id.etMaxLikes);
        etMaxSwipes           = findViewById(R.id.etMaxSwipes);
        switchAutoComment     = findViewById(R.id.switchAutoComment);
        switchKeywordPrefs    = findViewById(R.id.switchKeywordPrefs);
        actvPersonaStyle      = findViewById(R.id.actvPersonaStyle);
        etCustomComment       = findViewById(R.id.etCustomComment);
        toggleGroupSmoking    = findViewById(R.id.toggleGroupSmoking);
        toggleGroupDrugs      = findViewById(R.id.toggleGroupDrugs);
        toggleGroupAlcohol    = findViewById(R.id.toggleGroupAlcohol);
        btnSavePreferences    = findViewById(R.id.btnSavePreferences);
        btnResetDefaults      = findViewById(R.id.btnResetDefaults);
    }

    private void setupPersonaDropdown() {
        String[] styles = getResources().getStringArray(R.array.persona_styles_array);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, styles);
        actvPersonaStyle.setAdapter(adapter);
    }

    private void setupHabitToggles() {
        toggleGroupSmoking.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || suppressToggleAutoFill) return;
            etSmokingDealbreakers.setText(checkedId == R.id.btnSmokingNo
                    ? UserPreferencesManager.DEFAULT_SMOKING_DEALBREAKERS_NO : "");
        });

        toggleGroupDrugs.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || suppressToggleAutoFill) return;
            etDrugsDealbreakers.setText(checkedId == R.id.btnDrugsNo
                    ? UserPreferencesManager.DEFAULT_DRUGS_DEALBREAKERS_NO : "");
        });

        toggleGroupAlcohol.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || suppressToggleAutoFill) return;
            if (checkedId == R.id.btnAlcoholNo) {
                etAlcoholDealbreakers.setText(UserPreferencesManager.DEFAULT_ALCOHOL_DEALBREAKERS_NO);
            } else if (checkedId == R.id.btnAlcoholNoHeavy) {
                etAlcoholDealbreakers.setText(UserPreferencesManager.DEFAULT_ALCOHOL_DEALBREAKERS_NO_HEAVY);
            } else {
                etAlcoholDealbreakers.setText("");
            }
        });
    }

    private void loadPreferences() {
        suppressToggleAutoFill = true;
        try {
            etMinAge.setText(String.valueOf(prefsManager.getMinAge()));
            etMaxAge.setText(String.valueOf(prefsManager.getMaxAge()));
            etMinHeight.setText(prefsManager.getMinHeight());
            etMaxHeight.setText(prefsManager.getMaxHeight());
            if (etMinScore != null) {
                etMinScore.setText(String.valueOf(prefsManager.getMinScorePercent()));
            }
            etRequiredKeywords.setText(prefsManager.getRequiredKeywords());
            etSmokingDealbreakers.setText(prefsManager.getSmokingDealbreakers());
            etDrugsDealbreakers.setText(prefsManager.getDrugsDealbreakers());
            etAlcoholDealbreakers.setText(prefsManager.getAlcoholDealbreakers());
            etMaxLikes.setText(String.valueOf(prefsManager.getMaxLikes()));
            etMaxSwipes.setText(String.valueOf(prefsManager.getMaxSwipes()));
            switchAutoComment.setChecked(prefsManager.isAutoCommentEnabled());
            switchKeywordPrefs.setChecked(prefsManager.isKeywordPrefEnabled());
            actvPersonaStyle.setText(getPersonaDisplayFromConstant(prefsManager.getPersonaStyle()), false);
            etCustomComment.setText(prefsManager.getCustomCommentText());

            if (UserPreferencesManager.HABIT_NO.equalsIgnoreCase(prefsManager.getSmokingPref())) {
                toggleGroupSmoking.check(R.id.btnSmokingNo);
            } else {
                toggleGroupSmoking.check(R.id.btnSmokingAny);
            }

            if (UserPreferencesManager.HABIT_NO.equalsIgnoreCase(prefsManager.getDrugsPref())) {
                toggleGroupDrugs.check(R.id.btnDrugsNo);
            } else {
                toggleGroupDrugs.check(R.id.btnDrugsAny);
            }

            String alcohol = prefsManager.getAlcoholPref();
            if (UserPreferencesManager.HABIT_NO.equalsIgnoreCase(alcohol)) {
                toggleGroupAlcohol.check(R.id.btnAlcoholNo);
            } else if (UserPreferencesManager.HABIT_NO_HEAVY.equalsIgnoreCase(alcohol)) {
                toggleGroupAlcohol.check(R.id.btnAlcoholNoHeavy);
            } else {
                toggleGroupAlcohol.check(R.id.btnAlcoholAny);
            }
        } finally {
            suppressToggleAutoFill = false;
        }
    }

    private void savePreferences() {
        try {
            int minAge = Integer.parseInt(etMinAge.getText().toString().trim());
            int maxAge = Integer.parseInt(etMaxAge.getText().toString().trim());
            int maxLikes = Integer.parseInt(etMaxLikes.getText().toString().trim());
            int maxSwipes = Integer.parseInt(etMaxSwipes.getText().toString().trim());

            if (minAge < 18 || maxAge < minAge) {
                Toast.makeText(this, "Please enter a valid age range (Min >= 18)", Toast.LENGTH_SHORT).show();
                return;
            }

            String minHeightStr = etMinHeight.getText().toString().trim();
            String maxHeightStr = etMaxHeight.getText().toString().trim();
            Integer minHeightIn = ProfileExtractor.parseHeightToInches(minHeightStr);
            Integer maxHeightIn = ProfileExtractor.parseHeightToInches(maxHeightStr);
            if (minHeightIn == null || maxHeightIn == null || maxHeightIn < minHeightIn) {
                Toast.makeText(this, "Enter valid height range (e.g. 5'0\" to 6'3\" or 60 to 75)", Toast.LENGTH_LONG).show();
                return;
            }

            int minScore = 60;
            if (etMinScore != null) {
                try {
                    minScore = Integer.parseInt(etMinScore.getText().toString().trim());
                    if (minScore < 0 || minScore > 100) {
                        Toast.makeText(this, "Please enter a valid score threshold between 0 and 100%", Toast.LENGTH_SHORT).show();
                        return;
                    }
                } catch (NumberFormatException ignored) {
                    Toast.makeText(this, "Please enter a valid numeric score threshold", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            prefsManager.setMinAge(minAge);
            prefsManager.setMaxAge(maxAge);
            prefsManager.setMinHeight(minHeightStr);
            prefsManager.setMaxHeight(maxHeightStr);
            prefsManager.setMinScorePercent(minScore);
            prefsManager.setMaxLikes(maxLikes);
            prefsManager.setMaxSwipes(maxSwipes);
            prefsManager.setRequiredKeywords(etRequiredKeywords.getText().toString().trim());
            prefsManager.setSmokingDealbreakers(etSmokingDealbreakers.getText().toString().trim());
            prefsManager.setDrugsDealbreakers(etDrugsDealbreakers.getText().toString().trim());
            prefsManager.setAlcoholDealbreakers(etAlcoholDealbreakers.getText().toString().trim());
            prefsManager.setAutoCommentEnabled(switchAutoComment.isChecked());
            prefsManager.setKeywordPrefEnabled(switchKeywordPrefs.isChecked());
            prefsManager.setPersonaStyle(getPersonaConstantFromDisplay(actvPersonaStyle.getText().toString()));
            prefsManager.setCustomCommentText(etCustomComment.getText().toString().trim());

            prefsManager.setSmokingPref(toggleGroupSmoking.getCheckedButtonId() == R.id.btnSmokingNo
                    ? UserPreferencesManager.HABIT_NO : UserPreferencesManager.HABIT_ANY);
            prefsManager.setDrugsPref(toggleGroupDrugs.getCheckedButtonId() == R.id.btnDrugsNo
                    ? UserPreferencesManager.HABIT_NO : UserPreferencesManager.HABIT_ANY);

            int alcoholId = toggleGroupAlcohol.getCheckedButtonId();
            if (alcoholId == R.id.btnAlcoholNo) {
                prefsManager.setAlcoholPref(UserPreferencesManager.HABIT_NO);
            } else if (alcoholId == R.id.btnAlcoholNoHeavy) {
                prefsManager.setAlcoholPref(UserPreferencesManager.HABIT_NO_HEAVY);
            } else {
                prefsManager.setAlcoholPref(UserPreferencesManager.HABIT_ANY);
            }

            syncPreferencesToBackend("Preferences saved & synced to backend!");
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Please enter valid numeric values", Toast.LENGTH_SHORT).show();
        }
    }

    private void syncPreferencesToBackend(String successMessage) {
        btnSavePreferences.setEnabled(false);
        btnSavePreferences.setText("Syncing...");

        BackendApiClient.updatePreferences(this, prefsManager, new BackendApiClient.ApiCallback() {
            @Override
            public void onSuccess(String responseJson) {
                runOnUiThread(() -> {
                    btnSavePreferences.setEnabled(true);
                    btnSavePreferences.setText("Save Preferences");
                    Toast.makeText(PreferenceActivity.this, successMessage, Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onError(String errorMessage) {
                runOnUiThread(() -> {
                    btnSavePreferences.setEnabled(true);
                    btnSavePreferences.setText("Save Preferences");
                    Toast.makeText(PreferenceActivity.this,
                            "Saved locally (Backend sync failed: " + errorMessage + ")",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void setupNavigation() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavigation);
        bottomNav.setSelectedItemId(R.id.nav_preferences);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_dashboard) {
                Intent dashIntent = new Intent(this, MainActivity.class);
                dashIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(dashIntent);
                finish();
                return true;
            } else if (itemId == R.id.nav_preferences) {
                return true;
            } else if (itemId == R.id.nav_logs) {
                startActivity(new Intent(this, LogHistoryActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }

    private String getPersonaDisplayFromConstant(String constant) {
        if (UserPreferencesManager.PERSONA_JOLLY.equalsIgnoreCase(constant)) return "Jolly & Playful";
        if (UserPreferencesManager.PERSONA_ADVENTUROUS.equalsIgnoreCase(constant)) return "Adventurous & Energetic";
        if (UserPreferencesManager.PERSONA_WITTY.equalsIgnoreCase(constant)) return "Witty & Sarcastic";
        if (UserPreferencesManager.PERSONA_CHILL.equalsIgnoreCase(constant)) return "Chill & Relaxed";
        if (UserPreferencesManager.PERSONA_INTELLECTUAL.equalsIgnoreCase(constant)) return "Intellectual & Thoughtful";
        if (UserPreferencesManager.PERSONA_CUSTOM.equalsIgnoreCase(constant)) return "Custom Template";
        return "Auto Detect (AI Prompt Persona)";
    }

    private String getPersonaConstantFromDisplay(String display) {
        if (display == null) return UserPreferencesManager.PERSONA_AUTO;
        if (display.contains("Jolly")) return UserPreferencesManager.PERSONA_JOLLY;
        if (display.contains("Adventurous")) return UserPreferencesManager.PERSONA_ADVENTUROUS;
        if (display.contains("Witty")) return UserPreferencesManager.PERSONA_WITTY;
        if (display.contains("Chill")) return UserPreferencesManager.PERSONA_CHILL;
        if (display.contains("Intellectual")) return UserPreferencesManager.PERSONA_INTELLECTUAL;
        if (display.contains("Custom")) return UserPreferencesManager.PERSONA_CUSTOM;
        return UserPreferencesManager.PERSONA_AUTO;
    }
}
