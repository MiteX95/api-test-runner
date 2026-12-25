package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.http.HttpHeaders;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compares what the test expected with what the API actually returned. */
public class Asserter {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> TYPES =
            Set.of("string", "number", "boolean", "array", "object", "null", "exists");

    /** Returns a list of problems. An empty list means the test passed. */
    public static List<String> check(Models.Expect expect, int status, String body,
                                     HttpHeaders headers, long responseMillis) {
        List<String> errors = new ArrayList<>();
        if (expect == null) return errors;

        if (expect.status != null && expect.status != status) {
            errors.add("Expected status " + expect.status + " but got " + status);
        }

        if (expect.maxTime != null && responseMillis > expect.maxTime) {
            errors.add("Response took " + responseMillis + " ms, the limit is " + expect.maxTime + " ms");
        }

        for (Map.Entry<String, String> h : expect.headers.entrySet()) {
            String actual = headers.firstValue(h.getKey()).orElse(null);
            if (actual == null) {
                errors.add("Header '" + h.getKey() + "' is missing");
            } else if (!actual.toLowerCase().contains(h.getValue().toLowerCase())) {
                errors.add("Header '" + h.getKey() + "': expected it to contain '" + h.getValue()
                        + "' but got '" + actual + "'");
            }
        }

        boolean needsJson = expect.body != null || !expect.fields.isEmpty();
        if (needsJson) {
            JsonNode json = null;
            try {
                json = MAPPER.readTree(body);
            } catch (Exception e) {
                errors.add("Response body is not valid JSON");
            }
            if (json != null) {
                if (expect.body != null) {
                    compare("$", expect.body, json, errors);
                }
                checkFields(expect.fields, json, errors);
            }
        }
        return errors;
    }

    /** Each listed path must exist in the response and have the given type. */
    private static void checkFields(Map<String, String> fields, JsonNode json, List<String> errors) {
        for (Map.Entry<String, String> field : fields.entrySet()) {
            String path = field.getKey();
            String type = field.getValue().trim().toLowerCase();

            if (!TYPES.contains(type)) {
                errors.add("Field '" + path + "': unknown type '" + field.getValue()
                        + "' (use string, number, boolean, array, object, null or exists)");
                continue;
            }

            JsonNode found = Variables.extract(json, path);
            if (found == null) {
                errors.add("Field '" + path + "' is missing in the response");
            } else if (!typeMatches(found, type)) {
                errors.add("Field '" + path + "': expected type " + type
                        + " but got " + found.getNodeType().toString().toLowerCase());
            }
        }
    }

    private static boolean typeMatches(JsonNode node, String type) {
        switch (type) {
            case "string":  return node.isTextual();
            case "number":  return node.isNumber();
            case "boolean": return node.isBoolean();
            case "array":   return node.isArray();
            case "object":  return node.isObject();
            case "null":    return node.isNull();
            default:        return true; // "exists"
        }
    }

    /**
     * Every field in the expected body must exist in the actual body with the same value.
     * Extra fields in the response are ignored, so tests don't break when an API adds a field.
     */
    private static void compare(String path, JsonNode exp, JsonNode act, List<String> errors) {
        if (act == null || act.isMissingNode()) {
            errors.add(path + ": missing in response");
            return;
        }

        if (exp.isObject()) {
            if (!act.isObject()) {
                errors.add(path + ": expected an object but got " + act.getNodeType());
                return;
            }
            exp.fields().forEachRemaining(e ->
                    compare(path + "." + e.getKey(), e.getValue(), act.get(e.getKey()), errors));
        } else if (exp.isArray()) {
            if (!act.isArray()) {
                errors.add(path + ": expected an array but got " + act.getNodeType());
                return;
            }
            if (act.size() < exp.size()) {
                errors.add(path + ": expected at least " + exp.size() + " items but got " + act.size());
                return;
            }
            for (int i = 0; i < exp.size(); i++) {
                compare(path + "[" + i + "]", exp.get(i), act.get(i), errors);
            }
        } else if (exp.isNumber() && act.isNumber()) {
            if (exp.decimalValue().compareTo(act.decimalValue()) != 0) {
                errors.add(path + ": expected " + exp + " but got " + act);
            }
        } else if (!exp.equals(act)) {
            errors.add(path + ": expected " + exp + " but got " + act);
        }
    }
}
