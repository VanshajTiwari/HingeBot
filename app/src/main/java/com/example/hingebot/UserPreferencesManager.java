package com.example.hingebot;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Manages user preference criteria and automation settings.
 * Persists user filters, caps, auto-comment rules, and backend matching preferences.
 */
public class UserPreferencesManager {

    private static final String PREF_NAME = "hingebot_user_preferences";

    // Keys
    private static final String KEY_MIN_AGE              = "pref_min_age";
    private static final String KEY_MAX_AGE              = "pref_max_age";
    private static final String KEY_MIN_HEIGHT           = "pref_min_height";
    private static final String KEY_MAX_HEIGHT           = "pref_max_height";
    private static final String KEY_SMOKING_PREF         = "pref_smoking";
    private static final String KEY_ALCOHOL_PREF         = "pref_alcohol";
    private static final String KEY_DRUGS_PREF           = "pref_drugs";
    private static final String KEY_SMOKING_DEALBREAKERS = "pref_smoking_dealbreakers";
    private static final String KEY_DRUGS_DEALBREAKERS   = "pref_drugs_dealbreakers";
    private static final String KEY_ALCOHOL_DEALBREAKERS = "pref_alcohol_dealbreakers";
    private static final String KEY_REQUIRED_KEYWORDS    = "pref_required_keywords";
    private static final String KEY_EXCLUDED_KEYWORDS    = "pref_excluded_keywords";
    private static final String KEY_MAX_LIKES            = "pref_max_likes";
    private static final String KEY_MAX_SWIPES           = "pref_max_swipes";
    private static final String KEY_STEP_SPEED           = "pref_step_speed";
    private static final String KEY_AUTO_COMMENT         = "pref_auto_comment";
    private static final String KEY_COMMENT_TEXT         = "pref_comment_text";
    private static final String KEY_STRATEGY             = "pref_swipe_strategy";
    private static final String KEY_PERSONA_STYLE        = "pref_persona_style";
    private static final String KEY_USE_KEYWORD_PREFS    = "pref_use_keyword_prefs";
    private static final String KEY_MIN_SCORE            = "pref_min_score";

    // Habit Options Constants
    public static final String HABIT_ANY      = "ANY";
    public static final String HABIT_NO_HEAVY = "NO_HEAVY";
    public static final String HABIT_NO       = "NO";
    public static final String HABIT_YES      = "YES";

    // Persona Options Constants
    public static final String PERSONA_AUTO         = "AUTO";
    public static final String PERSONA_JOLLY        = "JOLLY";
    public static final String PERSONA_ADVENTUROUS  = "ADVENTUROUS";
    public static final String PERSONA_WITTY        = "WITTY";
    public static final String PERSONA_CHILL        = "CHILL";
    public static final String PERSONA_INTELLECTUAL = "INTELLECTUAL";
    public static final String PERSONA_CUSTOM       = "CUSTOM";

    // Default Dealbreakers
    public static final String DEFAULT_SMOKING_DEALBREAKERS_NO       = "yes, sometimes, daily, often, trying to quit";
    public static final String DEFAULT_DRUGS_DEALBREAKERS_NO         = "yes, sometimes, daily, often";
    public static final String DEFAULT_ALCOHOL_DEALBREAKERS_NO_HEAVY = "heavily, often, daily";
    public static final String DEFAULT_ALCOHOL_DEALBREAKERS_NO       = "yes, socially, sometimes, often, heavily, daily";

    // Speed Options Constants
    public static final String SPEED_FAST     = "FAST";
    public static final String SPEED_BALANCED = "BALANCED";
    public static final String SPEED_RELAXED  = "RELAXED";

    private final SharedPreferences prefs;

    public UserPreferencesManager(Context context) {
        this.prefs = context != null
                ? context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                : null;
    }

    // Age Range
    public int getMinAge() { return prefs.getInt(KEY_MIN_AGE, 18); }
    public void setMinAge(int minAge) { prefs.edit().putInt(KEY_MIN_AGE, minAge).apply(); }

    public int getMaxAge() { return prefs.getInt(KEY_MAX_AGE, 99); }
    public void setMaxAge(int maxAge) { prefs.edit().putInt(KEY_MAX_AGE, maxAge).apply(); }

