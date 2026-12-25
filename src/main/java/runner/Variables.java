package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Holds the variables of one suite and does two jobs:
 *  - replaces ${name} placeholders with their values
 *  - pulls values out of a JSON response using a simple path like "data.items[0].id"
 */
public class Variables {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Za-z0-9_.-]+)}");
    private static final Pattern PATH_PART = Pattern.compile("^([^\\[]*)((\\[\\d+])*)$");
    private static final Pattern INDEX = Pattern.compile("\\[(\\d+)]");

    // Variables whose name looks like a secret get their value hidden in reports.
    private static final Pattern SECRET_NAME =
            Pattern.compile("token|secret|passw|api[_-]?key|credential|authorization", Pattern.CASE_INSENSITIVE);
    private static final int MIN_SECRET_LENGTH = 4;
    private static final String MASK = "***";

    private final Map<String, String> values = new HashMap<>();
    private final Set<String> secrets = new HashSet<>();
    /** Values saved from a response keep their JSON type (number, boolean, ...). */
    private final Map<String, JsonNode> typed = new HashMap<>();

    /** Stores a value taken from a JSON response, remembering its type. */
    public void set(String name, JsonNode value) {
        set(name, value.isValueNode() ? value.asText() : value.toString());
        typed.put(name, value);
    }

    public void set(String name, String value) {
        typed.remove(name);
        values.put(name, value);
        if (value != null && SECRET_NAME.matcher(name).find()) {
            secrets.add(value);
        }
    }

    /** Replaces every ${name} in the text. Throws if a variable has no value yet. */
    public String substitute(String text) {
        if (text == null) return null;
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String name = m.group(1);
            boolean fromMachine = name.startsWith("env.");
            String value = fromMachine ? System.getenv(name.substring(4)) : values.get(name);
            if (value == null) {
                throw new IllegalArgumentException(fromMachine
                        ? "Environment variable " + name.substring(4) + " is not set on this computer"
                        : "Unknown variable ${" + name + "}");
            }
            if (fromMachine) {
                secrets.add(value); // anything read from the computer's environment counts as secret
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Returns a copy of the JSON with ${name} replaced inside every text value. */
    public JsonNode substitute(JsonNode node) {
        if (node == null) return null;
        if (node.isTextual()) {
            // A value that is only "${name}" keeps the saved type: 7 stays a number, not "7".
            Matcher whole = PLACEHOLDER.matcher(node.asText());
            if (whole.matches() && typed.containsKey(whole.group(1))) {
                return typed.get(whole.group(1)).deepCopy();
            }
            return TextNode.valueOf(substitute(node.asText()));
        }
        if (node.isObject()) {
            ObjectNode copy = MAPPER.createObjectNode();
            node.fields().forEachRemaining(e -> copy.set(e.getKey(), substitute(e.getValue())));
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = MAPPER.createArrayNode();
            node.forEach(item -> copy.add(substitute(item)));
            return copy;
        }
        return node;
    }

    /** Replaces every known secret value in the text with ***, so reports never show it. */
    public String redact(String text) {
        if (text == null) return null;
        List<String> longestFirst = secrets.stream()
                .filter(s -> s.length() >= MIN_SECRET_LENGTH)
                .sorted(Comparator.comparingInt(String::length).reversed())
                .collect(Collectors.toList());
        String result = text;
        for (String secret : longestFirst) {
            result = result.replace(secret, MASK);
        }
        return result;
    }

    /** Finds a value in a JSON document. Path examples: "token", "data.user.id", "items[0].id". */
    public static JsonNode extract(JsonNode root, String path) {
        if (root == null || path == null) return null;
        if (path.startsWith("$.")) path = path.substring(2);

        JsonNode current = root;
        for (String part : path.split("\\.")) {
            Matcher m = PATH_PART.matcher(part);
            if (!m.matches()) return null;

            String name = m.group(1);
            if (!name.isEmpty()) {
                current = current.get(name);
                if (current == null) return null;
            }

            Matcher idx = INDEX.matcher(m.group(2));
            while (idx.find()) {
                current = current.get(Integer.parseInt(idx.group(1)));
                if (current == null) return null;
            }
        }
        return current;
    }
}
