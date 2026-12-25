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
        /** Starting variables, usable as ${name} in every test of the suite. */
        public Map<String, String> variables = new HashMap<>();
        public List<TestCase> tests = new ArrayList<>();
    }

    public static class TestCase {
        public String name;
        /** Labels used with --tag, e.g. [smoke] */
        public List<String> tags = new ArrayList<>();
        public Request request;
        public Expect expect;
        /** variable name -> path in the JSON response, e.g. token: accessToken */
        public Map<String, String> save = new HashMap<>();
    }

    public static class Request {
        public String method = "GET";
        public String path;
        public Map<String, String> headers = new HashMap<>();
        public JsonNode body;
    }

    public static class Expect {
        public Integer status;
        /** Maximum response time in milliseconds. */
        public Long maxTime;
        /** Header name -> text the header value must contain (case-insensitive). */
        public Map<String, String> headers = new HashMap<>();
        /** Path in the JSON response -> type: string, number, boolean, array, object, null or exists. */
        public Map<String, String> fields = new HashMap<>();
        public JsonNode body;
    }

    /** One file in the environments folder, e.g. environments/staging.yaml */
    public static class Environment {
        /** Replaces the baseUrl of every suite, if set. */
        public String baseUrl;
        /** Added to every suite's variables. These win over the suite's own values. */
        public Map<String, String> variables = new HashMap<>();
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
