package com.example.hingebot;

import org.junit.Test;

import static org.junit.Assert.*;

public class ProfileEvaluationIntegrationTest {

    @Test
    public void testSwipeDecision_properties() {
        SwipeDecision decisionRight = new SwipeDecision(SwipeDirection.RIGHT, 0.95, "Matches interests", "id123", "AI", "Great hiking picture!", "Adventurous");
        assertEquals(SwipeDirection.RIGHT, decisionRight.getDecision());
        assertEquals(0.95, decisionRight.getScore(), 0.001);
        assertEquals("Matches interests", decisionRight.getReason());
        assertEquals("Great hiking picture!", decisionRight.getComment());
        assertEquals("Adventurous", decisionRight.getPersona());
        assertTrue(decisionRight.isRight());
        assertFalse(decisionRight.isLeft());

        SwipeDecision decisionLeft = new SwipeDecision(SwipeDirection.LEFT, 0.20, "Dealbreaker mismatch");
        assertEquals(SwipeDirection.LEFT, decisionLeft.getDecision());
        assertEquals(0.20, decisionLeft.getScore(), 0.001);
        assertEquals("Dealbreaker mismatch", decisionLeft.getReason());
        assertEquals("", decisionLeft.getComment());
        assertEquals("", decisionLeft.getPersona());
        assertFalse(decisionLeft.isRight());
        assertTrue(decisionLeft.isLeft());
    }

    @Test
    public void testFillerCommentDetection() {
        assertTrue(UserPreferencesManager.isFillerComment(null));
        assertTrue(UserPreferencesManager.isFillerComment(""));
        assertTrue(UserPreferencesManager.isFillerComment("."));
        assertTrue(UserPreferencesManager.isFillerComment("😊"));
        assertTrue(UserPreferencesManager.isFillerComment("hi"));
        assertTrue(UserPreferencesManager.isFillerComment("nice"));
        assertTrue(UserPreferencesManager.isFillerComment("..."));

        assertFalse(UserPreferencesManager.isFillerComment("That sounds like an amazing adventure!"));
        assertFalse(UserPreferencesManager.isFillerComment("Love your sense of humor!"));
    }

    @Test
    public void testPersonaDetectionAndGenuineCommentGeneration() {
        ProfileTextData adventurousProfile = new ProfileTextData();
        adventurousProfile.addPromptEntry("My ideal Sunday", "Hiking and mountain climbing in national parks");

        UserPreferencesManager dummyPrefs = new UserPreferencesManager(null) {
            @Override
            public String getPersonaStyle() { return PERSONA_AUTO; }
            @Override
            public String getCustomCommentText() { return ""; }
        };

        assertEquals(UserPreferencesManager.PERSONA_ADVENTUROUS, dummyPrefs.detectPersonaFromProfile(adventurousProfile));
        String advComment = dummyPrefs.generateGenuineComment(adventurousProfile);
        assertFalse(UserPreferencesManager.isFillerComment(advComment));
        assertTrue(advComment.contains("adventure") || advComment.contains("photo") || advComment.contains("spot"));

        ProfileTextData jollyProfile = new ProfileTextData();
        jollyProfile.addPromptEntry("Best joke", "Telling silly comedy memes and laughing out loud");
        assertEquals(UserPreferencesManager.PERSONA_JOLLY, dummyPrefs.detectPersonaFromProfile(jollyProfile));
        String jollyComment = dummyPrefs.generateGenuineComment(jollyProfile);
        assertFalse(UserPreferencesManager.isFillerComment(jollyComment));
        assertTrue(jollyComment.contains("smile") || jollyComment.contains("energy"));
    }

    @Test
    public void testParseEvaluationResponseWithCommentAndPersona() throws Exception {
        String jsonStr = "{\n" +
                "  \"data\": {\n" +
                "    \"decision\": \"RIGHT\",\n" +
                "    \"score\": 0.92,\n" +
                "    \"reason\": \"High compatibility\",\n" +
                "    \"suggestedComment\": \"Love your travel stories! Where was this?\",\n" +
                "    \"detectedPersona\": \"Adventurous\"\n" +
                "  }\n" +
                "}";
        SwipeDecision decision = BackendApiClient.parseEvaluationResponse(jsonStr);
        assertEquals(SwipeDirection.RIGHT, decision.getDecision());
        assertNotNull(decision);
        assertNotNull(decision.getComment());
        assertNotNull(decision.getPersona());
    }

    @Test
    public void testParseEvaluationResponseStripsFillerComments() throws Exception {
        String jsonStr = "{\n" +
                "  \"data\": {\n" +
                "    \"decision\": \"RIGHT\",\n" +
                "    \"score\": 0.80,\n" +
                "    \"reason\": \"Good profile\",\n" +
                "    \"suggestedComment\": \".\"\n" +
                "  }\n" +
                "}";
        SwipeDecision decision = BackendApiClient.parseEvaluationResponse(jsonStr);
        assertEquals("", decision.getComment());
    }

    @Test
    public void testSessionEvent_newTypes() {
        SessionEvent evalEvent = new SessionEvent(SessionEvent.Type.PROFILE_EVALUATED, "Score: 0.85, Decision: RIGHT (Good match)");
        assertEquals(SessionEvent.Type.PROFILE_EVALUATED, evalEvent.getType());
        assertTrue(evalEvent.getDetail().contains("0.85"));

        SessionEvent failEvent = new SessionEvent(SessionEvent.Type.EVALUATION_FAILED, "API evaluation failed: timeout");
        assertEquals(SessionEvent.Type.EVALUATION_FAILED, failEvent.getType());
        assertTrue(failEvent.getDetail().contains("timeout"));
    }

