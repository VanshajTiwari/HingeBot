package com.example.hingebot;

import android.graphics.Rect;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility class to extract clean profile text data (Name, Age, Height, Habits, Prompts)
 * from Hinge AccessibilityNodeInfo UI trees while eliminating UI chrome and vitals noise.
 */
public class ProfileExtractor {

    private static final String TAG = "ProfileExtractor";
    private static final int MAX_PROMPTS_COLLECTED = 20;

    // Matches: 5'4", 5' 4", 5'4, 5′4″, 5 ft 4 in, 5feet 4, 6ft, 165 cm, 165cm, 1.75 m, 64 in, 64"
    private static final Pattern HEIGHT_PATTERN = Pattern.compile(
            "(?i)(?:^|(?<=\\s))(" +
                    "\\d{1,2}\\s*(?:ft|feet)\\s*(?:\\d{1,2}\\s*(?:in|inches)?)?|" +
                    "\\d{1,2}\\s*['′’]\\s*(?:\\d{1,2}\\s*[\"″”]?)?|" +
                    "\\d{2,3}\\s*cm|" +
                    "\\d(?:\\.\\d{1,2})?\\s*m|" +
                    "\\d{2,3}\\s*(?:in|inches|\")" +
                    ")(?=$|[\\s,.;)!?])"
    );

    private static final Pattern BACKEND_VALID_HEIGHT = Pattern.compile(
            "(?i)^(?:\\d+(?:\\.\\d+)?\\s*(?:ft|feet|')\\s*(?:\\d+(?:\\.\\d+)?\\s*(?:in|inches|\")?)?|\\d+(?:\\.\\d+)?\\s*(?:cm|m)|\\d+(?:\\.\\d+)?\\s*(?:in|inches|\")?)$"
    );

    // Parses Hinge's accessibility description: "Prompt: <question>. Answer: <answer>"
    private static final Pattern HINGE_PROMPT_ANSWER_PATTERN = Pattern.compile(
            "(?is)^Prompt:\\s*(.+?)\\.?\\s+Answer:\\s*(.+)$"
    );

    // Parses Hinge's photo/video prompts: "Photo prompt: <text>" or "Video prompt: <text>"
    private static final Pattern HINGE_MEDIA_PROMPT_PATTERN = Pattern.compile(
            "(?is)^(Photo|Video)\\s+prompt:\\s*(.+)$"
    );

