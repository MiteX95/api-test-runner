package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/** Compares what the test expected with what the API actually returned. */
public class Asserter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Returns a list of problems. An empty list means the test passed. */
    public static List<String> check(Models.Expect expect, int status, String body) {
        List<String> errors = new ArrayList<>();
        if (expect == null) return errors;

        if (expect.status != null && expect.status != status) {
            errors.add("Expected status " + expect.status + " but got " + status);
        }

        if (expect.body != null) {
            try {
                JsonNode actual = MAPPER.readTree(body);
                compare("$", expect.body, actual, errors);
            } catch (Exception e) {
                errors.add("Response body is not valid JSON");
            }
        }
        return errors;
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
