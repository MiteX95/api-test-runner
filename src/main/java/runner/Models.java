package runner;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Plain data classes. The first four map directly onto the YAML test files. */
public class Models {

    public static class Suite {
        public String suite;
        public String baseUrl;
        public List<TestCase> tests = new ArrayList<>();
    }

    public static class TestCase {
        public String name;
        public Request request;
        public Expect expect;
    }

    public static class Request {
        public String method = "GET";
        public String path;
        public Map<String, String> headers = new HashMap<>();
        public JsonNode body;
    }

    public static class Expect {
        public Integer status;
        public JsonNode body;
    }

    // ---- results (written to the JSON report) ----

    public static class TestResult {
        public String name;
        public boolean passed;
        public int status;
        public long millis;
        public List<String> errors = new ArrayList<>();
    }

    public static class SuiteResult {
        public String name;
        public List<TestResult> results = new ArrayList<>();

        public long failed() {
            return results.stream().filter(r -> !r.passed).count();
        }

        public long passedCount() {
            return results.stream().filter(r -> r.passed).count();
        }
    }
}
