package livequiz.common;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A titled list of questions. {@code id} is 0 until the quiz is saved in the database. */
public final class Quiz {

    private final long id;
    private final String title;
    private final String description;
    private final List<Question> questions;

    public Quiz(long id, String title, String description, List<Question> questions) {
        this.id = id;
        this.title = title == null ? "" : title.trim();
        this.description = description == null ? "" : description.trim();
        this.questions = questions == null ? new ArrayList<>() : new ArrayList<>(questions);
    }

    public long id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public List<Question> questions() {
        return List.copyOf(questions);
    }

    public int size() {
        return questions.size();
    }

    public Question question(int index) {
        return questions.get(index);
    }

    public Quiz withId(long newId) {
        return new Quiz(newId, title, description, questions);
    }

    /** Returns a plain-language problem with this quiz, or {@code null} if it can be saved and played. */
    public String problem() {
        if (title.isEmpty()) {
            return "Give the quiz a title.";
        }
        if (title.length() > Protocol.TITLE_MAX) {
            return "The title is longer than " + Protocol.TITLE_MAX + " characters.";
        }
        if (questions.isEmpty()) {
            return "Add at least one question.";
        }
        if (questions.size() > Protocol.MAX_QUESTIONS) {
            return "A quiz can have at most " + Protocol.MAX_QUESTIONS + " questions.";
        }
        for (int i = 0; i < questions.size(); i++) {
            String problem = questions.get(i).problem();
            if (problem != null) {
                return "Question " + (i + 1) + ": " + problem;
            }
        }
        return null;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("title", title);
        map.put("description", description);
        List<Object> list = new ArrayList<>();
        for (Question q : questions) {
            list.add(q.toMap());
        }
        map.put("questions", list);
        return map;
    }

    /** Short form for the library screen. */
    public Map<String, Object> toSummaryMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("title", title);
        map.put("description", description);
        map.put("questionCount", questions.size());
        return map;
    }

    @SuppressWarnings("unchecked")
    public static Quiz fromMap(Map<String, Object> map) {
        List<Question> questions = new ArrayList<>();
        Object raw = map.get("questions");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map) {
                    questions.add(Question.fromMap((Map<String, Object>) item));
                }
            }
        }
        Object id = map.get("id");
        return new Quiz(
                id instanceof Number n ? n.longValue() : 0,
                map.get("title") == null ? "" : map.get("title").toString(),
                map.get("description") == null ? "" : map.get("description").toString(),
                questions);
    }
}
