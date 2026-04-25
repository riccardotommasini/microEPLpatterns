package org.example.study.yaml;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import org.example.study.Scenario;
import org.example.study.ScenarioCatalog;
import org.example.study.StudyEvent;
import org.example.study.epl.PatternEplParser;
import org.example.study.pattern.Pattern;
import org.example.study.sim.EventStep;
import org.example.study.sim.InputStep;
import org.example.study.sim.TimeStep;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class YamlScenarioLoader {
    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
    private final PatternEplParser parser = new PatternEplParser();

    public List<Scenario> load(Path path) throws IOException {
        List<Scenario> scenarios = new ArrayList<>();
        if (Files.isDirectory(path)) {
            try (var stream = Files.list(path)) {
                for (Path file : stream
                    .filter(YamlScenarioLoader::isYaml)
                    .sorted()
                    .toList()) {
                    scenarios.addAll(loadFile(file));
                }
            }
            return scenarios;
        }
        return loadFile(path);
    }

    private List<Scenario> loadFile(Path file) throws IOException {
        YamlDocument document = mapper.readValue(file.toFile(), YamlDocument.class);
        if (document.scenarios == null || document.scenarios.isEmpty()) {
            throw new IllegalArgumentException("YAML file has no scenarios: " + file);
        }
        List<Scenario> scenarios = new ArrayList<>();
        for (YamlScenario yamlScenario : document.scenarios) {
            scenarios.add(toScenario(yamlScenario, file));
        }
        return scenarios;
    }

    private Scenario toScenario(YamlScenario yamlScenario, Path source) throws IOException {
        require(yamlScenario.id, "scenario id", source);
        List<InputStep> steps = loadSteps(yamlScenario, source);
        Pattern pattern = loadPattern(yamlScenario, source);
        return new Scenario(
            yamlScenario.id,
            yamlScenario.name == null ? yamlScenario.id : yamlScenario.name,
            yamlScenario.description == null ? "Loaded from " + source : yamlScenario.description,
            pattern,
            steps
        );
    }

    private Pattern loadPattern(YamlScenario yamlScenario, Path source) {
        boolean hasPatternId = yamlScenario.patternId != null && !yamlScenario.patternId.isBlank();
        boolean hasPattern = yamlScenario.pattern != null && !yamlScenario.pattern.isBlank();
        if (hasPatternId == hasPattern) {
            throw new IllegalArgumentException("Scenario " + yamlScenario.id
                + " must define exactly one of patternId or pattern in " + source);
        }
        if (hasPatternId) {
            return ScenarioCatalog.patternById(yamlScenario.patternId);
        }
        return parser.parsePattern(yamlScenario.pattern);
    }

    private List<InputStep> loadSteps(YamlScenario yamlScenario, Path source) throws IOException {
        boolean hasInlineStream = yamlScenario.stream != null;
        boolean hasStreamFile = yamlScenario.streamFile != null && !yamlScenario.streamFile.isBlank();
        if (hasInlineStream == hasStreamFile) {
            throw new IllegalArgumentException("Scenario " + yamlScenario.id + " must define exactly one of stream or streamFile in " + source);
        }
        if (hasStreamFile) {
            return loadCsvSteps(yamlScenario.id, source.resolveSibling(yamlScenario.streamFile).normalize());
        }
        List<InputStep> steps = new ArrayList<>();
        for (YamlStep step : yamlScenario.stream) {
            steps.add(toStep(yamlScenario.id, step, source));
        }
        return steps;
    }

    private List<InputStep> loadCsvSteps(String scenarioId, Path csvFile) throws IOException {
        if (!Files.exists(csvFile)) {
            throw new IllegalArgumentException("Scenario " + scenarioId + " references missing streamFile " + csvFile);
        }
        List<String> lines = Files.readAllLines(csvFile).stream()
            .map(String::trim)
            .filter(line -> !line.isEmpty() && !line.startsWith("#"))
            .toList();
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("CSV stream is empty: " + csvFile);
        }
        List<String> header = parseCsvLine(lines.get(0));
        int timeIndex = header.indexOf("time");
        int typeIndex = header.indexOf("type");
        if (timeIndex < 0 || typeIndex < 0) {
            throw new IllegalArgumentException("CSV stream must contain time and type columns: " + csvFile);
        }
        List<InputStep> steps = new ArrayList<>();
        for (int lineIndex = 1; lineIndex < lines.size(); lineIndex++) {
            List<String> values = parseCsvLine(lines.get(lineIndex));
            if (values.size() != header.size()) {
                throw new IllegalArgumentException("CSV line " + (lineIndex + 1) + " has " + values.size()
                    + " values but header has " + header.size() + " columns in " + csvFile);
            }
            Long time = Long.parseLong(values.get(timeIndex));
            String type = values.get(typeIndex);
            if (type.isBlank() || type.equals("time")) {
                steps.add(new TimeStep(time));
                continue;
            }
            Map<String, Object> fields = new LinkedHashMap<>();
            for (int column = 0; column < header.size(); column++) {
                if (column == timeIndex || column == typeIndex) {
                    continue;
                }
                String value = values.get(column);
                if (!value.isBlank()) {
                    fields.put(header.get(column), parseScalar(value));
                }
            }
            steps.add(new EventStep(time, new StudyEvent(type, fields)));
        }
        return steps;
    }

    private List<String> parseCsvLine(String line) {
        // This small loader intentionally supports simple comma-separated scenario streams.
        // Keep values unquoted or avoid commas inside values.
        return Arrays.stream(line.split(",", -1))
            .map(String::trim)
            .toList();
    }

    private Object parseScalar(String value) {
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) {
            return Boolean.parseBoolean(value);
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ignored) {
        }
        return value;
    }

    private InputStep toStep(String scenarioId, YamlStep step, Path source) {
        if (step.time == null) {
            throw new IllegalArgumentException("Scenario " + scenarioId + " has a stream step without time in " + source);
        }
        if (step.type == null || step.type.equals("time")) {
            return new TimeStep(step.time);
        }
        Map<String, Object> fields = step.fields == null ? Map.of() : new LinkedHashMap<>(step.fields);
        return new EventStep(step.time, new StudyEvent(step.type, fields));
    }

    private static boolean isYaml(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        return name.endsWith(".yaml") || name.endsWith(".yml");
    }

    private static void require(String value, String field, Path source) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + field + " in " + source);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class YamlDocument {
        public List<YamlScenario> scenarios;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class YamlScenario {
        public String id;
        public String name;
        public String description;
        public String patternId;
        public String pattern;
        public String streamFile;
        public List<YamlStep> stream;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class YamlStep {
        public Long time;
        public String type;
        public Map<String, Object> fields;
    }
}