    // Height Range (supports "5'0\"" or "60" or "165 cm")
    public String getMinHeight() { return prefs.getString(KEY_MIN_HEIGHT, "4'0\""); }
    public void setMinHeight(String minHeight) { prefs.edit().putString(KEY_MIN_HEIGHT, minHeight).apply(); }

    public String getMaxHeight() { return prefs.getString(KEY_MAX_HEIGHT, "7'0\""); }
    public void setMaxHeight(String maxHeight) { prefs.edit().putString(KEY_MAX_HEIGHT, maxHeight).apply(); }

    public int getMinHeightInches() {
        Integer parsed = ProfileExtractor.parseHeightToInches(getMinHeight());
        return parsed != null ? parsed : 48;
    }

    public int getMaxHeightInches() {
        Integer parsed = ProfileExtractor.parseHeightToInches(getMaxHeight());
        return parsed != null ? parsed : 84;
    }

    // Habits
    public String getSmokingPref() { return prefs.getString(KEY_SMOKING_PREF, HABIT_ANY); }
    public void setSmokingPref(String pref) { prefs.edit().putString(KEY_SMOKING_PREF, pref).apply(); }

    public String getAlcoholPref() { return prefs.getString(KEY_ALCOHOL_PREF, HABIT_ANY); }
    public void setAlcoholPref(String pref) { prefs.edit().putString(KEY_ALCOHOL_PREF, pref).apply(); }

    public String getDrugsPref() { return prefs.getString(KEY_DRUGS_PREF, HABIT_ANY); }
    public void setDrugsPref(String pref) { prefs.edit().putString(KEY_DRUGS_PREF, pref).apply(); }

    // Habit Dealbreakers
    public String getSmokingDealbreakers() {
        if (prefs.contains(KEY_SMOKING_DEALBREAKERS)) {
            return prefs.getString(KEY_SMOKING_DEALBREAKERS, "");
        }
        return HABIT_NO.equalsIgnoreCase(getSmokingPref()) ? DEFAULT_SMOKING_DEALBREAKERS_NO : "";
    }
    public void setSmokingDealbreakers(String dealbreakers) {
        prefs.edit().putString(KEY_SMOKING_DEALBREAKERS, dealbreakers != null ? dealbreakers.trim() : "").apply();
    }

    public String getDrugsDealbreakers() {
        if (prefs.contains(KEY_DRUGS_DEALBREAKERS)) {
            return prefs.getString(KEY_DRUGS_DEALBREAKERS, "");
        }
        return HABIT_NO.equalsIgnoreCase(getDrugsPref()) ? DEFAULT_DRUGS_DEALBREAKERS_NO : "";
    }
    public void setDrugsDealbreakers(String dealbreakers) {
        prefs.edit().putString(KEY_DRUGS_DEALBREAKERS, dealbreakers != null ? dealbreakers.trim() : "").apply();
    }

    public String getAlcoholDealbreakers() {
        if (prefs.contains(KEY_ALCOHOL_DEALBREAKERS)) {
            return prefs.getString(KEY_ALCOHOL_DEALBREAKERS, "");
        }
        String pref = getAlcoholPref();
        if (HABIT_NO.equalsIgnoreCase(pref)) return DEFAULT_ALCOHOL_DEALBREAKERS_NO;
        if (HABIT_NO_HEAVY.equalsIgnoreCase(pref)) return DEFAULT_ALCOHOL_DEALBREAKERS_NO_HEAVY;
        return "";
    }
    public void setAlcoholDealbreakers(String dealbreakers) {
        prefs.edit().putString(KEY_ALCOHOL_DEALBREAKERS, dealbreakers != null ? dealbreakers.trim() : "").apply();
    }

    public List<String> getSmokingDealbreakersList() { return parseCommaList(getSmokingDealbreakers(), true); }
    public List<String> getDrugsDealbreakersList()   { return parseCommaList(getDrugsDealbreakers(), true); }
    public List<String> getAlcoholDealbreakersList() { return parseCommaList(getAlcoholDealbreakers(), true); }

    // Keywords
    public String getRequiredKeywords() { return prefs.getString(KEY_REQUIRED_KEYWORDS, ""); }
    public void setRequiredKeywords(String keywords) { prefs.edit().putString(KEY_REQUIRED_KEYWORDS, keywords).apply(); }

