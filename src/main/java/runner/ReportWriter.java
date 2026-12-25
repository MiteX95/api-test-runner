package runner;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Prints results to the terminal and saves them as JSON and HTML reports. */
public class ReportWriter {

    private static final String CSS = """
            body { font-family: system-ui, "Segoe UI", Arial, sans-serif; margin: 0; padding: 24px; background: #f5f6f8; color: #1f2933; }
            .page { max-width: 960px; margin: 0 auto; }
            h1 { margin: 0 0 4px; }
            h2 { margin: 32px 0 8px; font-size: 1.15rem; }
            .meta { color: #6b7280; margin: 0 0 20px; }
            .summary { display: flex; justify-content: space-between; align-items: center; padding: 16px 20px; border-radius: 8px; color: #fff; font-size: 1.2rem; font-weight: 600; }
            .summary span { font-size: 0.95rem; font-weight: 400; }
            .summary.ok { background: #1f9d55; }
            .summary.bad { background: #cc3333; }
            .wrap { overflow-x: auto; }
            table { width: 100%; border-collapse: collapse; background: #fff; border-radius: 8px; overflow: hidden; box-shadow: 0 1px 3px rgba(0,0,0,0.08); }
            th, td { text-align: left; padding: 10px 14px; border-bottom: 1px solid #e5e7eb; vertical-align: top; }
            th { background: #f0f2f5; font-size: 0.8rem; text-transform: uppercase; letter-spacing: 0.04em; color: #4b5563; }
            tr:last-child td { border-bottom: none; }
            .badge { font-weight: 700; white-space: nowrap; }
            tr.pass .badge { color: #1f9d55; }
            tr.fail { background: #fdf0f0; }
            tr.fail .badge { color: #cc3333; }
            .time { white-space: nowrap; color: #6b7280; }
            .err { font-family: Consolas, monospace; font-size: 0.85rem; margin-bottom: 4px; }
            """;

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

    /** A single self-contained HTML page that can be opened in a browser or emailed. */
    public static void writeHtml(List<Models.SuiteResult> suites, String environment, Path file) throws IOException {
        long passed = 0, failed = 0;
        for (Models.SuiteResult suite : suites) {
            passed += suite.passedCount();
            failed += suite.failed();
        }

        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"UTF-8\">\n");
        h.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        h.append("<title>API test report</title>\n<style>\n").append(CSS).append("</style>\n</head>\n<body>\n");
        h.append("<div class=\"page\">\n<h1>API test report</h1>\n<p class=\"meta\">");
        h.append(escape(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))));
        if (environment != null) {
            h.append(" &middot; environment: ").append(escape(environment));
        }
        h.append("</p>\n");

        h.append("<div class=\"summary ").append(failed == 0 ? "ok" : "bad").append("\">");
        h.append(failed == 0 ? "All tests passed" : failed + " of " + (passed + failed) + " tests failed");
        h.append("<span>").append(passed).append(" passed &middot; ").append(failed).append(" failed</span></div>\n");

        for (Models.SuiteResult suite : suites) {
            h.append("<h2>").append(escape(suite.name)).append("</h2>\n<div class=\"wrap\">\n<table>\n");
            h.append("<tr><th>Result</th><th>Test</th><th>Time</th><th>Details</th></tr>\n");
            for (Models.TestResult r : suite.results) {
                h.append("<tr class=\"").append(r.passed ? "pass" : "fail").append("\">");
                h.append("<td class=\"badge\">").append(r.passed ? "PASS" : "FAIL").append("</td>");
                h.append("<td>").append(escape(r.name)).append("</td>");
                h.append("<td class=\"time\">").append(r.millis).append(" ms</td><td>");
                for (String error : r.errors) {
                    h.append("<div class=\"err\">").append(escape(error)).append("</div>");
                }
                h.append("</td></tr>\n");
            }
            h.append("</table>\n</div>\n");
        }
        h.append("</div>\n</body>\n</html>\n");

        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, h.toString(), StandardCharsets.UTF_8);
        System.out.println("Report saved to " + file);
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
