# EPL Patterns Native

This project contains two related ways to explore EPL patterns:

- An Esper-backed demo runner that executes real Esper 9.0.0 EPL pattern statements.
- An independent pattern-study library that models a focused pattern language separately from Esper, with explicit automata state, `every` spawning behavior, `within` expiration, DOT export, and a browser viewer.

The independent study library is intended for expressivity research, especially for comparing how patterns such as `every A -> B`, `every (A -> B)`, and `A -> every B` create different concurrent automata in memory.

## Requirements

- Java 21
- Maven
- Internet access for first dependency download
- Internet access in the browser for the web viewer, because it loads Viz.js from a CDN

On this machine, Java 21 is available at:

```bash
/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

If your shell default Java is not 21, prefix commands with:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

IntelliJ should also use a Java 21 Project SDK and language level.

## Run Tests

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn test
```

## Run The Esper EPL Examples

With no arguments, `Main` runs the Esper-backed examples:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main
```

This prints each EPL statement, sends example events, advances Esper external time where needed, and prints the matches.

## Run The Simulator Without The WebUI

To run a small console example directly against the independent simulator, use:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-example'
```

By default this runs the scenario `every-a-then-every-b-and-c`. You can pass a different scenario id:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-example every-a-then-every-b'
```

The console example prints:

- the scenario id and description
- the fluent-DSL debug form
- the EPL pattern and full EPL statement generated through Esper SODA
- each simulator step with active counts and emitted matches

## Compare The Catalog Against Esper

To run the current catalog through both the independent simulator and Esper and print a parity summary:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-compare'
```

This uses the generated EPL syntax from the fluent DSL, executes it in Esper with external time, and compares per-step emitted matches with the simulator trace.

## Use The Fluent API As A Library

You can use the independent pattern-study API directly from Java without the WebUI.

The main reusable entry points are:

- `org.example.study.pattern.Patterns` for the fluent pattern DSL
- `org.example.study.expr.Expressions` for event filters and tagged references
- `org.example.study.epl.PatternEplParser` to parse supported EPL pattern expressions into the fluent API
- `org.example.study.epl.PatternEplPrinter` to render the fluent API back to EPL through Esper SODA
- `org.example.study.sim.PatternRunner` to feed events incrementally and inspect the current trace at any time
- `org.example.study.sim.PatternSimulator` to execute the pattern in the independent simulator

Example:

```java
import org.example.study.StudyEvent;
import org.example.study.expr.Expressions;
import org.example.study.epl.PatternEplParser;
import org.example.study.epl.PatternEplPrinter;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.example.study.sim.EventStep;
import org.example.study.sim.PatternSimulator;

import java.time.Duration;
import java.util.List;

public class Demo {
    public static void main(String[] args) {
        Pattern pattern = Patterns.event("A").as("a").every().followedBy(
            Patterns.event("B").as("b")
                .where(Expressions.field("id").eq(Expressions.tag("a", "id")))
                .build()
                .within(Duration.ofSeconds(10))
        );

        PatternEplPrinter printer = new PatternEplPrinter();
        System.out.println(printer.toPatternEpl(pattern));
        System.out.println(printer.toStatementEpl(pattern));

        Pattern reparsed = new PatternEplParser()
            .parsePattern("every a=A -> b=B(id=a.id) where timer:within(10.0d)");

        var trace = new PatternSimulator().simulate(
            "demo",
            "demo",
            reparsed,
            List.of(
                new EventStep(1_000, StudyEvent.of("A", "id", "1")),
                new EventStep(2_000, StudyEvent.of("B", "id", "1"))
            )
        );

        System.out.println(trace.frames().getLast().matches());
    }
}
```

Incremental example with `PatternRunner`:

```java
import org.example.study.StudyEvent;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.example.study.sim.PatternRunner;

public class IncrementalDemo {
    public static void main(String[] args) {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.event("B").as("b").build());

        PatternRunner runner = new PatternRunner("demo", "incremental demo", pattern);

        runner.send(1_000, StudyEvent.of("A", "id", "A1"));
        System.out.println(runner.currentFrame());

        runner.send(2_000, StudyEvent.of("A", "id", "A2"));
        runner.send(3_000, StudyEvent.of("B", "id", "B1"));

        // Print the full trace accumulated so far at any point.
        System.out.println(runner.formatCurrentTrace());

        // Or advance time without sending an event.
        runner.advanceTime(12_000);
    }
}
```

Use `accept(...)` when you already have an `EventStep` or `TimeStep`, `send(...)` as the shorthand for a normal event, and `advanceTime(...)` for a time-only step.

To use this code from another Maven project:

1. Run `mvn install` in this repository.
2. Add this dependency:

```xml
<dependency>
  <groupId>org.example</groupId>
  <artifactId>epl-patterns-native</artifactId>
  <version>1.0-SNAPSHOT</version>
</dependency>
```

Today the reusable surface is effectively everything under `org.example.study.*`, while `org.example.*` contains the demo runners and app entrypoints.

## Generate Pattern-Study DOT Files

Run the independent simulator and write DOT files under `target/pattern-study`:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args=study
```

You can choose another output directory:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study target/my-pattern-output'
```

Each scenario gets its own directory with:

- `final.dot`
- `frame-000.dot`, `frame-001.dot`, etc.

The generated frames show active, completed, and expired automata over time.

## Generate DOT Files From YAML Input Streams

YAML scenarios let you keep the pattern choice and input stream data outside Java code. A YAML scenario can define either:

- `patternId` to reference a built-in catalog pattern
- `pattern` to include the actual EPL pattern expression inline

Exactly one of `patternId` or `pattern` must be provided.

