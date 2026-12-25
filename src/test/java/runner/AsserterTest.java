package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpHeaders;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AsserterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpHeaders JSON_HEADERS = HttpHeaders.of(
            Map.of("Content-Type", List.of("application/json; charset=utf-8")),
            (name, value) -> true);

    private static JsonNode json(String text) throws Exception {
        return MAPPER.readTree(text);
    }

    private static List<String> check(Models.Expect expect, int status, String body) {
        return Asserter.check(expect, status, body, JSON_HEADERS, 50);
    }

    // ---- status ----

    @Test
    void noExpectationsAlwaysPass() {
        assertTrue(Asserter.check(null, 500, "", JSON_HEADERS, 50).isEmpty());
    }

    @Test
    void matchingStatusPasses() {
        Models.Expect e = new Models.Expect();
        e.status = 200;
        assertTrue(check(e, 200, "{}").isEmpty());
    }

    @Test
    void differentStatusReportsBothNumbers() {
        Models.Expect e = new Models.Expect();
        e.status = 200;
        assertEquals(List.of("Expected status 200 but got 404"), check(e, 404, "{}"));
    }

    // ---- body ----

    @Test
    void extraFieldsInTheResponseAreIgnored() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{\"id\":1}");
        assertTrue(check(e, 200, "{\"id\":1,\"extra\":\"ignored\"}").isEmpty());
    }

    @Test
    void bodyMismatchNamesThePath() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{\"user\":{\"id\":1}}");
        assertEquals(List.of("$.user.id: expected 1 but got 2"),
                check(e, 200, "{\"user\":{\"id\":2}}"));
    }

    @Test
    void numbersAreComparedByValue() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{\"price\":1}");
        assertTrue(check(e, 200, "{\"price\":1.0}").isEmpty());
    }

    @Test
    void missingFieldIsReported() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{\"name\":\"x\"}");
        assertEquals(List.of("$.name: missing in response"), check(e, 200, "{}"));
    }

    @Test
    void arraysAreComparedByPosition() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{\"tags\":[\"a\"]}");
        assertTrue(check(e, 200, "{\"tags\":[\"a\",\"b\"]}").isEmpty());

        e.body = json("{\"tags\":[\"a\",\"b\"]}");
        assertEquals(List.of("$.tags: expected at least 2 items but got 1"),
                check(e, 200, "{\"tags\":[\"a\"]}"));
    }

    @Test
    void invalidJsonIsReportedOnce() throws Exception {
        Models.Expect e = new Models.Expect();
        e.body = json("{}");
        e.fields.put("id", "number");
        assertEquals(List.of("Response body is not valid JSON"), check(e, 200, "not json"));
    }

    // ---- response time ----

    @Test
    void responseTimeAtTheLimitPasses() {
        Models.Expect e = new Models.Expect();
        e.maxTime = 500L;
        assertTrue(Asserter.check(e, 200, "{}", JSON_HEADERS, 500).isEmpty());
    }

    @Test
    void responseTimeOverTheLimitFails() {
        Models.Expect e = new Models.Expect();
        e.maxTime = 500L;
        assertEquals(List.of("Response took 501 ms, the limit is 500 ms"),
                Asserter.check(e, 200, "{}", JSON_HEADERS, 501));
    }

    // ---- headers ----

    @Test
    void headerCheckIgnoresCase() {
        Models.Expect e = new Models.Expect();
        e.headers.put("content-type", "APPLICATION/JSON");
        assertTrue(check(e, 200, "{}").isEmpty());
    }

    @Test
    void missingHeaderIsReported() {
        Models.Expect e = new Models.Expect();
        e.headers.put("X-Request-Id", "abc");
        assertEquals(List.of("Header 'X-Request-Id' is missing"), check(e, 200, "{}"));
    }

    @Test
    void wrongHeaderValueShowsWhatWasReturned() {
        Models.Expect e = new Models.Expect();
        e.headers.put("Content-Type", "text/html");
        assertEquals(List.of("Header 'Content-Type': expected it to contain 'text/html' "
                        + "but got 'application/json; charset=utf-8'"),
                check(e, 200, "{}"));
    }

    // ---- field types ----

    @Test
    void allFieldTypesCanBeChecked() {
        Models.Expect e = new Models.Expect();
        e.fields.put("id", "number");
        e.fields.put("name", "string");
        e.fields.put("tags", "array");
        e.fields.put("owner.email", "string");
        e.fields.put("owner", "object");
        e.fields.put("active", "boolean");
        e.fields.put("note", "null");
        e.fields.put("anything", "exists");

        String body = "{\"id\":1,\"name\":\"x\",\"tags\":[],\"owner\":{\"email\":\"a@b.c\"},"
                + "\"active\":true,\"note\":null,\"anything\":false}";
        assertTrue(check(e, 200, body).isEmpty());
    }

    @Test
    void wrongFieldTypeSaysWhatWasFound() {
        Models.Expect e = new Models.Expect();
        e.fields.put("id", "number");
        assertEquals(List.of("Field 'id': expected type number but got string"),
                check(e, 200, "{\"id\":\"1\"}"));
    }

    @Test
    void missingFieldIsReportedByPath() {
        Models.Expect e = new Models.Expect();
        e.fields.put("owner.email", "string");
        assertEquals(List.of("Field 'owner.email' is missing in the response"),
                check(e, 200, "{\"owner\":{}}"));
    }

    @Test
    void unknownTypeNameGivesHelp() {
        Models.Expect e = new Models.Expect();
        e.fields.put("id", "integer");
        List<String> errors = check(e, 200, "{\"id\":1}");
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("unknown type 'integer'"), errors.get(0));
    }
}
