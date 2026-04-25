# Getting Started

This guide is the fastest way to start using the EPL pattern study project.

## 1. Requirements

- Java 21
- Maven

On this machine:

```bash
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

## 2. Verify The Project

Run the test suite:

```bash
mvn test
```

## 3. Run A First Example

Run the built-in console example:

```bash
mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-example'
```

This runs the independent simulator on `every-a-then-every-b-and-c` and prints the trace step by step.

## 4. Use The Fluent API

The main entry points are:

- `org.example.study.pattern.Patterns`
- `org.example.study.expr.Expressions`
- `org.example.study.sim.PatternRunner`
- `org.example.study.sim.PatternSimulator`
- `org.example.study.epl.PatternEplParser`
- `org.example.study.epl.PatternEplPrinter`

Example:

```java
import org.example.study.StudyEvent;
import org.example.study.pattern.Pattern;
import org.example.study.pattern.Patterns;
import org.example.study.sim.PatternRunner;

public class Demo {
    public static void main(String[] args) {
        Pattern pattern = Patterns.event("A").as("a").every()
            .followedBy(Patterns.event("B").as("b").build());

        PatternRunner runner = new PatternRunner("demo", "demo", pattern);

        runner.send(1_000, StudyEvent.of("A", "id", "A1"));
        runner.send(2_000, StudyEvent.of("A", "id", "A2"));
        runner.send(3_000, StudyEvent.of("B", "id", "B1"));

        System.out.println(runner.formatCurrentTrace());
    }
}
```

Important:

- `send(...)` is the shortcut for a normal event
- `advanceTime(...)` is for time-only steps
- `accept(...)` is the generic method when you already have an `EventStep` or `TimeStep`

## 5. Define A New Event Type

In the study library, event types are just strings plus fields. You do not need a dedicated Java class.

```java
Pattern pattern = Patterns.event("PaymentReceived").as("p")
    .followedBy(Patterns.event("ShipmentSent").as("s").build());

runner.send(1_000, StudyEvent.of(
    "PaymentReceived",
    "orderId", "o-1",
    "amount", 42.0
));
```

For correlation:

```java
Patterns.event("ShipmentSent").as("s")
    .where(Expressions.field("orderId").eq(Expressions.tag("p", "orderId")))
    .build();
```

## 6. Parse EPL Or Print EPL

```java
Pattern pattern = new PatternEplParser()
    .parsePattern("every a=A -> b=B(id=a.id) where timer:within(10.0d)");

String patternEpl = new PatternEplPrinter().toPatternEpl(pattern);
String statementEpl = new PatternEplPrinter().toStatementEpl(pattern);
```

`toStatementEpl(...)` produces a full `select * from pattern [...]` statement you can run in Esper.

## 7. Compare Against Esper

Run the catalog through both the simulator and Esper:

```bash
mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-compare'
```

## 8. Use YAML Scenarios

You can define scenarios in YAML with either:

- `patternId`
- or inline `pattern`

Example:

```yaml
scenarios:
  - id: yaml-inline-example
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

Generate traces from YAML:

```bash
mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-yaml src/main/resources/scenarios target/pattern-study-yaml'
```

## 9. Run The Web Viewer

```bash
mvn -q exec:java -Dexec.mainClass=org.example.Main -Dexec.args='study-web target/pattern-study 8080'
```

Open:

```text
http://localhost:8080
```

You can edit YAML files and click `Reload YAML Scenarios` in the UI without recompiling or restarting.

## 10. Where To Look Next

- [README.md](/Users/rictomm/_Projects/epl-patterns-native/README.md) for the full reference
- [src/main/java/org/example/study/pattern/Patterns.java](/Users/rictomm/_Projects/epl-patterns-native/src/main/java/org/example/study/pattern/Patterns.java) for the fluent DSL
- [src/main/java/org/example/study/sim/PatternRunner.java](/Users/rictomm/_Projects/epl-patterns-native/src/main/java/org/example/study/sim/PatternRunner.java) for incremental execution
- [src/main/java/org/example/study/epl/PatternEplParser.java](/Users/rictomm/_Projects/epl-patterns-native/src/main/java/org/example/study/epl/PatternEplParser.java) for EPL parsing
- [src/main/java/org/example/study/epl/PatternEplPrinter.java](/Users/rictomm/_Projects/epl-patterns-native/src/main/java/org/example/study/epl/PatternEplPrinter.java) for EPL generation