    public List<String> getPromptKeywordsList() { return parseCommaList(getRequiredKeywords(), false); }

    public String getExcludedKeywords() { return prefs.getString(KEY_EXCLUDED_KEYWORDS, ""); }
    public void setExcludedKeywords(String keywords) { prefs.edit().putString(KEY_EXCLUDED_KEYWORDS, keywords).apply(); }

    private static List<String> parseCommaList(String raw, boolean lowercase) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String item : Arrays.asList(raw.split(","))) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                out.add(lowercase ? trimmed.toLowerCase(Locale.US) : trimmed);
            }
        }
        return out;
    }

    // Limits & Speed
    public int getMaxLikes() { return prefs.getInt(KEY_MAX_LIKES, 15); }
    public void setMaxLikes(int maxLikes) { prefs.edit().putInt(KEY_MAX_LIKES, maxLikes).apply(); }

    public int getMaxSwipes() { return prefs.getInt(KEY_MAX_SWIPES, 50); }
    public void setMaxSwipes(int maxSwipes) { prefs.edit().putInt(KEY_MAX_SWIPES, maxSwipes).apply(); }

    public String getStepSpeed() { return prefs.getString(KEY_STEP_SPEED, SPEED_BALANCED); }
    public void setStepSpeed(String speed) { prefs.edit().putString(KEY_STEP_SPEED, speed).apply(); }

    // Min Score Threshold
    public int getMinScorePercent() {
        return prefs != null ? prefs.getInt(KEY_MIN_SCORE, 60) : 60;
    }

    public void setMinScorePercent(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        if (prefs != null) {
            prefs.edit().putInt(KEY_MIN_SCORE, clamped).apply();
        }
    }

    public double getMinScore() {
        return getMinScorePercent() / 100.0;
    }

    public void setMinScore(double minScore) {
        int percent = (int) Math.round(minScore <= 1.0 ? minScore * 100.0 : minScore);
        setMinScorePercent(percent);
    }

    // Auto-Comment & Persona
    public boolean isAutoCommentEnabled() { return prefs != null && prefs.getBoolean(KEY_AUTO_COMMENT, false); }
    public void setAutoCommentEnabled(boolean enabled) { if (prefs != null) prefs.edit().putBoolean(KEY_AUTO_COMMENT, enabled).apply(); }

    public String getCustomCommentText() { return prefs != null ? prefs.getString(KEY_COMMENT_TEXT, "Love your vibe!") : "Love your vibe!"; }
    public void setCustomCommentText(String text) { if (prefs != null) prefs.edit().putString(KEY_COMMENT_TEXT, text).apply(); }

    public String getPersonaStyle() { return prefs != null ? prefs.getString(KEY_PERSONA_STYLE, PERSONA_AUTO) : PERSONA_AUTO; }
    public void setPersonaStyle(String style) { if (prefs != null) prefs.edit().putString(KEY_PERSONA_STYLE, style != null ? style : PERSONA_AUTO).apply(); }

    public boolean isKeywordPrefEnabled() { return prefs != null && prefs.getBoolean(KEY_USE_KEYWORD_PREFS, false); }
    public void setKeywordPrefEnabled(boolean enabled) { if (prefs != null) prefs.edit().putBoolean(KEY_USE_KEYWORD_PREFS, enabled).apply(); }

    /**
     * Generates a genuine, engaging comment tailored to the profile prompts and persona.
     * Prevents low-effort filler comments like '.', emojis, or single word responses.
     */
    public String generateGenuineComment(ProfileTextData profileData) {
        String style = getPersonaStyle();
        if (PERSONA_CUSTOM.equalsIgnoreCase(style)) {
            String custom = getCustomCommentText();
            if (!isFillerComment(custom)) {
                return custom.trim();
            }
        }

        String detectedPersona = style;
        if (PERSONA_AUTO.equalsIgnoreCase(style) || isFillerComment(style)) {
            detectedPersona = detectPersonaFromProfile(profileData);
        }

        return pickGenuineCommentForPersona(detectedPersona, profileData);
    }

    public static boolean isFillerComment(String text) {
        if (text == null) return true;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return true;
        if (trimmed.length() <= 2) return true;
        // Check if only emojis or symbols like "."
        String nonWordOrEmoji = trimmed.replaceAll("[\\p{Punct}\\p{So}\\p{Cn}\\s]", "");
        if (nonWordOrEmoji.isEmpty()) return true;
        String lower = trimmed.toLowerCase(Locale.US);
        return lower.equals("hi") || lower.equals("hey") || lower.equals("nice")
                || lower.equals("cool") || lower.equals("...") || lower.equals("smh");
    }

    public String detectPersonaFromProfile(ProfileTextData profileData) {
        if (profileData == null) return PERSONA_CHILL;
        StringBuilder sb = new StringBuilder();
        if (profileData.getPrompts() != null) {
            for (String p : profileData.getPrompts()) {
                if (p != null) sb.append(" ").append(p.toLowerCase(Locale.US));
            }
        }
        String fullText = sb.toString();

        if (containsAny(fullText, "hike", "hiking", "travel", "climb", "camping", "outdoors", "surf", "mountains", "trip", "road trip", "explore", "ski", "snowboard")) {
            return PERSONA_ADVENTUROUS;
        }
        if (containsAny(fullText, "joke", "funny", "laugh", "meme", "silly", "pun", "standup", "comedy", "mischief")) {
            return PERSONA_JOLLY;
        }
        if (containsAny(fullText, "sarcasm", "banter", "witty", "debate", "ironic", "trouble", "coffee", "roast")) {
            return PERSONA_WITTY;
        }
        if (containsAny(fullText, "philosophy", "reading", "science", "art", "museum", "history", "podcast", "chess", "coding")) {
            return PERSONA_INTELLECTUAL;
        }
        return PERSONA_CHILL;
    }

    private boolean containsAny(String source, String... keywords) {
        for (String kw : keywords) {
            if (source.contains(kw)) return true;
        }
        return false;
    }

    public String pickGenuineCommentForPersona(String persona, ProfileTextData profileData) {
        String answer = null;
        if (profileData != null && profileData.getPromptEntries() != null && !profileData.getPromptEntries().isEmpty()) {
            ProfileTextData.PromptEntry entry = profileData.getPromptEntries().get(0);
            answer = entry.getAnswer();
        }

        if (PERSONA_ADVENTUROUS.equalsIgnoreCase(persona)) {
            if (answer != null && !answer.trim().isEmpty()) {
                return "That sounds like an awesome adventure! What's been your favorite spot so far?";
            }
            return "Love how active and adventurous you are! Where was this photo taken?";
        } else if (PERSONA_JOLLY.equalsIgnoreCase(persona)) {
            if (answer != null && !answer.trim().isEmpty()) {
                return "This genuinely made me smile! You seem like such a fun person to be around.";
            }
            return "Okay, this prompt wins! You definitely know how to bring great energy.";
        } else if (PERSONA_WITTY.equalsIgnoreCase(persona)) {
            if (answer != null && !answer.trim().isEmpty()) {
                return "Bold statement! I feel like there's a great story behind this one.";
            }
            return "Challenge accepted! Let's see if you can back that up over coffee.";
        } else if (PERSONA_INTELLECTUAL.equalsIgnoreCase(persona)) {
            if (answer != null && !answer.trim().isEmpty()) {
                return "This is really thoughtful! I'd love to hear your take on it.";
            }
            return "Fascinating perspective! What got you interested in that?";
        } else { // CHILL
            if (answer != null && !answer.trim().isEmpty()) {
                return "Love this vibe so much. What's your go-to way to unwind on a weekend?";
            }
            return "Such a great, relaxed vibe! What's your go-to weekend playlist or movie?";
        }
    }

    // Strategy
    public SwipeStrategy getSwipeStrategy() {
        String name = prefs.getString(KEY_STRATEGY, SwipeStrategy.MORE_REJECTS.name());
        try {
            return SwipeStrategy.valueOf(name);
        } catch (IllegalArgumentException e) {
            return SwipeStrategy.MORE_REJECTS;
        }
    }
    public void setSwipeStrategy(SwipeStrategy strategy) {
        if (strategy != null) {
            prefs.edit().putString(KEY_STRATEGY, strategy.name()).apply();
        }
    }

    public void resetToDefaults() {
        prefs.edit().clear().apply();
    }
}
