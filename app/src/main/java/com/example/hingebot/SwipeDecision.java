package com.example.hingebot;

/**
 * Result object returned by the backend profile evaluation API.
 */
public class SwipeDecision {

    private final SwipeDirection decision;
    private final double score;
    private final String reason;
    private final String analysisId;
    private final String matchMode;
    private final String comment;
    private final String persona;

    public SwipeDecision(SwipeDirection decision, double score, String reason) {
        this(decision, score, reason, "", "");
    }

    public SwipeDecision(SwipeDirection decision, double score, String reason, String analysisId, String matchMode) {
        this(decision, score, reason, analysisId, matchMode, "", "");
    }

    public SwipeDecision(SwipeDirection decision, double score, String reason, String analysisId, String matchMode, String comment, String persona) {
        this.decision = decision != null ? decision : SwipeDirection.RIGHT;
        this.score = score;
        this.reason = reason != null ? reason : "";
        this.analysisId = analysisId != null ? analysisId : "";
        this.matchMode = matchMode != null ? matchMode : "";
        this.comment = comment != null ? comment : "";
        this.persona = persona != null ? persona : "";
    }

    public SwipeDirection getDecision() {
        return decision;
    }

    public double getScore() {
        return score;
    }

    public String getReason() {
        return reason;
    }

    public String getAnalysisId() {
        return analysisId;
    }

    public String getMatchMode() {
        return matchMode;
    }

    public String getComment() {
        return comment;
    }

    public String getPersona() {
        return persona;
    }

    public boolean isRight() {
        return decision == SwipeDirection.RIGHT;
    }

    public boolean isLeft() {
        return decision == SwipeDirection.LEFT;
    }

    @Override
    public String toString() {
        return "SwipeDecision{" +
                "decision=" + decision +
                ", score=" + score +
                ", reason='" + reason + '\'' +
                ", analysisId='" + analysisId + '\'' +
                ", matchMode='" + matchMode + '\'' +
                ", comment='" + comment + '\'' +
                ", persona='" + persona + '\'' +
                '}';
    }
}

