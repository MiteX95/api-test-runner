package runner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Typed variables and tag filtering. */
class FeatureTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void savedNumbersAndBooleansKeepTheirType() throws Exception {
        Variables v = new Variables();
        v.set("id", MAPPER.readTree("7"));
        v.set("active", MAPPER.readTree("true"));

        JsonNode body = v.substitute(MAPPER.readTree("{\"id\":\"${id}\",\"active\":\"${active}\"}"));

        assertEquals("{\"id\":7,\"active\":true}", body.toString());
    }

    @Test
    void aPlaceholderInsideOtherTextBecomesText() throws Exception {
        Variables v = new Variables();
        v.set("id", MAPPER.readTree("7"));

        JsonNode body = v.substitute(MAPPER.readTree("{\"ref\":\"order-${id}\"}"));

        assertEquals("{\"ref\":\"order-7\"}", body.toString());
    }

    @Test
    void savedTextStaysText() throws Exception {
        Variables v = new Variables();
        v.set("code", MAPPER.readTree("\"007\""));

        JsonNode body = v.substitute(MAPPER.readTree("{\"code\":\"${code}\"}"));

        assertEquals("{\"code\":\"007\"}", body.toString());
    }

    private static Models.Suite suiteWithTags(String... tags) {
        Models.Suite suite = new Models.Suite();
        for (String tag : tags) {
            Models.TestCase test = new Models.TestCase();
            test.name = tag;
            test.tags.add(tag);
            suite.tests.add(test);
        }
        return suite;
    }

    @Test
    void onlyTaggedTestsAreKept() {
        List<Models.Suite> suites = new ArrayList<>(List.of(suiteWithTags("smoke", "slow")));

        SuiteLoader.filterByTag(suites, "SMOKE");

        assertEquals(1, suites.get(0).tests.size());
        assertEquals("smoke", suites.get(0).tests.get(0).name);
    }

    @Test
    void suitesWithoutTheTagAreRemoved() {
        List<Models.Suite> suites = new ArrayList<>(List.of(suiteWithTags("slow")));

        SuiteLoader.filterByTag(suites, "smoke");

        assertTrue(suites.isEmpty());
    }
}
