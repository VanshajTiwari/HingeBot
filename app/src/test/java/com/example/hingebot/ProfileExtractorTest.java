package com.example.hingebot;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class ProfileExtractorTest {

    @Test
    public void testExtractProfileData_nullRoot() {
        ProfileTextData data = ProfileExtractor.extractProfileData((ProfileExtractor.NodeData) null);
        assertNotNull(data);
        assertNull(data.getName());
        assertNull(data.getAge());
        assertNull(data.getHeight());
        assertNull(data.getSmoking());
        assertNull(data.getDrugs());
        assertNull(data.getAlcohol());
        assertTrue(data.getPrompts().isEmpty());
        assertNull(data.getPrompt1());
        assertNull(data.getPrompt2());
        assertNull(data.getPrompt3());
    }

    @Test
    public void testExtractProfileData_completeProfile() {
        ProfileExtractor.NodeData root = new ProfileExtractor.NodeData();

        ProfileExtractor.NodeData header = new ProfileExtractor.NodeData("Jane, 26", "co.hinge.app:id/name_age");
        root.addChild(header);

        ProfileExtractor.NodeData height = new ProfileExtractor.NodeData("5'10\"", "co.hinge.app:id/height");
        root.addChild(height);

        ProfileExtractor.NodeData habitsContainer = new ProfileExtractor.NodeData();

        ProfileExtractor.NodeData smokingLabel = new ProfileExtractor.NodeData("Smoking", "");
        ProfileExtractor.NodeData smokingValue = new ProfileExtractor.NodeData("Never", "");
        habitsContainer.addChild(smokingLabel);
        habitsContainer.addChild(smokingValue);

        ProfileExtractor.NodeData alcoholNode = new ProfileExtractor.NodeData("Drinking: Socially", "");
        habitsContainer.addChild(alcoholNode);

        ProfileExtractor.NodeData drugsLabel = new ProfileExtractor.NodeData("Drugs", "");
        ProfileExtractor.NodeData drugsValue = new ProfileExtractor.NodeData("No", "");
        habitsContainer.addChild(drugsLabel);
        habitsContainer.addChild(drugsValue);

        root.addChild(habitsContainer);

        ProfileExtractor.NodeData p1 = new ProfileExtractor.NodeData("A random fact I love is that otters hold hands.", "co.hinge.app:id/prompt_answer");
        ProfileExtractor.NodeData p2 = new ProfileExtractor.NodeData("Together, we could travel to Japan and explore Tokyo.", "co.hinge.app:id/prompt_answer");
        ProfileExtractor.NodeData p3 = new ProfileExtractor.NodeData("My simple pleasures include drinking iced coffee on a sunny day.", "co.hinge.app:id/prompt_answer");

        root.addChild(p1);
        root.addChild(p2);
        root.addChild(p3);

        ProfileTextData data = ProfileExtractor.extractProfileData(root);

        assertEquals("Jane", data.getName());
        assertEquals(Integer.valueOf(26), data.getAge());
        assertEquals("5'10\"", data.getHeight());
        assertEquals("Never", data.getSmoking());
        assertEquals("Socially", data.getAlcohol());
        assertEquals("No", data.getDrugs());

        assertEquals(3, data.getPrompts().size());
        assertEquals("A random fact I love is that otters hold hands.", data.getPrompt1());
        assertEquals("Together, we could travel to Japan and explore Tokyo.", data.getPrompt2());
        assertEquals("My simple pleasures include drinking iced coffee on a sunny day.", data.getPrompt3());
    }

    @Test
    public void testExtractProfileData_partialProfile() {
        ProfileExtractor.NodeData root = new ProfileExtractor.NodeData();
        ProfileExtractor.NodeData header = new ProfileExtractor.NodeData("Sarah, 29", "co.hinge.app:id/title");
        root.addChild(header);

        ProfileExtractor.NodeData p1 = new ProfileExtractor.NodeData("I am looking for someone who loves hiking.", "co.hinge.app:id/prompt_text");
        root.addChild(p1);

        ProfileTextData data = ProfileExtractor.extractProfileData(root);

        assertEquals("Sarah", data.getName());
        assertEquals(Integer.valueOf(29), data.getAge());
        assertNull(data.getHeight());
        assertNull(data.getSmoking());
        assertNull(data.getDrugs());
        assertNull(data.getAlcohol());

        assertEquals(1, data.getPrompts().size());
        assertEquals("I am looking for someone who loves hiking.", data.getPrompt1());
        assertNull(data.getPrompt2());
        assertNull(data.getPrompt3());
    }

    @Test
    public void testProfileTextData_settersAndGetters() {
        ProfileTextData data = new ProfileTextData("Alex", 30, "6'1\"", "Never", "No", "Socially", Arrays.asList("Prompt A", "Prompt B"));
        assertEquals("Alex", data.getName());
        assertEquals(Integer.valueOf(30), data.getAge());
        assertEquals("6'1\"", data.getHeight());
        assertEquals("Never", data.getSmoking());
        assertEquals("No", data.getDrugs());
        assertEquals("Socially", data.getAlcohol());
        assertEquals(2, data.getPrompts().size());
        assertEquals("Prompt A", data.getPrompt1());
        assertEquals("Prompt B", data.getPrompt2());
        assertNull(data.getPrompt3());

        ProfileTextData data2 = new ProfileTextData();
        data2.setName("Alex");
        data2.setAge(30);
        data2.setHeight("6'1\"");
        data2.setSmoking("Never");
        data2.setDrugs("No");
        data2.setAlcohol("Socially");
        data2.setPrompts(Arrays.asList("Prompt A", "Prompt B"));

        assertEquals(data, data2);
        assertEquals(data.hashCode(), data2.hashCode());
        assertTrue(data.toString().contains("Alex"));
    }

    @Test
    public void testExtractHeight_unicodeAndFormats() {
        assertEquals("5'4\"", ProfileExtractor.normalizeAndValidateHeight("5′4″"));
        assertEquals("5' 4\"", ProfileExtractor.normalizeAndValidateHeight("Height: 5′ 4″"));
        assertEquals("165 cm", ProfileExtractor.normalizeAndValidateHeight("165 cm"));
        assertEquals("1.75 m", ProfileExtractor.normalizeAndValidateHeight("1.75 m"));
        assertEquals("64 inches", ProfileExtractor.normalizeAndValidateHeight("64 inches"));
        assertNull(ProfileExtractor.normalizeAndValidateHeight("Not listed"));

        ProfileExtractor.NodeData root = new ProfileExtractor.NodeData();
        root.addChild(new ProfileExtractor.NodeData("Mia, 25", "co.hinge.app:id/name_age"));
        root.addChild(new ProfileExtractor.NodeData("5'4\"", ""));
        ProfileTextData data = ProfileExtractor.extractProfileData(root);
        assertEquals("5'4\"", data.getHeight());
    }

    @Test
    public void testExtractPromptContainer_questionAndAnswer() {
        ProfileExtractor.NodeData root = new ProfileExtractor.NodeData();
        root.addChild(new ProfileExtractor.NodeData("Liam, 27", "co.hinge.app:id/name_age"));

        ProfileExtractor.NodeData container = new ProfileExtractor.NodeData("", "co.hinge.app:id/prompt_container");
        container.addChild(new ProfileExtractor.NodeData("Typical Sunday", ""));
        container.addChild(new ProfileExtractor.NodeData("Trail running and live music", ""));
        root.addChild(container);

        ProfileTextData data = ProfileExtractor.extractProfileData(root);
        assertEquals(1, data.getPrompts().size());
        assertEquals("Trail running and live music", data.getPrompt1());
        assertEquals(1, data.getPromptEntries().size());
        assertTrue(data.getPromptEntries().get(0).hasQuestionAndAnswer());
        assertEquals("Typical Sunday", data.getPromptEntries().get(0).getQuestion());
        assertEquals("Trail running and live music", data.getPromptEntries().get(0).getAnswer());
    }

    @Test
    public void testExtractRealHingeTree_eliminatesNoiseAndExtractsVitalsAndPrompts() {
        ProfileExtractor.NodeData root = new ProfileExtractor.NodeData();

        // Top filter bar & header noise
        root.addChild(new ProfileExtractor.NodeData("Dating preferences", ""));
        root.addChild(new ProfileExtractor.NodeData("Age filter options", ""));
        root.addChild(new ProfileExtractor.NodeData("Height filter options", ""));
        root.addChild(new ProfileExtractor.NodeData("Dating intentions filter options", ""));
        root.addChild(new ProfileExtractor.NodeData("Mannat", ""));
        root.addChild(new ProfileExtractor.NodeData("she/her", ""));
        root.addChild(new ProfileExtractor.NodeData("Undo last skip", ""));
        root.addChild(new ProfileExtractor.NodeData("More", ""));
        root.addChild(new ProfileExtractor.NodeData("Save Mannat’s profile for later", ""));
        root.addChild(new ProfileExtractor.NodeData("Skip Mannat", ""));
        root.addChild(new ProfileExtractor.NodeData("Profile Hub", ""));
        root.addChild(new ProfileExtractor.NodeData("Their turn (2)", ""));
        root.addChild(new ProfileExtractor.NodeData("Hidden (2)", ""));
        root.addChild(new ProfileExtractor.NodeData("Mannat’s photo", ""));
        root.addChild(new ProfileExtractor.NodeData("Like photo", ""));
        root.addChild(new ProfileExtractor.NodeData("Like prompt", ""));
        root.addChild(new ProfileExtractor.NodeData("Unmute video", ""));

        // Vitals bar (Hinge puts label + sibling value)
        ProfileExtractor.NodeData vitals = new ProfileExtractor.NodeData();
        vitals.addChild(new ProfileExtractor.NodeData("Age", ""));
        vitals.addChild(new ProfileExtractor.NodeData("25", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Gender", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Woman", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Height", ""));
        vitals.addChild(new ProfileExtractor.NodeData("5′ 4″", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Drinking", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Socially", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Smoking", ""));
        vitals.addChild(new ProfileExtractor.NodeData("No", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Religion", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Hindu", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Relationship type", ""));
        vitals.addChild(new ProfileExtractor.NodeData("Monogamy", ""));
        root.addChild(vitals);

        // Native Hinge accessibility prompt strings
        root.addChild(new ProfileExtractor.NodeData(
                "Prompt: Typical Sunday. Answer: Staying in or out (depends on how my week went)", ""));
        root.addChild(new ProfileExtractor.NodeData(
                "Prompt: Together, we could. Answer: explore good brunch places", ""));
        root.addChild(new ProfileExtractor.NodeData("Photo prompt: Caption this photo", ""));
        root.addChild(new ProfileExtractor.NodeData("Photo prompt: Me during Fashion Week", ""));

        ProfileTextData data = ProfileExtractor.extractProfileData(root);

        assertEquals("Mannat", data.getName());
        assertEquals(Integer.valueOf(25), data.getAge());
        assertEquals("5' 4\"", data.getHeight());
        assertEquals("Socially", data.getAlcohol());
        assertEquals("No", data.getSmoking());

        assertEquals(3, data.getPromptEntries().size());
        assertEquals("Typical Sunday", data.getPromptEntries().get(0).getQuestion());
        assertEquals("Staying in or out (depends on how my week went)", data.getPromptEntries().get(0).getAnswer());
        assertEquals("Together, we could", data.getPromptEntries().get(1).getQuestion());
        assertEquals("explore good brunch places", data.getPromptEntries().get(1).getAnswer());
        assertEquals("Photo prompt", data.getPromptEntries().get(2).getQuestion());
        assertEquals("Me during Fashion Week", data.getPromptEntries().get(2).getAnswer());

        // Ensure zero noise leaked into prompts
        for (String p : data.getPrompts()) {
            assertFalse("Unexpected noise: " + p, p.contains("Undo") || p.contains("filter options")
                    || p.contains("Skip") || p.contains("Profile Hub") || p.contains("Caption this photo")
                    || p.equals("Woman") || p.equals("Hindu") || p.equals("Monogamy"));
        }
    }

    @Test
    public void testParseHeightToInches() {
        assertEquals(Integer.valueOf(60), ProfileExtractor.parseHeightToInches("5'0\""));
        assertEquals(Integer.valueOf(75), ProfileExtractor.parseHeightToInches("6'3\""));
        assertEquals(Integer.valueOf(64), ProfileExtractor.parseHeightToInches("5′4″"));
        assertEquals(Integer.valueOf(66), ProfileExtractor.parseHeightToInches("5 ft 6 in"));
        assertEquals(Integer.valueOf(66), ProfileExtractor.parseHeightToInches("168 cm"));
        assertEquals(Integer.valueOf(66), ProfileExtractor.parseHeightToInches("1.68 m"));
        assertEquals(Integer.valueOf(60), ProfileExtractor.parseHeightToInches("60"));
        assertNull(ProfileExtractor.parseHeightToInches("invalid"));
    }
}
