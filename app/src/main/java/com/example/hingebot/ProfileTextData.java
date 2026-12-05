package com.example.hingebot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data Transfer Object (DTO) holding profile information extracted from Hinge UI nodes.
 */
public class ProfileTextData {

    /**
     * Structured prompt entry supporting both question+answer pairs and standalone text prompts.
     */
    public static class PromptEntry {
        private final String question;
        private final String answer;
        private final String text;

        public PromptEntry(String text) {
            this.question = null;
            this.answer = null;
            this.text = text != null ? text.trim() : "";
        }

        public PromptEntry(String question, String answer) {
            this.question = question != null && !question.trim().isEmpty() ? question.trim() : null;
            this.answer = answer != null && !answer.trim().isEmpty() ? answer.trim() : null;
            this.text = this.answer != null ? this.answer : (this.question != null ? this.question : "");
        }

        public String getQuestion() {
            return question;
        }

        public String getAnswer() {
            return answer;
        }

        public String getText() {
            return text;
        }

        public boolean hasQuestionAndAnswer() {
            return question != null && !question.isEmpty() && answer != null && !answer.isEmpty();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            PromptEntry that = (PromptEntry) o;
            return Objects.equals(question, that.question) &&
                    Objects.equals(answer, that.answer) &&
                    Objects.equals(text, that.text);
        }

        @Override
        public int hashCode() {
            return Objects.hash(question, answer, text);
        }

        @Override
        public String toString() {
            if (hasQuestionAndAnswer()) {
                return question + ": " + answer;
            }
            return text != null ? text : "";
        }
    }

    private String name;
    private Integer age;
    private String height;
    private String smoking;
    private String drugs;
    private String alcohol;
    private List<String> prompts;
    private List<PromptEntry> promptEntries;

    public ProfileTextData() {
        this.prompts = new ArrayList<>();
        this.promptEntries = new ArrayList<>();
    }

