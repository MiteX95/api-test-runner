package runner;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Prints results to the terminal and saves them as a JSON report. */
public class ReportWriter {

    public static void print(List<Models.SuiteResult> suites) {
        long passed = 0, failed = 0;

        for (Models.SuiteResult suite : suites) {
            System.out.println();
            System.out.println("Suite: " + suite.name);
            for (Models.TestResult r : suite.results) {
                System.out.printf("  %s  %s (%d ms)%n", r.passed ? "PASS" : "FAIL", r.name, r.millis);
                for (String error : r.errors) {
                    System.out.println("        - " + error);
                }
            }
            passed += suite.passedCount();
            failed += suite.failed();
        }

        System.out.println();
        System.out.println("Total: " + (passed + failed) + "  Passed: " + passed + "  Failed: " + failed);
    }

    public static void writeJson(List<Models.SuiteResult> suites, Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(file.toFile(), suites);
        System.out.println("Report saved to " + file);
    }
}
