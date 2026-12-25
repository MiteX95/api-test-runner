package runner;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs real YAML suites against a tiny HTTP server inside the test, so no internet is needed.
 * The server has a login (returns a token), a protected /me and a /users/7 endpoint.
 */
class TestRunnerTest {

    private static final String TOKEN = "super-secret-token-123";

    private static HttpServer server;
    private static String baseUrl;

    @TempDir
    Path dir;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", ex -> reply(ex, 200, "{\"token\":\"" + TOKEN + "\",\"id\":7}"));
        server.createContext("/me", ex -> {
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            if (("Bearer " + TOKEN).equals(auth)) {
                reply(ex, 200, "{\"id\":7,\"name\":\"Tester\"}");
            } else {
                reply(ex, 401, "{\"error\":\"unauthorized\"}");
            }
        });
        server.createContext("/users/7", ex -> reply(ex, 200, "{\"id\":7,\"name\":\"Tester\"}"));
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    /** Saves the YAML (with BASE_URL replaced), loads it like the real tool does, and runs it. */
    private Models.SuiteResult run(TestRunner runner, String yaml) throws IOException {
        Path file = Files.createTempFile(dir, "suite", ".yaml");
        Files.writeString(file, yaml.replace("BASE_URL", baseUrl));
        return runner.run(SuiteLoader.load(file).get(0));
    }

    private Models.SuiteResult run(String yaml) throws IOException {
        return run(new TestRunner(), yaml);
    }

    private static String allErrors(Models.SuiteResult result) {
        StringBuilder sb = new StringBuilder();
        for (Models.TestResult r : result.results) {
            sb.append(r.name).append(": ").append(r.errors).append("\n");
        }
        return sb.toString();
    }

    private static final String LOGIN_AND_SAVE = """
              - name: login
                request:
                  method: POST
                  path: /login
                expect:
                  status: 200
                  fields:
                    token: string
                save:
                  token: token
                  userId: id
            """;

    @Test
    void savedValuesAreUsedByLaterRequests() throws IOException {
        Models.SuiteResult result = run("""
                suite: Chain
                baseUrl: BASE_URL
                tests:
                """ + LOGIN_AND_SAVE + """
                  - name: protected call with the saved token
                    request:
                      path: /me
                      headers:
                        Authorization: "Bearer ${token}"
                    expect:
                      status: 200
                      body:
                        name: Tester
                  - name: path built from the saved id
                    request:
                      path: /users/${userId}
                    expect:
                      status: 200
                """);

        assertEquals(3, result.passedCount(), allErrors(result));
        assertEquals(0, result.failed());
    }

    @Test
    void aFailedStatusCheckMarksTheTestAsFailed() throws IOException {
        Models.SuiteResult result = run("""
                suite: Auth
                baseUrl: BASE_URL
                tests:
                  - name: no token
                    request:
                      path: /me
                    expect:
                      status: 200
                """);

        Models.TestResult test = result.results.get(0);
        assertFalse(test.passed);
        assertEquals(401, test.status);
        assertEquals(List.of("Expected status 200 but got 401"), test.errors);
    }

    @Test
    void secretsNeverAppearInErrorMessages() throws IOException {
        Models.SuiteResult result = run("""
                suite: Hide
                baseUrl: BASE_URL
                tests:
                  - name: login with a wrong expectation
                    request:
                      method: POST
                      path: /login
                    expect:
                      status: 200
                      body:
                        token: wrong
                    save:
                      token: token
                """);

        List<String> errors = result.results.get(0).errors;
        assertEquals(List.of("$.token: expected \"wrong\" but got \"***\""), errors);
        assertFalse(errors.toString().contains(TOKEN));
    }

    @Test
    void usingAnUnknownVariableFailsWithAClearMessage() throws IOException {
        Models.SuiteResult result = run("""
                suite: Unknown
                baseUrl: BASE_URL
                tests:
                  - name: uses a variable nobody set
                    request:
                      path: /users/${nope}
                """);

        assertEquals(List.of("Request failed: Unknown variable ${nope}"), result.results.get(0).errors);
    }

    @Test
    void savingFromAMissingPathIsReported() throws IOException {
        Models.SuiteResult result = run("""
                suite: Save
                baseUrl: BASE_URL
                tests:
                  - name: login
                    request:
                      method: POST
                      path: /login
                    save:
                      x: not.there
                """);

        assertEquals(List.of("Could not save 'x': nothing found at 'not.there'"),
                result.results.get(0).errors);
    }

    @Test
    void startingVariablesOfTheSuiteAreAvailable() throws IOException {
        Models.SuiteResult result = run("""
                suite: Vars
                baseUrl: BASE_URL
                variables:
                  who: Tester
                tests:
                  - name: expects the variable
                    request:
                      path: /users/7
                    expect:
                      status: 200
                      body:
                        name: "${who}"
                """);

        assertEquals(1, result.passedCount(), allErrors(result));
    }

    @Test
    void variablesDoNotLeakFromOneSuiteToTheNext() throws IOException {
        TestRunner runner = new TestRunner();

        Models.SuiteResult first = run(runner, """
                suite: First
                baseUrl: BASE_URL
                tests:
                """ + LOGIN_AND_SAVE);
        assertEquals(1, first.passedCount(), allErrors(first));

        Models.SuiteResult second = run(runner, """
                suite: Second
                baseUrl: BASE_URL
                tests:
                  - name: uses the token without logging in
                    request:
                      path: /me
                      headers:
                        Authorization: "Bearer ${token}"
                """);

        assertTrue(second.results.get(0).errors.get(0).contains("Unknown variable ${token}"),
                allErrors(second));
    }
}