    public ProfileTextData(String name, Integer age, String height,
                           String smoking, String drugs, String alcohol,
                           List<String> prompts) {
        this.name = name;
        this.age = age;
        this.height = height;
        this.smoking = smoking;
        this.drugs = drugs;
        this.alcohol = alcohol;
        this.prompts = prompts != null ? new ArrayList<>(prompts) : new ArrayList<>();
        this.promptEntries = new ArrayList<>();
        for (String p : this.prompts) {
            if (p != null && !p.trim().isEmpty()) {
                this.promptEntries.add(new PromptEntry(p));
            }
        }
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getHeight() {
        return height;
    }

    public void setHeight(String height) {
        this.height = height;
    }

    public String getSmoking() {
        return smoking;
    }

    public void setSmoking(String smoking) {
        this.smoking = smoking;
    }

    public String getDrugs() {
        return drugs;
    }

    public void setDrugs(String drugs) {
        this.drugs = drugs;
    }

    public String getAlcohol() {
        return alcohol;
    }

    public void setAlcohol(String alcohol) {
        this.alcohol = alcohol;
    }

    public List<String> getPrompts() {
        return prompts != null ? Collections.unmodifiableList(prompts) : Collections.emptyList();
    }

    public void setPrompts(List<String> prompts) {
        this.prompts = prompts != null ? new ArrayList<>(prompts) : new ArrayList<>();
        this.promptEntries = new ArrayList<>();
        for (String p : this.prompts) {
            if (p != null && !p.trim().isEmpty()) {
                this.promptEntries.add(new PromptEntry(p));
            }
        }
    }

    public void addPrompt(String prompt) {
        if (this.prompts == null) {
            this.prompts = new ArrayList<>();
        }
        if (this.promptEntries == null) {
            this.promptEntries = new ArrayList<>();
        }
        if (prompt != null && !prompt.trim().isEmpty()) {
            String trimmed = prompt.trim();
            if (!this.prompts.contains(trimmed)) {
                this.prompts.add(trimmed);
                this.promptEntries.add(new PromptEntry(trimmed));
            }
        }
    }

    public void addPromptEntry(String question, String answer) {
        if (this.prompts == null) {
            this.prompts = new ArrayList<>();
        }
        if (this.promptEntries == null) {
            this.promptEntries = new ArrayList<>();
        }
        PromptEntry entry = new PromptEntry(question, answer);
        if (entry.getText() == null || entry.getText().isEmpty()) {
            return;
        }
        if (!this.promptEntries.contains(entry)) {
            this.promptEntries.add(entry);
        }
        if (!this.prompts.contains(entry.getText())) {
            this.prompts.add(entry.getText());
        }
    }

    public List<PromptEntry> getPromptEntries() {
        return promptEntries != null ? Collections.unmodifiableList(promptEntries) : Collections.emptyList();
    }

    public void mergeFrom(ProfileTextData other) {
        if (other == null) return;
        if (this.name == null && other.getName() != null) this.name = other.getName();
        if (this.age == null && other.getAge() != null) this.age = other.getAge();
        if (this.height == null && other.getHeight() != null) this.height = other.getHeight();
        if (this.smoking == null && other.getSmoking() != null) this.smoking = other.getSmoking();
        if (this.drugs == null && other.getDrugs() != null) this.drugs = other.getDrugs();
        if (this.alcohol == null && other.getAlcohol() != null) this.alcohol = other.getAlcohol();

        if (other.getPromptEntries() != null && !other.getPromptEntries().isEmpty()) {
            for (PromptEntry entry : other.getPromptEntries()) {
                if (entry != null && entry.getText() != null && !entry.getText().isEmpty()) {
                    if (entry.hasQuestionAndAnswer()) {
                        // Upgrade plain text entry if we previously saw only the answer without question
                        replaceOrAddPromptEntry(entry);
                    } else if (!this.prompts.contains(entry.getText())) {
                        this.prompts.add(entry.getText());
                        this.promptEntries.add(entry);
                    }
                }
            }
        } else if (other.getPrompts() != null) {
            for (String p : other.getPrompts()) {
                if (p != null && !p.trim().isEmpty() && !this.prompts.contains(p.trim())) {
                    this.prompts.add(p.trim());
                    this.promptEntries.add(new PromptEntry(p.trim()));
                }
            }
        }
    }

    private void replaceOrAddPromptEntry(PromptEntry entry) {
        for (int i = 0; i < this.promptEntries.size(); i++) {
            PromptEntry existing = this.promptEntries.get(i);
            if (!existing.hasQuestionAndAnswer() && existing.getText().equals(entry.getAnswer())) {
                this.promptEntries.set(i, entry);
                return;
            }
        }
        if (!this.promptEntries.contains(entry)) {
            this.promptEntries.add(entry);
        }
        if (!this.prompts.contains(entry.getText())) {
            this.prompts.add(entry.getText());
        }
    }

    public String getPrompt1() {
        return (prompts != null && !prompts.isEmpty()) ? prompts.get(0) : null;
    }

    public String getPrompt2() {
        return (prompts != null && prompts.size() > 1) ? prompts.get(1) : null;
    }

    public String getPrompt3() {
        return (prompts != null && prompts.size() > 2) ? prompts.get(2) : null;
    }

    @Override
    public String toString() {
        return "ProfileTextData{" +
                "name='" + name + '\'' +
                ", age=" + age +
                ", height='" + height + '\'' +
                ", smoking='" + smoking + '\'' +
                ", drugs='" + drugs + '\'' +
                ", alcohol='" + alcohol + '\'' +
                ", prompts=" + prompts +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProfileTextData that = (ProfileTextData) o;
        return Objects.equals(name, that.name) &&
                Objects.equals(age, that.age) &&
                Objects.equals(height, that.height) &&
                Objects.equals(smoking, that.smoking) &&
                Objects.equals(drugs, that.drugs) &&
                Objects.equals(alcohol, that.alcohol) &&
                Objects.equals(prompts, that.prompts);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, age, height, smoking, drugs, alcohol, prompts);
    }
}
