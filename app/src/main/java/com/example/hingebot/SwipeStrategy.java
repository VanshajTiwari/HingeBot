package com.example.hingebot;

/**
 * Strategy/Behavioral mode for the HingeBot swipe automation engine.
 */
public enum SwipeStrategy {
    /** Generates cycles where Left swipes (Rejections) > Right swipes (Likes). e.g., 1-4 Likes / 6-9 Passes per 10. */
    MORE_REJECTS("More Passes (Selective)"),

    /** Generates cycles where Right swipes (Likes) > Left swipes (Rejections). e.g., 6-9 Likes / 1-4 Passes per 10. */
    MORE_LIKES("More Likes (Generous)"),

    /** Generates balanced cycles (5 Likes / 5 Passes per 10). */
    BALANCED("Balanced (50/50)");

    private final String displayName;

    SwipeStrategy(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