    @Test
    public void testStateMachine_recordStepSuccessWithDirection() {
        InMemoryEventLogger logger = new InMemoryEventLogger();
        SwipeDirection[] seq = new SwipeDirection[]{SwipeDirection.RIGHT, SwipeDirection.LEFT};
        AutomationStateMachine sm = new AutomationStateMachine(seq, 8, 40, logger);

        sm.start();
        assertEquals(0, sm.getRightCount());
        assertEquals(0, sm.getLeftCount());

        // Force a RIGHT decision
        sm.recordStepSuccess(SwipeDirection.RIGHT);
        assertEquals(1, sm.getRightCount());
        assertEquals(0, sm.getLeftCount());

        // Force a LEFT decision
        sm.recordStepSuccess(SwipeDirection.LEFT);
        assertEquals(1, sm.getRightCount());
        assertEquals(1, sm.getLeftCount());
        assertEquals(2, sm.getTotalCount());
    }

    @Test
    public void testProfileTextData_mergeFrom() {
        ProfileTextData topSection = new ProfileTextData();
        topSection.setName("Jane");
        topSection.setAge(26);
        topSection.setHeight("5'10\"");
        topSection.addPrompt("Prompt 1: Coffee lover");

        ProfileTextData bottomSection = new ProfileTextData();
        bottomSection.setSmoking("Never");
        bottomSection.setAlcohol("Socially");
        bottomSection.addPrompt("Prompt 2: Travel addict");

        topSection.mergeFrom(bottomSection);

        assertEquals("Jane", topSection.getName());
        assertEquals(Integer.valueOf(26), topSection.getAge());
        assertEquals("5'10\"", topSection.getHeight());
        assertEquals("Never", topSection.getSmoking());
        assertEquals("Socially", topSection.getAlcohol());
        assertEquals(2, topSection.getPrompts().size());
        assertEquals("Prompt 1: Coffee lover", topSection.getPrompt1());
        assertEquals("Prompt 2: Travel addict", topSection.getPrompt2());
    }

    @Test
    public void testProfileTextData_mergeFromUpgradesPromptEntry() {
        ProfileTextData firstScroll = new ProfileTextData();
        firstScroll.addPrompt("Trail running and live music");

        ProfileTextData secondScroll = new ProfileTextData();
        secondScroll.addPromptEntry("Typical Sunday", "Trail running and live music");

        firstScroll.mergeFrom(secondScroll);

        assertEquals(1, firstScroll.getPrompts().size());
        assertEquals(1, firstScroll.getPromptEntries().size());
        assertTrue(firstScroll.getPromptEntries().get(0).hasQuestionAndAnswer());
        assertEquals("Typical Sunday", firstScroll.getPromptEntries().get(0).getQuestion());
        assertEquals("Trail running and live music", firstScroll.getPromptEntries().get(0).getAnswer());
    }

    @Test
    public void testScoreThresholdConversionAndLogic() {
        int percent = 75;
        double minScore = percent / 100.0;
        assertEquals(0.75, minScore, 0.001);

        double scoreLow = 0.55;
        SwipeDirection decisionLow = (scoreLow >= minScore) ? SwipeDirection.RIGHT : SwipeDirection.LEFT;
        assertEquals(SwipeDirection.LEFT, decisionLow);

        double scoreHigh = 0.85;
        SwipeDirection decisionHigh = (scoreHigh >= minScore) ? SwipeDirection.RIGHT : SwipeDirection.LEFT;
        assertEquals(SwipeDirection.RIGHT, decisionHigh);
    }

    @Test
    public void testBackendEndpointUrlBuildingNoDoubleSlashes() {
        String url1 = BackendApiClient.buildEndpointUrl("http://192.168.1.17:5000/api/v1/", "/analysis/evaluate");
        assertEquals("http://192.168.1.17:5000/api/v1/analysis/evaluate", url1);

        String url2 = BackendApiClient.buildEndpointUrl("http://192.168.1.17:5000/api/v1", "analysis/evaluate");
        assertEquals("http://192.168.1.17:5000/api/v1/analysis/evaluate", url2);

        String url3 = BackendApiClient.buildEndpointUrl("https://smartdiscoverybackend.vercel.app/api/v1//", "//preferences/device123");
        assertEquals("https://smartdiscoverybackend.vercel.app/api/v1/preferences/device123", url3);
    }

    @Test
    public void testAppConfigSanitizeUrl() {
        assertEquals("http://192.168.1.17:5000/api/v1", AppConfig.sanitizeUrl("http://192.168.1.17:5000/api/v1/"));
        assertEquals("http://192.168.1.17:5000/api/v1", AppConfig.sanitizeUrl("http://192.168.1.17:5000"));
        assertEquals("http://192.168.1.17:5000/api/v1", AppConfig.sanitizeUrl("192.168.1.17:5000/"));
    }

    @Test
    public void testIs404ErrorDetection() {
        assertTrue(BackendApiClient.is404Error("HTTP 404: Preferences not found"));
        assertTrue(BackendApiClient.is404Error("404 Not Found"));
        assertTrue(BackendApiClient.is404Error("Device NOT FOUND on server"));
        assertFalse(BackendApiClient.is404Error("HTTP 500: Internal Server Error"));
        assertFalse(BackendApiClient.is404Error(null));
    }
}
