package runner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuiteLoaderTest {

    @TempDir
    Path dir;

    @Test
    void readsAllPartsOfASuite() throws IOException {
        Path file = dir.resolve("demo.yaml");
        Files.writeString(file, """
                suite: Demo
                baseUrl: http://localhost
                variables:
                  user: bob
                tests:
                  - name: first
                    request:
                      path: /a
                    expect:
                      status: 200
                      maxTime: 500
                      headers:
                        Content-Type: json
                      fields:
                        id: number
                    save:
                      userId: data.id
                """);

        List<Models.Suite> suites = SuiteLoader.load(file);

        assertEquals(1, suites.size());
        Models.Suite suite = suites.get(0);
        assertEquals("Demo", suite.suite);
        assertEquals("http://localhost", suite.baseUrl);
        assertEquals("bob", suite.variables.get("user"));

        Models.TestCase test = suite.tests.get(0);
        assertEquals("first", test.name);
        assertEquals("GET", test.request.method);              // the default method
        assertEquals("/a", test.request.path);
        assertEquals(200, test.expect.status.intValue());
        assertEquals(500L, test.expect.maxTime.longValue());
        assertEquals("json", test.expect.headers.get("Content-Type"));
        assertEquals("number", test.expect.fields.get("id"));
        assertEquals("data.id", test.save.get("userId"));
    }

    @Test
    void loadsEveryYamlFileInAFolderInNameOrder() throws IOException {
        Files.writeString(dir.resolve("b.yml"), "suite: B\ntests: []\n");
        Files.writeString(dir.resolve("a.yaml"), "suite: A\ntests: []\n");
        Files.writeString(dir.resolve("notes.txt"), "not a test file");

        List<Models.Suite> suites = SuiteLoader.load(dir);

        assertEquals(2, suites.size());
        assertEquals("A", suites.get(0).suite);
        assertEquals("B", suites.get(1).suite);
    }

    @Test
    void anEmptyFolderGivesNoSuites() throws IOException {
        assertTrue(SuiteLoader.load(dir).isEmpty());
    }

    @Test
    void aMisspelledKeyIsAnErrorThatNamesTheFile() throws IOException {
        Path file = dir.resolve("bad.yaml");
        Files.writeString(file, "suite: X\nbogus: 1\n");

        IOException e = assertThrows(IOException.class, () -> SuiteLoader.load(file));

        assertTrue(e.getMessage().contains("bad.yaml"), e.getMessage());
    }
}
