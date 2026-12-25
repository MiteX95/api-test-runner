package runner;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Usage: [tests-path] [--env name]
 *   tests-path  a folder or a single .yaml file (default: tests)
 *   --env name  load environments/name.yaml and apply it to every suite
 *   --tag name  run only the tests that have this tag
 */
public class Main {

    public static void main(String[] args) throws Exception {
        String testsArg = "tests";
        String envName = null;
        String tag = null;

        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--env")) {
                if (i + 1 >= args.length) {
                    System.out.println("--env needs a name, for example: --env staging");
                    System.exit(2);
                }
                envName = args[++i];
            } else if (args[i].equals("--tag")) {
                if (i + 1 >= args.length) {
                    System.out.println("--tag needs a name, for example: --tag smoke");
                    System.exit(2);
                }
                tag = args[++i];
            } else {
                testsArg = args[i];
            }
        }

        List<Models.Suite> suites;
        try {
            suites = SuiteLoader.load(Paths.get(testsArg));
            if (envName != null) {
                applyEnvironment(suites, loadEnvironment(envName));
            }
        } catch (IOException e) {
            System.out.println(e.getMessage());
            System.exit(2);
            return;
        }

        if (suites.isEmpty()) {
            System.out.println("No .yaml test files found in " + testsArg);
            System.exit(2);
        }

        if (tag != null) {
            SuiteLoader.filterByTag(suites, tag);
            if (suites.isEmpty()) {
                System.out.println("No tests with tag '" + tag + "' in " + testsArg);
                System.exit(2);
            }
            System.out.println("Tag: " + tag);
        }

        if (envName != null) {
            System.out.println("Environment: " + envName);
        }

        TestRunner runner = new TestRunner();
        List<Models.SuiteResult> results = new ArrayList<>();
        for (Models.Suite suite : suites) {
            results.add(runner.run(suite));
        }

        ReportWriter.print(results);
        ReportWriter.writeJson(results, Paths.get("reports", "report.json"));
        ReportWriter.writeHtml(results, envName, Paths.get("reports", "report.html"));

        // A non-zero exit code lets CI systems (GitHub Actions etc.) fail the build.
        boolean anyFailed = results.stream().anyMatch(r -> r.failed() > 0);
        System.exit(anyFailed ? 1 : 0);
    }

    private static Models.Environment loadEnvironment(String name) throws IOException {
        Path folder = Paths.get("environments");
        for (String extension : new String[]{".yaml", ".yml"}) {
            Path file = folder.resolve(name + extension);
            if (Files.exists(file)) {
                try {
                    return new YAMLMapper().readValue(file.toFile(), Models.Environment.class);
                } catch (IOException e) {
                    throw new IOException("Could not read " + file + ": " + e.getMessage(), e);
                }
            }
        }
        throw new IOException("Environment '" + name + "' not found. Available: " + listEnvironments(folder));
    }

    private static String listEnvironments(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return "none (the 'environments' folder does not exist)";
        try (Stream<Path> files = Files.list(folder)) {
            String names = files
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".yaml") || n.endsWith(".yml"))
                    .map(n -> n.substring(0, n.lastIndexOf('.')))
                    .sorted()
                    .collect(Collectors.joining(", "));
            return names.isEmpty() ? "none" : names;
        }
    }

    private static void applyEnvironment(List<Models.Suite> suites, Models.Environment env) {
        for (Models.Suite suite : suites) {
            if (env.baseUrl != null) {
                suite.baseUrl = env.baseUrl;
            }
            suite.variables.putAll(env.variables);
        }
    }
}
