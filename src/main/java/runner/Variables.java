package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    private final Map<String, String> values = new HashMap<>();

    public void set(String name, String value) {
        values.put(name, value);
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
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Returns a copy of the JSON with ${name} replaced inside every text value. */
    public JsonNode substitute(JsonNode node) {
        if (node == null) return null;
        if (node.isTextual()) {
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
