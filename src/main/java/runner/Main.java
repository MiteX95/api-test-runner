package runner;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class Main {

    public static void main(String[] args) throws Exception {
        Path testsPath = Paths.get(args.length > 0 ? args[0] : "tests");

        List<Models.Suite> suites = SuiteLoader.load(testsPath);
        if (suites.isEmpty()) {
            System.out.println("No .yaml test files found in " + testsPath);
            System.exit(2);
        }

        TestRunner runner = new TestRunner();
        List<Models.SuiteResult> results = new ArrayList<>();
        for (Models.Suite suite : suites) {
            results.add(runner.run(suite));
        }

        ReportWriter.print(results);
        ReportWriter.writeJson(results, Paths.get("reports", "report.json"));

        // A non-zero exit code lets CI systems (GitHub Actions etc.) fail the build.
        boolean anyFailed = results.stream().anyMatch(r -> r.failed() > 0);
        System.exit(anyFailed ? 1 : 0);
    }
}
