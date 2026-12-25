package runner;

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
        for (Models.TestCase test : suite.tests) {
            result.results.add(runTest(suite, test));
        }
        return result;
    }

    private Models.TestResult runTest(Models.Suite suite, Models.TestCase test) {
        Models.TestResult result = new Models.TestResult();
        result.name = test.name;
        long start = System.currentTimeMillis();

        try {
            if (test.request == null || test.request.path == null) {
                throw new IllegalArgumentException("test needs a request with a path");
            }
            HttpRequest request = buildRequest(suite, test.request);
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            result.status = response.statusCode();
            result.errors.addAll(Asserter.check(test.expect, response.statusCode(), response.body()));
        } catch (Exception e) {
            result.errors.add("Request failed: " + e.getMessage());
        }

        result.millis = System.currentTimeMillis() - start;
        result.passed = result.errors.isEmpty();
        return result;
    }

    private HttpRequest buildRequest(Models.Suite suite, Models.Request req) throws Exception {
        String base = suite.baseUrl == null ? "" : suite.baseUrl;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + req.path))
                .timeout(Duration.ofSeconds(30));

        boolean hasContentType = false;
        for (Map.Entry<String, String> h : req.headers.entrySet()) {
            builder.header(h.getKey(), h.getValue());
            if (h.getKey().equalsIgnoreCase("Content-Type")) hasContentType = true;
        }

        HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.noBody();
        if (req.body != null) {
            body = HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(req.body));
            if (!hasContentType) builder.header("Content-Type", "application/json");
        }

        return builder.method(req.method.toUpperCase(), body).build();
    }
}
