package livequiz.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One multiple-choice question: 2 to 4 options, exactly one correct, and a time limit. */
public final class Question {

    private final String text;
    private final List<String> options;
    private final int correctIndex;
    private final int timeLimitSeconds;

    public Question(String text, List<String> options, int correctIndex, int timeLimitSeconds) {
        this.text = text == null ? "" : text.trim();
        this.options = new ArrayList<>();
        if (options != null) {
            for (String option : options) {
                this.options.add(option == null ? "" : option.trim());
            }
        }
        this.correctIndex = correctIndex;
        this.timeLimitSeconds = timeLimitSeconds;
    }

    public String text() {
        return text;
    }

    public List<String> options() {
        return List.copyOf(options);
    }

    public int correctIndex() {
        return correctIndex;
    }

    public int timeLimitSeconds() {
        return timeLimitSeconds;
    }

    public long timeLimitMs() {
        return timeLimitSeconds * 1000L;
    }

    public boolean isCorrect(int choice) {
        return choice == correctIndex;
    }

    /**
     * Returns a plain-language problem with this question, or {@code null} if it is valid.
     * The editor shows the message to the host, and the server checks it again before saving.
     */
    public String problem() {
        if (text.isEmpty()) {
            return "The question needs some text.";
        }
        if (text.length() > Protocol.QUESTION_TEXT_MAX) {
            return "The question is longer than " + Protocol.QUESTION_TEXT_MAX + " characters.";
        }
        if (options.size() < Protocol.MIN_OPTIONS || options.size() > Protocol.MAX_OPTIONS) {
            return "A question needs " + Protocol.MIN_OPTIONS + " to " + Protocol.MAX_OPTIONS + " answers.";
        }
        for (int i = 0; i < options.size(); i++) {
            String option = options.get(i);
            if (option.isEmpty()) {
                return "Answer " + (i + 1) + " is empty.";
            }
            if (option.length() > Protocol.OPTION_TEXT_MAX) {
                return "Answer " + (i + 1) + " is longer than " + Protocol.OPTION_TEXT_MAX + " characters.";
            }
        }
        if (correctIndex < 0 || correctIndex >= options.size()) {
            return "Pick which answer is correct.";
        }
        if (timeLimitSeconds < Protocol.MIN_TIME_LIMIT_S || timeLimitSeconds > Protocol.MAX_TIME_LIMIT_S) {
            return "The time limit must be " + Protocol.MIN_TIME_LIMIT_S + " to " + Protocol.MAX_TIME_LIMIT_S + " seconds.";
        }
        return null;
    }

    /** Full form, including the correct answer: only ever sent to the host. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("text", text);
        map.put("options", new ArrayList<>(options));
        map.put("correct", correctIndex);
        map.put("timeLimit", timeLimitSeconds);
        return map;
    }

    public static Question fromMap(Map<String, Object> map) {
        List<String> options = new ArrayList<>();
        Object raw = map.get("options");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                options.add(item == null ? "" : item.toString());
            }
        }
        return new Question(
                map.get("text") == null ? "" : map.get("text").toString(),
                options,
                asInt(map.get("correct"), -1),
                asInt(map.get("timeLimit"), Protocol.DEFAULT_TIME_LIMIT_S));
    }

    static int asInt(Object value, int fallback) {
        return value instanceof Number n ? n.intValue() : fallback;
    }
}
