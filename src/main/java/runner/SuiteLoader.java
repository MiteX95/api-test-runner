package runner;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Reads one YAML file, or every .yaml/.yml file in a folder. */
public class SuiteLoader {

    private static final YAMLMapper MAPPER = new YAMLMapper();

    public static List<Models.Suite> load(Path path) throws IOException {
        List<Path> files;
        if (Files.isDirectory(path)) {
            try (Stream<Path> walk = Files.walk(path)) {
                files = walk
                        .filter(p -> p.toString().endsWith(".yaml") || p.toString().endsWith(".yml"))
                        .sorted()
                        .collect(Collectors.toList());
            }
        } else {
            files = List.of(path);
        }

        List<Models.Suite> suites = new ArrayList<>();
        for (Path file : files) {
            try {
                suites.add(MAPPER.readValue(file.toFile(), Models.Suite.class));
            } catch (IOException e) {
                throw new IOException("Could not read " + file + ": " + e.getMessage(), e);
            }
        }
        return suites;
    }

    /** Keeps only tests with this tag, and drops suites that end up empty. */
    public static void filterByTag(List<Models.Suite> suites, String tag) {
        for (Models.Suite suite : suites) {
            suite.tests.removeIf(test -> test.tags.stream().noneMatch(tag::equalsIgnoreCase));
        }
        suites.removeIf(suite -> suite.tests.isEmpty());
    }
}
