package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Sends the requests described in a suite and collects the results. */
public class TestRunner {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public Models.SuiteResult run(Models.Suite suite) {
        Models.SuiteResult result = new Models.SuiteResult();
        result.name = suite.suite;

        // Variables live for one suite: each suite starts fresh.
        Variables vars = new Variables();
        try {
            // Starting values may refer to ${env.NAME} (a variable set on this computer).
            for (Map.Entry<String, String> v : suite.variables.entrySet()) {
                vars.set(v.getKey(), vars.substitute(v.getValue()));
            }
        } catch (IllegalArgumentException e) {
            Models.TestResult setup = new Models.TestResult();
            setup.name = "Suite setup";
            setup.errors.add(e.getMessage());
            result.results.add(setup);
            return result;
        }

        for (Models.TestCase test : suite.tests) {
            result.results.add(runTest(suite, test, vars));
        }
        return result;
    }

    private Models.TestResult runTest(Models.Suite suite, Models.TestCase test, Variables vars) {
        Models.TestResult result = new Models.TestResult();
        result.name = test.name;
        long start = System.currentTimeMillis();

        try {
            if (test.request == null || test.request.path == null) {
                throw new IllegalArgumentException("test needs a request with a path");
            }
            HttpRequest request = buildRequest(suite, test.request, vars);
            long sentAt = System.nanoTime();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            long responseMillis = (System.nanoTime() - sentAt) / 1_000_000;
            result.status = response.statusCode();

            Models.Expect expect = substituteExpect(test.expect, vars);
            result.errors.addAll(Asserter.check(expect, response.statusCode(), response.body(), response.headers(), responseMillis));

            saveVariables(test, response.body(), vars, result);
        } catch (Exception e) {
            result.errors.add("Request failed: " + e.getMessage());
        }

        result.millis = System.currentTimeMillis() - start;
        result.errors.replaceAll(vars::redact);   // never let a secret reach the console or the reports
        result.passed = result.errors.isEmpty();
        return result;
    }

    private HttpRequest buildRequest(Models.Suite suite, Models.Request req, Variables vars) throws Exception {
        String base = suite.baseUrl == null ? "" : vars.substitute(suite.baseUrl);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + vars.substitute(req.path)))
                .timeout(Duration.ofSeconds(30));

        boolean hasContentType = false;
        for (Map.Entry<String, String> h : req.headers.entrySet()) {
            builder.header(h.getKey(), vars.substitute(h.getValue()));
            if (h.getKey().equalsIgnoreCase("Content-Type")) hasContentType = true;
        }

        HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.noBody();
        if (req.body != null) {
            body = HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(vars.substitute(req.body)));
            if (!hasContentType) builder.header("Content-Type", "application/json");
        }

        return builder.method(req.method.toUpperCase(), body).build();
    }

    private Models.Expect substituteExpect(Models.Expect expect, Variables vars) {
        if (expect == null) return null;
        Models.Expect copy = new Models.Expect();
        copy.status = expect.status;
        copy.maxTime = expect.maxTime;
        copy.fields.putAll(expect.fields);
        for (Map.Entry<String, String> h : expect.headers.entrySet()) {
            copy.headers.put(h.getKey(), vars.substitute(h.getValue()));
        }
        copy.body = vars.substitute(expect.body);
        return copy;
    }

    /** Stores values from the response so later tests can use them as ${name}. */
    private void saveVariables(Models.TestCase test, String body, Variables vars, Models.TestResult result) {
        if (test.save.isEmpty()) return;

        JsonNode json;
        try {
            json = MAPPER.readTree(body);
        } catch (Exception e) {
            result.errors.add("Could not save variables: response is not valid JSON");
            return;
        }

        for (Map.Entry<String, String> entry : test.save.entrySet()) {
            JsonNode found = Variables.extract(json, entry.getValue());
            if (found == null || found.isNull()) {
                result.errors.add("Could not save '" + entry.getKey() + "': nothing found at '" + entry.getValue() + "'");
            } else {
                vars.set(entry.getKey(), found.isValueNode() ? found.asText() : found.toString());
            }
        }
    }
}
