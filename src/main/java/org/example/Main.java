package org.example;

import org.example.study.StudyRunner;
import org.example.study.StudyConsoleExample;
import org.example.study.StudyParityRunner;

import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("study-example")) {
            StudyConsoleExample.run(args.length > 1 ? args[1] : "every-a-then-every-b-and-c");
            return;
        }
        if (args.length > 0 && args[0].equals("study-compare")) {
            StudyParityRunner.runCatalogComparison();
            return;
        }
        if (args.length > 0 && args[0].equals("study")) {
            Path outputDir = Path.of(args.length > 1 ? args[1] : "target/pattern-study");
            var traces = StudyRunner.generate(outputDir);
            StudyRunner.printSummary(traces, outputDir);
            return;
        }
        if (args.length > 0 && args[0].equals("study-yaml")) {
            Path yamlPath = Path.of(args.length > 1 ? args[1] : "src/main/resources/scenarios");
            Path outputDir = Path.of(args.length > 2 ? args[2] : "target/pattern-study-yaml");
            var traces = StudyRunner.generateFromYaml(yamlPath, outputDir);
            StudyRunner.printSummary(traces, outputDir);
            return;
        }
        if (args.length > 0 && args[0].equals("study-web")) {
            Path outputDir = Path.of(args.length > 1 ? args[1] : "target/pattern-study");
            int port = args.length > 2 ? Integer.parseInt(args[2]) : 8080;
            StudyRunner.serve(outputDir, port);
            return;
        }
        if (args.length > 0 && args[0].equals("study-web-yaml")) {
            Path yamlPath = Path.of(args.length > 1 ? args[1] : "src/main/resources/scenarios");
            Path outputDir = Path.of(args.length > 2 ? args[2] : "target/pattern-study-yaml");
            int port = args.length > 3 ? Integer.parseInt(args[3]) : 8080;
            StudyRunner.serveFromYaml(yamlPath, outputDir, port);
            return;
        }
        EsperPatternDemo.runAll();
    }
}