    private static final Pattern CLOCK_OR_PERCENT_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}(?:\\s*[APap][Mm])?$|^\\d{1,3}%$|^\\d+$");
    private static final Pattern PRONOUNS_PATTERN = Pattern.compile("(?i)^(?:she|he|they)/(?:her|him|them|they)(?:\\s*/\\s*(?:her|him|them|they))?$");
    private static final Pattern SKIP_NAME_PATTERN = Pattern.compile("(?i)^skip\\s+(.+)$");
    private static final Pattern SAVE_NAME_PATTERN = Pattern.compile("(?i)^save\\s+(.+?)[’']s\\s+profile\\s+for\\s+later$");
    private static final Pattern POSSESSIVE_MEDIA_PATTERN = Pattern.compile("(?i)^(.+?)[’']s\\s+(?:photo|video)$");
    private static final Pattern TAB_BADGE_PATTERN = Pattern.compile("(?i)^(?:their turn|hidden|likes you|matches|standouts|discover)\\s*(?:\\(\\d+\\))?$");
    private static final Pattern FILTER_OPTIONS_PATTERN = Pattern.compile("(?i)^.*\\bfilter\\s+options\\b.*$");

    private static final Set<String> IGNORED_UI_PHRASES = new HashSet<>(Arrays.asList(
            "like", "skip", "send like", "pass", "remove", "report", "share", "send",
            "back", "hinge", "message", "match", "rose", "send a rose", "send rose",
            "add a comment", "comment", "discover", "standouts", "likes you", "matches",
            "profile", "profile hub", "voice prompt", "video prompt", "poll", "hide", "block",
            "active today", "active now", "recently active", "new here",
            "most compatible", "compatible", "undo", "undo last skip", "more", "boost", "subscribe",
            "like photo", "like photo prompt", "like prompt", "like video prompt",
            "unmute video", "mute video", "play video", "pause video",
            "dating preferences", "caption this photo"
    ));

    private static final Set<String> VITALS_LABELS = new HashSet<>(Arrays.asList(
            "age", "gender", "sexuality", "job", "work", "religion", "religious beliefs",
            "college or university", "education", "school", "home town", "hometown",
            "ethnicity", "politics", "political beliefs", "dating intentions",
            "relationship type", "height", "smoking", "drinking", "alcohol", "drugs",
            "marijuana", "weed", "children", "family plans", "pets", "zodiac", "languages",
            "vaccinated", "covid vaccine", "location", "lives in"
    ));

    /**
     * Internal/Test node representation for safe and convenient tree traversal.
     */
    public static class NodeData {
        public String text = "";
        public String contentDesc = "";
        public String viewId = "";
        public String className = "";
        public String packageName = "";
        public final List<NodeData> children = new ArrayList<>();
        public NodeData parent;

        public NodeData() {}

        public NodeData(String text, String viewId) {
            this.text = text != null ? text.trim() : "";
            this.viewId = viewId != null ? viewId.toLowerCase(Locale.US) : "";
        }

        public NodeData(AccessibilityNodeInfo node) {
            if (node != null) {
                CharSequence t = node.getText();
                this.text = (t != null) ? t.toString().trim() : "";

                CharSequence cd = node.getContentDescription();
                this.contentDesc = (cd != null) ? cd.toString().trim() : "";

                String vid = node.getViewIdResourceName();
                this.viewId = (vid != null) ? vid.toLowerCase(Locale.US) : "";

                CharSequence cn = node.getClassName();
                this.className = (cn != null) ? cn.toString() : "";

                CharSequence pn = node.getPackageName();
                this.packageName = (pn != null) ? pn.toString().toLowerCase(Locale.US) : "";
            }
        }

        public String getEffectiveText() {
            if (text != null && !text.isEmpty()) return text;
            if (contentDesc != null && !contentDesc.isEmpty()) return contentDesc;
            return "";
        }

        public void addChild(NodeData child) {
            if (child != null) {
                child.parent = this;
                this.children.add(child);
            }
        }
    }

    private ProfileExtractor() {
        // Utility class
    }

    /**
     * Computes a deterministic fingerprint of the current scrollable Hinge profile viewport,
     * ignoring fixed header/footer chrome so scroll-end detection is accurate.
     */
    public static String computeViewportFingerprint(AccessibilityNodeInfo rootNode) {
        if (rootNode == null) return "";
        StringBuilder sb = new StringBuilder();
        try {
            appendFingerprint(rootNode, sb, 0);
        } catch (Exception e) {
            Log.w(TAG, "Error computing viewport fingerprint: " + e.getMessage());
        }
        return sb.toString();
    }

    private static void appendFingerprint(AccessibilityNodeInfo node, StringBuilder sb, int depth) {
        if (node == null || depth > 25) return;

        CharSequence pkg = node.getPackageName();
        if (pkg != null && pkg.toString().toLowerCase(Locale.US).contains("systemui")) {
            return;
        }

        Rect b = new Rect();
        node.getBoundsInScreen(b);
        if (node.isVisibleToUser() && (b.width() > 0 || b.height() > 0)) {
            CharSequence t = node.getText();
            CharSequence d = node.getContentDescription();
            String vid = node.getViewIdResourceName();
            String label = t != null ? t.toString().trim() : (d != null ? d.toString().trim() : "");
            if (!label.isEmpty() && !isUiChromeText(label)) {
                sb.append(b.top / 8).append(':').append(b.bottom / 8).append('|');
                if (vid != null) sb.append(vid);
                sb.append('|').append(label).append(';');
            }
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            appendFingerprint(node.getChild(i), sb, depth + 1);
        }
    }

    /**
     * Extracts profile text data from an AccessibilityNodeInfo root node.
     *
     * @param rootNode Root node of active window / profile card (may be null)
     * @return ProfileTextData POJO containing extracted fields (or null for missing fields)
     */
    public static ProfileTextData extractProfileData(AccessibilityNodeInfo rootNode) {
        if (rootNode == null) {
            return new ProfileTextData();
        }

        try {
            NodeData rootData = buildNodeTreeSafely(rootNode);
            return extractProfileData(rootData);
        } catch (Exception e) {
            Log.w(TAG, "Error during profile text extraction: " + e.getMessage(), e);
            return new ProfileTextData();
        }
    }

    /**
     * Overload for NodeData input, useful for testing and host-JVM execution.
     *
     * @param rootData Root NodeData (may be null)
     * @return ProfileTextData POJO
     */
    public static ProfileTextData extractProfileData(NodeData rootData) {
        ProfileTextData data = new ProfileTextData();
        if (rootData == null) {
            return data;
        }

        try {
            List<NodeData> flatNodes = new ArrayList<>();
            flattenNodes(rootData, flatNodes);

            extractNameAndAge(flatNodes, data);
            extractHeight(flatNodes, data);
            extractHabits(flatNodes, data);
            extractPrompts(flatNodes, data);

        } catch (Exception e) {
            Log.w(TAG, "Error during NodeData profile text extraction: " + e.getMessage(), e);
        }

        return data;
    }

    private static NodeData buildNodeTreeSafely(AccessibilityNodeInfo root) {
        if (root == null) return null;
        try {
            CharSequence pkg = root.getPackageName();
            if (pkg != null && pkg.toString().toLowerCase(Locale.US).contains("systemui")) {
                return null;
            }
            NodeData nodeData = new NodeData(root);
            int childCount = root.getChildCount();
            for (int i = 0; i < childCount; i++) {
                AccessibilityNodeInfo child = root.getChild(i);
                if (child != null) {
                    NodeData childData = buildNodeTreeSafely(child);
                    if (childData != null) {
                        childData.parent = nodeData;
                        nodeData.children.add(childData);
                    }
                }
            }
            return nodeData;
        } catch (Exception e) {
            Log.w(TAG, "Error reading AccessibilityNodeInfo node: " + e.getMessage());
            return null;
        }
    }

    private static void flattenNodes(NodeData node, List<NodeData> out) {
        if (node == null) return;
        if (node.packageName.contains("systemui") || node.viewId.startsWith("com.android.systemui")) {
            return;
        }
        out.add(node);
        for (NodeData child : node.children) {
            flattenNodes(child, out);
        }
    }

    private static void extractNameAndAge(List<NodeData> allNodes, ProfileTextData data) {
        // 1. Resource ID match for "Name, Age"
        for (NodeData n : allNodes) {
            if (n.viewId.contains("name_age") || n.viewId.endsWith(":id/name") || n.viewId.contains("profile_header")) {
                String text = n.getEffectiveText();
                if (parseNameAge(text, data)) {
                    break;
                }
            }
        }

        // 2. Scan text nodes containing a comma for "Name, Age" format
        if (data.getAge() == null || data.getName() == null) {
            for (NodeData n : allNodes) {
                String text = n.getEffectiveText();
                if (text.contains(",") && parseNameAge(text, data)) {
                    break;
                }
            }
        }

        // 3. Extract Name from Hinge accessibility labels ("Skip <Name>", "Save <Name>’s profile...", "<Name>’s photo")
        if (data.getName() == null) {
            for (NodeData n : allNodes) {
                String text = n.getEffectiveText();
                if (text.isEmpty()) continue;

                Matcher skipM = SKIP_NAME_PATTERN.matcher(text);
                if (skipM.matches()) {
                    String g1 = skipM.group(1);
                    String candidate = g1 != null ? g1.trim() : "";
                    if (!candidate.isEmpty() && !candidate.equalsIgnoreCase("last") && !candidate.equalsIgnoreCase("prompt")) {
                        data.setName(candidate);
                        break;
                    }
                }
                Matcher saveM = SAVE_NAME_PATTERN.matcher(text);
                if (saveM.matches()) {
                    String g1 = saveM.group(1);
                    String candidate = g1 != null ? g1.trim() : "";
                    if (!candidate.isEmpty()) {
                        data.setName(candidate);
                        break;
                    }
                }
                Matcher mediaM = POSSESSIVE_MEDIA_PATTERN.matcher(text);
                if (mediaM.matches()) {
                    String g1 = mediaM.group(1);
                    String candidate = g1 != null ? g1.trim() : "";
                    if (!candidate.isEmpty()) {
                        data.setName(candidate);
                        break;
                    }
                }
            }
        }

        // Fallback Name: node right before pronouns ("she/her", "he/him", etc.)
        if (data.getName() == null) {
            for (int i = 1; i < allNodes.size(); i++) {
                String text = allNodes.get(i).getEffectiveText();
                if (PRONOUNS_PATTERN.matcher(text).matches()) {
                    String prev = allNodes.get(i - 1).getEffectiveText();
                    if (!prev.isEmpty() && !isUiChromeText(prev) && prev.length() <= 40) {
                        data.setName(prev);
                        break;
                    }
                }
            }
        }

        // 4. Extract Age from Hinge's Vitals bar ("Age" label + nearby number 18..99)
        if (data.getAge() == null) {
            for (int i = 0; i < allNodes.size(); i++) {
                NodeData n = allNodes.get(i);
                String text = n.getEffectiveText();
                if (text.isEmpty() || FILTER_OPTIONS_PATTERN.matcher(text).matches()) continue;

                String lower = text.toLowerCase(Locale.US).trim();
                boolean isAgeLabel = lower.equals("age")
                        || lower.startsWith("age:")
                        || lower.matches("^age\\s+\\d{2}.*$")
                        || (n.viewId.contains("age") && !n.viewId.contains("filter")
                            && !n.viewId.contains("image") && !n.viewId.contains("message")
                            && !n.viewId.contains("language"));

                if (!isAgeLabel) continue;

                Integer foundAge = parseAgeInt(text);
                if (foundAge == null) {
                    foundAge = findAgeInRelatedNodes(n, allNodes, i);
                }
                if (foundAge != null) {
                    data.setAge(foundAge);
                    break;
                }
            }
        }
    }

    private static Integer findAgeInRelatedNodes(NodeData labelNode, List<NodeData> allNodes, int flatIdx) {
        // Check children
        for (NodeData child : labelNode.children) {
            Integer age = parseAgeInt(child.getEffectiveText());
            if (age != null) return age;
        }
        // Check siblings (previous and next)
        if (labelNode.parent != null) {
            List<NodeData> siblings = labelNode.parent.children;
            int idx = siblings.indexOf(labelNode);
            if (idx > 0) {
                Integer age = parseAgeInt(siblings.get(idx - 1).getEffectiveText());
                if (age != null) return age;
            }
            if (idx != -1 && idx + 1 < siblings.size()) {
                Integer age = parseAgeInt(siblings.get(idx + 1).getEffectiveText());
                if (age != null) return age;
            }
        }
        // Check adjacent nodes in flat order (+1..+3, -1..-2)
        for (int offset : new int[]{1, -1, 2, -2, 3}) {
            int target = flatIdx + offset;
            if (target >= 0 && target < allNodes.size()) {
                String t = allNodes.get(target).getEffectiveText();
                if (isVitalsLabel(t) && offset > 1) break;
                Integer age = parseAgeInt(t);
                if (age != null) return age;
            }
        }
        return null;
    }

    private static Integer parseAgeInt(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String cleaned = text.trim()
                .replaceAll("(?i)^age\\s*[:\\-]?\\s*", "")
                .replaceAll("(?i)\\s*years?\\s*old$", "")
                .trim();
        try {
            int val = Integer.parseInt(cleaned);
            if (val >= 18 && val <= 99) return val;
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    private static boolean parseNameAge(String text, ProfileTextData data) {
        if (text == null || text.trim().isEmpty()) return false;
        String[] parts = text.split(",");
        if (parts.length >= 2) {
            String potentialName = parts[0].trim();
            String potentialAgeStr = parts[1].trim();

            String[] ageTokens = potentialAgeStr.split("\\s+");
            for (String token : ageTokens) {
                try {
                    int age = Integer.parseInt(token);
                    if (age >= 18 && age <= 99 && !potentialName.isEmpty()) {
                        data.setName(potentialName);
                        data.setAge(age);
                        return true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return false;
    }

    private static void extractHeight(List<NodeData> allNodes, ProfileTextData data) {
        // 1. Resource ID match (ignore filter options)
        for (NodeData n : allNodes) {
            if (n.viewId.contains("height") && !n.viewId.contains("filter")) {
                String text = n.getEffectiveText();
                String normalized = normalizeAndValidateHeight(text);
                if (normalized != null) {
                    data.setHeight(normalized);
                    return;
                }
            }
        }

        // 2. "Height" label + adjacent node (same pattern as Vitals bar)
        for (int i = 0; i < allNodes.size(); i++) {
            NodeData n = allNodes.get(i);
            String text = n.getEffectiveText();
            if (text.isEmpty() || FILTER_OPTIONS_PATTERN.matcher(text).matches()) continue;
            String lower = text.toLowerCase(Locale.US).trim();
            if (lower.equals("height") || lower.startsWith("height:") || lower.startsWith("height ")) {
                String val = normalizeAndValidateHeight(text);
                if (val == null) {
                    val = findHeightInRelatedNodes(n, allNodes, i);
                }
                if (val != null) {
                    data.setHeight(val);
                    return;
                }
            }
        }

        // 3. Scan text nodes for height unit patterns (ft, in, cm, m, ', ")
        for (NodeData n : allNodes) {
            String text = n.getEffectiveText();
            if (text.isEmpty() || FILTER_OPTIONS_PATTERN.matcher(text).matches()) continue;

            String lower = text.toLowerCase(Locale.US);
            if (lower.contains("ft") || lower.contains("feet") || lower.contains("in")
                    || lower.contains("cm") || lower.contains("'") || lower.contains("′") || lower.contains("’")
                    || lower.contains("\"") || lower.contains("″") || lower.contains("”")
                    || lower.matches(".*\\d\\s*m\\b.*")) {
                Matcher matcher = HEIGHT_PATTERN.matcher(text);
                if (matcher.find()) {
                    String normalized = normalizeAndValidateHeight(matcher.group(1));
                    if (normalized != null) {
                        data.setHeight(normalized);
                        return;
                    }
                }
            }
        }
    }

    private static String findHeightInRelatedNodes(NodeData labelNode, List<NodeData> allNodes, int flatIdx) {
        for (NodeData child : labelNode.children) {
            String h = normalizeAndValidateHeight(child.getEffectiveText());
            if (h != null) return h;
        }
        if (labelNode.parent != null) {
            List<NodeData> siblings = labelNode.parent.children;
            int idx = siblings.indexOf(labelNode);
            if (idx > 0) {
                String h = normalizeAndValidateHeight(siblings.get(idx - 1).getEffectiveText());
                if (h != null) return h;
            }
            if (idx != -1 && idx + 1 < siblings.size()) {
                String h = normalizeAndValidateHeight(siblings.get(idx + 1).getEffectiveText());
                if (h != null) return h;
            }
        }
        for (int offset : new int[]{1, -1, 2, -2}) {
            int target = flatIdx + offset;
            if (target >= 0 && target < allNodes.size()) {
                String h = normalizeAndValidateHeight(allNodes.get(target).getEffectiveText());
                if (h != null) return h;
            }
        }
        return null;
    }

    /**
     * Normalizes Unicode prime/quote characters, adds missing quotes/spaces if needed
     * (e.g. "5' 4" -> "5'4\"", "165cm" -> "165 cm"), and validates against backend
     * parseHeightToInches accepted formats. Returns null if invalid.
     */
    public static String normalizeAndValidateHeight(String raw) {
        if (raw == null) return null;
        String cleaned = raw.trim()
                .replaceAll("(?i)^height\\s*[:\\-]?\\s*", "")
                .replace('′', '\'')
                .replace('’', '\'')
                .replace('″', '"')
                .replace('”', '"')
                .replaceAll("\\s+", " ")
                .trim();

        if (cleaned.isEmpty()) return null;

        // Normalize "5' 4" (missing trailing quote) -> "5'4\""
        Matcher noQuoteFeet = Pattern.compile("^(\\d{1,2})\\s*'\\s*(\\d{1,2})$").matcher(cleaned);
        if (noQuoteFeet.matches()) {
            cleaned = noQuoteFeet.group(1) + "'" + noQuoteFeet.group(2) + "\"";
        }

        // Normalize "165cm" -> "165 cm"
        Matcher compactCm = Pattern.compile("(?i)^(\\d{2,3}(?:\\.\\d+)?)\\s*cm$").matcher(cleaned);
        if (compactCm.matches()) {
            cleaned = compactCm.group(1) + " cm";
        }

        if (BACKEND_VALID_HEIGHT.matcher(cleaned).matches()) {
            return cleaned;
        }
        return null;
    }

    /**
     * Parses a height string (e.g. "5'0\"", "6'3\"", "60", "165 cm", "1.75 m") into rounded inches.
     * Returns null if unparseable or out of reasonable range.
     */
    public static Integer parseHeightToInches(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String normalized = normalizeAndValidateHeight(raw);
        if (normalized == null) return null;

        String lower = normalized.toLowerCase(Locale.US).trim();

        // Feet + optional inches: "5'4\"", "5 ft 4 in", "5feet 4", "6ft"
        Matcher ftIn = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*(?:ft|feet|')\\s*(?:(\\d+(?:\\.\\d+)?)\\s*(?:in|inches|\")?)?$").matcher(lower);
        if (ftIn.matches()) {
            String ftStr = ftIn.group(1);
            String inStr = ftIn.group(2);
            double feet = ftStr != null ? Double.parseDouble(ftStr) : 0.0;
            double inches = inStr != null ? Double.parseDouble(inStr) : 0.0;
            int total = (int) Math.round(feet * 12.0 + inches);
            return total > 0 ? total : null;
        }

        // Centimeters: "165 cm"
        Matcher cmM = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*cm$").matcher(lower);
        if (cmM.matches()) {
            String cmStr = cmM.group(1);
            double cm = cmStr != null ? Double.parseDouble(cmStr) : 0.0;
            int total = (int) Math.round(cm / 2.54);
            return total > 0 ? total : null;
        }

        // Meters: "1.75 m"
        Matcher mM = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*m$").matcher(lower);
        if (mM.matches()) {
            String mStr = mM.group(1);
            double meters = mStr != null ? Double.parseDouble(mStr) : 0.0;
            int total = (int) Math.round((meters * 100.0) / 2.54);
            return total > 0 ? total : null;
        }

        // Plain inches: "64", "64 in", "64\"", "64 inches"
        Matcher inM = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\s*(?:in|inches|\")?$").matcher(lower);
        if (inM.matches()) {
            String inStr = inM.group(1);
            int total = inStr != null ? (int) Math.round(Double.parseDouble(inStr)) : 0;
            return total > 0 ? total : null;
        }

        return null;
    }

    private static void extractHabits(List<NodeData> allNodes, ProfileTextData data) {
        for (NodeData n : allNodes) {
            String text = n.getEffectiveText();
            if (text.isEmpty() || FILTER_OPTIONS_PATTERN.matcher(text).matches()) continue;

            if (data.getSmoking() == null && matchesLabel(text, "smoking", "smoke", "tobacco")) {
                String val = extractHabitValue(n, allNodes);
                if (val != null) data.setSmoking(val);
            }
            if (data.getDrugs() == null && matchesLabel(text, "drugs", "marijuana", "cannabis", "weed")) {
                String val = extractHabitValue(n, allNodes);
                if (val != null) data.setDrugs(val);
            }
            if (data.getAlcohol() == null && matchesLabel(text, "alcohol", "drinking", "drink")) {
                String val = extractHabitValue(n, allNodes);
                if (val != null) data.setAlcohol(val);
            }
        }
    }

    private static boolean matchesLabel(String text, String... keywords) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.US).trim();
        for (String kw : keywords) {
            if (Objects.equals(lower, kw) || lower.startsWith(kw + ":") || lower.startsWith(kw + "-") || lower.startsWith(kw + "\n")) {
                return true;
            }
        }
        return false;
    }

    private static String extractHabitValue(NodeData labelNode, List<NodeData> allNodes) {
        String text = labelNode.getEffectiveText();

        // Single node with "Label: Value" or "Label\nValue"
        if (text.contains(":") || text.contains("-") || text.contains("\n")) {
            String[] parts = text.split("[:\\-\\n]", 2);
            if (parts.length >= 2) {
                String val = parts[1].trim();
                if (!val.isEmpty() && !isVitalsLabel(val) && !isUiChromeText(val)) return val;
            }
        }

        // Children of labelNode
        if (!labelNode.children.isEmpty()) {
            for (NodeData child : labelNode.children) {
                String childText = child.getEffectiveText();
                if (!childText.isEmpty() && !childText.equalsIgnoreCase(text)
                        && !isVitalsLabel(childText) && !isUiChromeText(childText)) {
                    return childText;
                }
            }
        }

        // Siblings of labelNode (next and previous)
        if (labelNode.parent != null) {
            List<NodeData> siblings = labelNode.parent.children;
            int index = siblings.indexOf(labelNode);
            if (index != -1 && index + 1 < siblings.size()) {
                String sibText = siblings.get(index + 1).getEffectiveText();
                if (!sibText.isEmpty() && !isVitalsLabel(sibText) && !isUiChromeText(sibText)) {
                    return sibText;
                }
            }
            if (index > 0) {
                String prevSibText = siblings.get(index - 1).getEffectiveText();
                if (!prevSibText.isEmpty() && !isVitalsLabel(prevSibText) && !isUiChromeText(prevSibText)) {
                    return prevSibText;
                }
            }
        }

        // Next node in flat traversal list (only if it's an actual habit value, not another label or UI button)
        int idx = allNodes.indexOf(labelNode);
        if (idx != -1 && idx + 1 < allNodes.size()) {
            String nextText = allNodes.get(idx + 1).getEffectiveText();
            if (!nextText.isEmpty() && !isKnownHabitLabel(nextText)
                    && !isVitalsLabel(nextText) && !isUiChromeText(nextText)) {
                return nextText;
            }
        }

        return null;
    }

    private static boolean isKnownHabitLabel(String text) {
        return matchesLabel(text, "smoking", "smoke", "tobacco", "drugs", "marijuana", "cannabis", "weed", "alcohol", "drinking", "drink");
    }

    private static void extractPrompts(List<NodeData> allNodes, ProfileTextData data) {
        List<String> seenTexts = new ArrayList<>();

        // 0. Hinge's native accessibility prompt format:
        //    "Prompt: <question>. Answer: <answer>" and "Photo/Video prompt: <caption/text>"
        for (NodeData n : allNodes) {
            String text = n.getEffectiveText();
            if (text.isEmpty()) continue;

            Matcher promptMatcher = HINGE_PROMPT_ANSWER_PATTERN.matcher(text);
            if (promptMatcher.matches()) {
                String question = promptMatcher.group(1).trim();
                String answer = promptMatcher.group(2).trim();
                if (!answer.isEmpty() && !seenTexts.contains(answer)) {
                    seenTexts.add(answer);
                    seenTexts.add(question);
                    seenTexts.add(text);
                    data.addPromptEntry(question, answer);
                    if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                }
                continue;
            }

            Matcher mediaMatcher = HINGE_MEDIA_PROMPT_PATTERN.matcher(text);
            if (mediaMatcher.matches()) {
                String mediaType = mediaMatcher.group(1).trim();
                String caption = mediaMatcher.group(2).trim();
                if (!caption.isEmpty() && !caption.equalsIgnoreCase("Caption this photo") && !seenTexts.contains(caption)) {
                    seenTexts.add(caption);
                    seenTexts.add(text);
                    data.addPromptEntry(mediaType + " prompt", caption);
                    if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                }
            }
        }

        // 1. Prompt containers (captures both question and answer when available)
        for (NodeData n : allNodes) {
            if (n.viewId.contains("prompt_container") || n.viewId.contains("prompt_card") || n.viewId.contains("prompt_layout")) {
                List<String> texts = new ArrayList<>();
                collectTexts(n, texts);
                if (texts.size() >= 2) {
                    String question = texts.get(0);
                    String answer = texts.get(texts.size() - 1);
                    if (isValidPromptText(answer, data, seenTexts)) {
                        seenTexts.add(answer);
                        seenTexts.add(question);
                        data.addPromptEntry(question, answer);
                        if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                    }
                } else if (texts.size() == 1) {
                    String promptText = texts.get(0);
                    if (isValidPromptText(promptText, data, seenTexts)) {
                        seenTexts.add(promptText);
                        data.addPrompt(promptText);
                        if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                    }
                }
            }
        }

        // 2. Explicit prompt answer resource IDs
        for (NodeData n : allNodes) {
            if (n.viewId.contains("prompt_answer") || n.viewId.contains("prompt_text")
                    || n.viewId.contains("answer_text") || n.viewId.endsWith(":id/answer")) {
                String text = n.getEffectiveText();
                if (isValidPromptText(text, data, seenTexts)) {
                    seenTexts.add(text);
                    String question = findPrecedingPromptQuestion(n, allNodes);
                    if (question != null) {
                        seenTexts.add(question);
                        data.addPromptEntry(question, text);
                    } else {
                        data.addPrompt(text);
                    }
                    if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                }
            }
        }

        // 3. Fallback: only scan free-form prose nodes if no structured prompts were found yet,
        //    and strictly exclude UI chrome, vitals labels, and vital chips so zero noise leaks in.
        if (data.getPrompts().isEmpty()) {
            Set<String> vitalsValuesToSkip = collectVitalsValues(allNodes);
            for (NodeData n : allNodes) {
                if (isChromeViewId(n.viewId)) continue;
                String text = n.getEffectiveText();
                if (vitalsValuesToSkip.contains(text)) continue;
                if (isValidFallbackProse(text, data, seenTexts)) {
                    seenTexts.add(text);
                    data.addPrompt(text);
                    if (data.getPrompts().size() >= MAX_PROMPTS_COLLECTED) return;
                }
            }
        }
    }

    private static Set<String> collectVitalsValues(List<NodeData> allNodes) {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < allNodes.size(); i++) {
            String t = allNodes.get(i).getEffectiveText();
            if (isVitalsLabel(t) && i + 1 < allNodes.size()) {
                String next = allNodes.get(i + 1).getEffectiveText();
                if (!next.isEmpty()) {
                    values.add(next);
                }
            }
        }
        return values;
    }

    private static String findPrecedingPromptQuestion(NodeData answerNode, List<NodeData> allNodes) {
        if (answerNode.parent != null) {
            List<NodeData> siblings = answerNode.parent.children;
            int idx = siblings.indexOf(answerNode);
            if (idx > 0) {
                String prevText = siblings.get(idx - 1).getEffectiveText();
                if (!prevText.isEmpty() && !Objects.equals(prevText, answerNode.getEffectiveText())) {
                    return prevText;
                }
            }
        }
        int flatIdx = allNodes.indexOf(answerNode);
        if (flatIdx > 0) {
            NodeData prev = allNodes.get(flatIdx - 1);
            if (prev.viewId.contains("prompt_question") || prev.viewId.contains("question")) {
                String q = prev.getEffectiveText();
                if (!q.isEmpty()) return q;
            }
        }
        return null;
    }

    private static boolean isChromeViewId(String viewId) {
        if (viewId == null || viewId.isEmpty()) return false;
        return viewId.contains("bottom_nav") || viewId.contains("tab_") || viewId.contains("toolbar")
                || viewId.contains("status_bar") || viewId.contains("navigation_bar") || viewId.contains("filter");
    }

    private static void collectTexts(NodeData node, List<String> out) {
        String t = node.getEffectiveText();
        if (!t.isEmpty() && node.children.isEmpty()) {
            out.add(t);
        }
        for (NodeData child : node.children) {
            collectTexts(child, out);
        }
    }

    private static boolean isValidPromptText(String text, ProfileTextData data, List<String> existingPrompts) {
        if (text == null || text.trim().isEmpty()) return false;
        String trimmed = text.trim();

        if (existingPrompts.contains(trimmed)) return false;
        if (trimmed.length() < 3) return false;
        if (CLOCK_OR_PERCENT_PATTERN.matcher(trimmed).matches()) return false;
        if (isUiChromeText(trimmed)) return false;
        if (isVitalsLabel(trimmed)) return false;
        if (PRONOUNS_PATTERN.matcher(trimmed).matches()) return false;

        if (data.getName() != null && trimmed.equalsIgnoreCase(data.getName())) return false;
        if (data.getHeight() != null && Objects.equals(trimmed, data.getHeight())) return false;
        if (isHabitText(trimmed, data)) return false;

        return true;
    }

    private static boolean isValidFallbackProse(String text, ProfileTextData data, List<String> existingPrompts) {
        if (!isValidPromptText(text, data, existingPrompts)) return false;
        String trimmed = text.trim();
        // Fallback prose must look like an actual sentence/phrase (at least 2 words and 12+ chars)
        return trimmed.contains(" ") && trimmed.length() >= 12;
    }

    private static boolean isUiChromeText(String text) {
        if (text == null || text.trim().isEmpty()) return true;
        String trimmed = text.trim();
        String lower = trimmed.toLowerCase(Locale.US);

        if (IGNORED_UI_PHRASES.contains(lower)) return true;
        if (FILTER_OPTIONS_PATTERN.matcher(trimmed).matches()) return true;
        if (TAB_BADGE_PATTERN.matcher(trimmed).matches()) return true;
        if (SKIP_NAME_PATTERN.matcher(trimmed).matches()) return true;
        if (SAVE_NAME_PATTERN.matcher(trimmed).matches()) return true;
        if (POSSESSIVE_MEDIA_PATTERN.matcher(trimmed).matches()) return true;
        if (lower.startsWith("send rose")) return true;
        return false;
    }

    private static boolean isVitalsLabel(String text) {
        if (text == null) return false;
        return VITALS_LABELS.contains(text.trim().toLowerCase(Locale.US));
    }

    private static boolean isHabitText(String text, ProfileTextData data) {
        if (isKnownHabitLabel(text)) return true;
        if (data.getSmoking() != null && text.equalsIgnoreCase(data.getSmoking())) return true;
        if (data.getDrugs() != null && text.equalsIgnoreCase(data.getDrugs())) return true;
        if (data.getAlcohol() != null && text.equalsIgnoreCase(data.getAlcohol())) return true;
        return false;
    }
}
