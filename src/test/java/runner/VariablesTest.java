package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VariablesTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    // ---- placeholders ----

    @Test
    void replacesPlaceholders() {
        Variables v = new Variables();
        v.set("id", "7");
        v.set("name", "bob");
        assertEquals("/users/7/bob", v.substitute("/users/${id}/${name}"));
    }

    @Test
    void textWithoutPlaceholdersIsUnchanged() {
        assertEquals("/plain/path", new Variables().substitute("/plain/path"));
    }

    @Test
    void sameVariableCanBeUsedTwice() {
        Variables v = new Variables();
        v.set("x", "1");
        assertEquals("1-1", v.substitute("${x}-${x}"));
    }

    @Test
    void unknownVariableThrowsWithItsName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new Variables().substitute("${nope}"));
        assertEquals("Unknown variable ${nope}", e.getMessage());
    }

    @Test
    void replacesInsideJsonWithoutChangingTheOriginal() throws Exception {
        Variables v = new Variables();
        v.set("x", "1");
        JsonNode original = MAPPER.readTree("{\"a\":\"${x}\",\"list\":[\"${x}\",5],\"n\":1}");

        JsonNode copy = v.substitute(original);

        assertEquals("{\"a\":\"1\",\"list\":[\"1\",5],\"n\":1}", copy.toString());
        assertEquals("${x}", original.get("a").asText());
    }

    @Test
    void readsVariablesFromTheComputersEnvironment() {
        String path = System.getenv("PATH");
        assumeTrue(path != null && !path.isEmpty());
        assertEquals(path, new Variables().substitute("${env.PATH}"));
    }

    @Test
    void missingEnvironmentVariableGivesAClearMessage() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new Variables().substitute("${env.THIS_VARIABLE_DOES_NOT_EXIST_9271}"));
        assertEquals("Environment variable THIS_VARIABLE_DOES_NOT_EXIST_9271 is not set on this computer",
                e.getMessage());
    }

    // ---- extracting values from a response ----

    private static JsonNode sample() throws Exception {
        return MAPPER.readTree("{\"data\":{\"user\":{\"id\":42}},"
                + "\"items\":[{\"id\":\"a\"},{\"id\":\"b\"}],"
                + "\"matrix\":[[1,2],[3,4]]}");
    }

    @Test
    void extractsNestedValues() throws Exception {
        assertEquals(42, Variables.extract(sample(), "data.user.id").asInt());
    }

    @Test
    void extractsArrayItems() throws Exception {
        assertEquals("b", Variables.extract(sample(), "items[1].id").asText());
        assertEquals(3, Variables.extract(sample(), "matrix[1][0]").asInt());
    }

    @Test
    void acceptsAnOptionalDollarPrefix() throws Exception {
        assertEquals(42, Variables.extract(sample(), "$.data.user.id").asInt());
    }

    @Test
    void returnsNullWhenThePathDoesNotExist() throws Exception {
        assertNull(Variables.extract(sample(), "data.nope"));
        assertNull(Variables.extract(sample(), "items[5].id"));
        assertNull(Variables.extract(sample(), "data.user.id.deeper"));
    }

    // ---- hiding secrets ----

    @Test
    void hidesValuesOfVariablesWithSecretLookingNames() {
        Variables v = new Variables();
        v.set("token", "abc12345");
        v.set("password", "hunter2hunter2");
        v.set("username", "emilys");

        assertEquals("got *** and *** for emilys",
                v.redact("got abc12345 and hunter2hunter2 for emilys"));
    }

    @Test
    void leavesNormalVariablesAlone() {
        Variables v = new Variables();
        v.set("username", "emilys");
        assertEquals("emilys", v.redact("emilys"));
    }

    @Test
    void doesNotHideVeryShortSecrets() {
        Variables v = new Variables();
        v.set("token", "abc");
        assertEquals("abc", v.redact("abc"));
    }

    @Test
    void hidesLongerSecretsFirst() {
        Variables v = new Variables();
        v.set("password", "secret1234");
        v.set("secret", "secret");
        assertEquals("***", v.redact("secret1234"));
    }

    @Test
    void hidesValuesReadFromTheComputersEnvironment() {
        String path = System.getenv("PATH");
        assumeTrue(path != null && path.length() >= 4);

        Variables v = new Variables();
        v.substitute("${env.PATH}");

        assertEquals("my path is ***", v.redact("my path is " + path));
    }
}