Run all YAML files in the default scenario directory:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-yaml src/main/resources/scenarios target/pattern-study-yaml'
```

Run a single YAML file:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-yaml src/main/resources/scenarios/correlation.yaml target/pattern-study-yaml'
```

YAML format:

```yaml
scenarios:
  - id: yaml-every-a-then-b
    name: YAML every A -> B
    description: Multiple A events create concurrent B watchers.
    patternId: every-a-then-b
    stream:
      - time: 1000
        type: A
        fields:
          id: A1
      - time: 2000
        type: A
        fields:
          id: A2
      - time: 3000
        type: B
        fields:
          id: B1
      - time: 4000
        type: time
```

Inline pattern format:

```yaml
scenarios:
  - id: yaml-inline-every-a-then-every-b-and-c
    name: YAML inline every A -> every B and C
    description: The pattern is provided directly as EPL.
    pattern: every a=A -> every b=B and c=C
    stream:
      - time: 1000
        type: A
        fields:
          id: A1
      - time: 2000
        type: B
        fields:
          id: B1
      - time: 3000
        type: C
        fields:
          id: C1
```

You can also link a CSV file instead of embedding the stream:

```yaml
scenarios:
  - id: yaml-file-long-correlated
    name: YAML file-backed long correlated stream
    description: A longer correlated stream with noise B events and out-of-order completions.
    patternId: correlated-every-a-then-b
    streamFile: streams/long-correlated.csv
```

CSV stream format:

```csv
time,type,id
1000,A,order-001
1100,A,order-002
1400,B,order-002
```

Required CSV columns are `time` and `type`. Any additional columns become event fields. A row with `type` set to `time` creates a time-only step.

Available sample files:

- `src/main/resources/scenarios/every-variants.yaml`
- `src/main/resources/scenarios/inline-patterns.yaml`
- `src/main/resources/scenarios/within-comparison.yaml`
- `src/main/resources/scenarios/correlation.yaml`
- `src/main/resources/scenarios/file-backed-streams.yaml`
- `src/main/resources/scenarios/streams/long-every-within.csv`
- `src/main/resources/scenarios/streams/long-correlated.csv`

Available `patternId` values:

- `baseline-a-then-b`
- `every-a-then-b`
- `every-group-a-then-b`
- `a-then-every-b`
- `every-a-then-every-b`
- `every-a-then-b-within`
- `every-a-then-b-unbounded`
- `every-a-then-every-b-and-c`
- `a-then-b-or-c`
- `correlated-every-a-then-b`
- `correlated-every-a-then-every-b`
- `correlated-every-a-then-every-b-then-every-c`

## Run The Web Viewer

Start the step-by-step browser viewer:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-web target/pattern-study 8080'
```

Open:

```text
http://localhost:8080
```

The viewer lets you select a scenario and move through frames one step at a time. It renders DOT graphs in the browser using Viz.js.

When the viewer is running from the default catalog or from a YAML path, you can edit the YAML files on disk and click `Reload YAML Scenarios` in the UI. The server reloads the YAML scenarios directly from disk, rebuilds the in-memory traces, and updates the scenario list without recompiling or restarting the project.

The graph view is split into:

- A canonical operator automaton. For `every A -> every B`, this shows the `every A` spawn/restart point and the `every B` emit/restart loop.
- Runtime automata instances. Each instance is rendered as a mini state machine with its current state highlighted.
- Dashed spawn edges. These link the exact parent state that spawned a copy to the spawned automaton's start state.
- An active-count timeline. Each bar is a frame, and clicking a bar jumps to that frame.

To run the viewer from YAML scenarios:

```bash
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-web-yaml src/main/resources/scenarios target/pattern-study-yaml 8080'
```

## Implemented Study Scenarios

The scenario catalog currently includes:

- `A -> B` baseline sequence
- `every A -> B`
- `every (A -> B)`
- `A -> every B`
- `every A -> every B`
- `every A -> B within 10s`
- The same sequence without `within`
- `every A -> (B and C)`
- `(A -> B) or (A -> C)`
- `every a=A -> b=B(id = a.id)`

## Code Map

- `org.example.EsperPatternDemo`: Esper-backed examples.
- `org.example.study.pattern`: independent pattern AST and fluent DSL.
- `org.example.study.expr`: mini expression DSL for filters and tagged references.
- `org.example.study.epl.PatternEplParser`: simple EPL pattern-expression parser back into the fluent DSL.
- `org.example.study.epl.PatternEplPrinter`: Esper SODA-backed EPL renderer for the fluent DSL.
- `org.example.study.epl.EsperParityHarness`: per-step Esper-vs-simulator comparison runner.
- `org.example.study.sim.PatternRunner`: incremental runner for feeding one step at a time and printing the current trace.
- `org.example.study.sim`: deterministic simulator, automata snapshots, and trace frames.
- `org.example.study.visual.DotExporter`: DOT/Graphviz export.
- `org.example.study.visual.VisualAutomaton`: visualization model for runtime mini state machines.
- `org.example.study.web.StudyWebServer`: lightweight browser viewer.
- `org.example.study.ScenarioCatalog`: built-in research scenarios.
- `org.example.study.StudyConsoleExample`: non-WebUI simulator example runner.
- `org.example.study.StudyParityRunner`: catalog parity CLI against Esper.
- `org.example.study.yaml.YamlScenarioLoader`: YAML-backed scenario stream loader.

## Notes On Semantics

This is not a complete Esper clone. It is an explicit study model designed to make pattern expressivity and memory behavior visible.

In particular:

- `every` is modeled as a spawning operator.
- `within` expires active partial automata.
- Expired and completed automata remain in historical trace frames for visualization.
- “Joins” in this v1 mean pattern conjunction through `and`, not full EPL stream/window joins.
