package org.example;

import com.espertech.esper.common.client.EPCompiled;
import com.espertech.esper.common.client.EventBean;
import com.espertech.esper.common.client.configuration.Configuration;
import com.espertech.esper.compiler.client.CompilerArguments;
import com.espertech.esper.compiler.client.EPCompilerProvider;
import com.espertech.esper.runtime.client.EPDeployment;
import com.espertech.esper.runtime.client.EPRuntime;
import com.espertech.esper.runtime.client.EPRuntimeProvider;
import com.espertech.esper.runtime.client.EPStatement;
import com.espertech.esper.runtime.client.UpdateListener;

import java.lang.reflect.Array;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EsperPatternDemo {
    private EsperPatternDemo() {
    }

    public static void runAll() throws Exception {
        List<PatternExample> examples = List.of(
            new PatternExample(
                "Basic Filter",
                "Keep matching every perishable RFID event.",
                null,
                """
                @name('basicFilter')
                select r.assetId as assetId, r.zone as zone, r.category as category
                from pattern [every r=RfidEvent(category = 'Perishable')]
                """,
                demo -> {
                    demo.send(new Events.RfidEvent("asset-1", 1, "Perishable", 1.0, 1.0));
                    demo.send(new Events.RfidEvent("asset-2", 2, "Hardware", 2.0, 2.0));
                    demo.send(new Events.RfidEvent("asset-3", 3, "Perishable", 3.0, 3.0));
                }
            ),
            new PatternExample(
                "Correlated Followed-By",
                "Each A starts a correlated search for the matching B.",
                null,
                """
                @name('correlatedFollowedBy')
                select a.id as aId, b.id as bId
                from pattern [every a=A -> b=B(id = a.id)]
                """,
                demo -> {
                    demo.send(new Events.A("order-1"));
                    demo.send(new Events.A("order-2"));
                    demo.send(new Events.B("order-2"));
                    demo.send(new Events.B("order-1"));
                }
            ),
            new PatternExample(
                "Every A To Every B",
                "Every active A can pair with every later B.",
                null,
                """
                @name('everyAEveryB')
                select a.id as aId, b.id as bId
                from pattern [every a=A -> every b=B]
                """,
                demo -> {
                    demo.send(new Events.A("A1"));
                    demo.send(new Events.B("B1"));
                    demo.send(new Events.A("A2"));
                    demo.send(new Events.B("B2"));
                }
            ),
            new PatternExample(
                "Absence With Timer",
                "Find logins not followed by logout within one minute.",
                null,
                """
                @name('absenceWithTimer')
                select a.userId as userId
                from pattern [
                  every a=LoginEvent ->
                  (timer:interval(1 minute) and not LogoutEvent(userId = a.userId))
                ]
                """,
                demo -> {
                    demo.advanceTo(ZonedDateTime.of(2025, 1, 1, 9, 0, 0, 0, ZoneId.of("UTC")));
                    demo.send(new Events.LoginEvent("alice", "10.0.0.1"));
                    demo.advanceBy(Duration.ofSeconds(10));
                    demo.send(new Events.LoginEvent("bob", "10.0.0.2"));
                    demo.advanceBy(Duration.ofSeconds(20));
                    demo.send(new Events.LogoutEvent("bob"));
                    demo.advanceBy(Duration.ofSeconds(40));
                    demo.advanceBy(Duration.ofSeconds(20));
                }
            ),
            new PatternExample(
                "Every Distinct",
                "Emit only the first high reading per sensor within the retention window.",
                null,
                """
                @name('everyDistinct')
                select t.sensorId as sensorId, t.value as value
                from pattern [
                  every-distinct(t.sensorId, 5 minutes)
                  t=TemperatureEvent(value > 75)
                ]
                """,
                demo -> {
                    demo.advanceTo(ZonedDateTime.of(2025, 1, 1, 10, 0, 0, 0, ZoneId.of("UTC")));
                    demo.send(new Events.TemperatureEvent("s1", 81.0));
                    demo.send(new Events.TemperatureEvent("s1", 83.0));
                    demo.send(new Events.TemperatureEvent("s2", 79.0));
                    demo.advanceBy(Duration.ofMinutes(6));
                    demo.send(new Events.TemperatureEvent("s1", 82.5));
                }
            ),
            new PatternExample(
                "Repeat Operator",
                "Match every pair of A events and expose them through array indexing.",
                null,
                """
                @name('repeatOperator')
                select a[0].id as firstId, a[1].id as secondId
                from pattern [every [2] a=A]
                """,
                demo -> {
                    demo.send(new Events.A("A1"));
                    demo.send(new Events.A("A2"));
                    demo.send(new Events.A("A3"));
                    demo.send(new Events.A("A4"));
                }
            ),
            new PatternExample(
                "Repeat Until",
                "Collect repeated A events until a B event ends the repetition.",
                null,
                """
                @name('repeatUntil')
                select a as events, b.id as stopId
                from pattern [[2:] a=A until b=B]
                """,
                demo -> {
                    demo.send(new Events.A("A1"));
                    demo.send(new Events.A("A2"));
                    demo.send(new Events.A("A3"));
                    demo.send(new Events.B("stop-1"));
                }
            ),
            new PatternExample(
                "Guard Timer Within",
                "Allow any MyEvent during the first ten seconds only.",
                ZonedDateTime.of(2025, 1, 1, 11, 0, 0, 0, ZoneId.of("UTC")),
                """
                @name('guardTimerWithin')
                select e.name as name from pattern [(every e=MyEvent) where timer:within(10 sec)]
                """,
                demo -> {
                    demo.send(new Events.MyEvent("m1"));
                    demo.advanceBy(Duration.ofSeconds(8));
                    demo.send(new Events.MyEvent("m2"));
                    demo.advanceBy(Duration.ofSeconds(5));
                    demo.send(new Events.MyEvent("m3"));
                }
            ),
            new PatternExample(
                "Timer Interval",
                "Wait ten seconds after each A before firing.",
                null,
                """
                @name('timerInterval')
                select a.id as aId
                from pattern [every a=A -> timer:interval(10 seconds)]
                """,
                demo -> {
                    demo.advanceTo(ZonedDateTime.of(2025, 1, 1, 12, 0, 0, 0, ZoneId.of("UTC")));
                    demo.send(new Events.A("slow-1"));
                    demo.advanceBy(Duration.ofSeconds(4));
                    demo.send(new Events.A("slow-2"));
                    demo.advanceBy(Duration.ofSeconds(6));
                    demo.advanceBy(Duration.ofSeconds(4));
                }
            ),
            new PatternExample(
                "Timer At",
                "Fire every day at exactly 13:00 UTC.",
                ZonedDateTime.of(2025, 1, 1, 12, 59, 50, 0, ZoneId.of("UTC")),
                """
                @name('timerAt')
                select current_timestamp() as firedAt
                from pattern [every timer:at(0, 13, *, *, *, *, 'UTC')]
                """,
                demo -> {
                    demo.advanceBy(Duration.ofSeconds(9));
                    demo.advanceBy(Duration.ofSeconds(1));
                    demo.advanceBy(Duration.ofDays(1));
                }
            ),
            new PatternExample(
                "Pattern In Full EPL",
                "Use a pattern in a grouped statement with a time window and having clause.",
                null,
                """
                @name('patternInFullEpl')
                select a.custId as custId, sum(a.price + b.price) as totalPrice
                from pattern [
                  every a=ServiceOrder ->
                  b=ProductOrder(custId = a.custId) where timer:within(1 minute)
                ]#time(2 hour)
                where a.name in ('Repair', b.name)
                group by a.custId
                having sum(a.price + b.price) > 100
                """,
                demo -> {
                    demo.advanceTo(ZonedDateTime.of(2025, 1, 1, 13, 0, 0, 0, ZoneId.of("UTC")));
                    demo.send(new Events.ServiceOrder("cust-1", "Repair", 60.0));
                    demo.advanceBy(Duration.ofSeconds(20));
                    demo.send(new Events.ProductOrder("cust-1", "Repair", 50.0));
                    demo.send(new Events.ServiceOrder("cust-2", "Install", 40.0));
                    demo.send(new Events.ProductOrder("cust-2", "Accessory", 20.0));
                }
            ),
            new PatternExample(
                "Discard Partials On Match",
                "Drop overlapping partial matches once one match completes.",
                null,
                """
                @name('discardPartials')
                select a.id as aId, b.id as bId, c.id as cId
                from pattern @DiscardPartialsOnMatch [every a=A -> b=B and c=C(id = a.id)]
                """,
                demo -> {
                    demo.send(new Events.A("id1"));
                    demo.send(new Events.A("id2"));
                    demo.send(new Events.B("shared-b"));
                    demo.send(new Events.C("id1"));
                    demo.send(new Events.C("id2"));
                }
            )
        );

        for (int i = 0; i < examples.size(); i++) {
            PatternExample example = examples.get(i);
            System.out.println();
            System.out.println("=== Example %d: %s ===".formatted(i + 1, example.name()));
            System.out.println(example.description());
            System.out.println(example.epl().strip());

            try (DemoRuntime demo = new DemoRuntime(example.name())) {
                if (example.startTime() != null) {
                    demo.advanceTo(example.startTime());
                }
                StatementCapture capture = demo.deploy(example.epl());
                example.scenario().run(demo);
                capture.printSummary();
            }
        }
    }

    @FunctionalInterface
    private interface Scenario {
        void run(DemoRuntime demo) throws Exception;
    }

    private record PatternExample(
        String name,
        String description,
        ZonedDateTime startTime,
        String epl,
        Scenario scenario
    ) {
    }

    private static final class DemoRuntime implements AutoCloseable {
        private final EPRuntime runtime;
        private final Configuration configuration;
        private long currentTime;

        private DemoRuntime(String name) {
            this.configuration = new Configuration();
            configureEventTypes(configuration);
            this.runtime = EPRuntimeProvider.getRuntime("demo-" + sanitize(name) + "-" + UUID.randomUUID(), configuration);
            this.runtime.initialize();
            this.runtime.getEventService().clockExternal();
            this.runtime.getEventService().advanceTime(0L);
            this.currentTime = 0L;
        }

        public StatementCapture deploy(String epl) throws Exception {
            CompilerArguments arguments = new CompilerArguments(configuration);
            arguments.getPath().add(runtime.getRuntimePath());
            EPCompiled compiled = EPCompilerProvider.getCompiler().compile(epl, arguments);
            EPDeployment deployment = runtime.getDeploymentService().deploy(compiled);
            EPStatement statement = deployment.getStatements()[0];
            StatementCapture capture = new StatementCapture(statement.getName());
            statement.addListener(capture);
            return capture;
        }

        public void send(Object event) {
            runtime.getEventService().sendEventBean(event, event.getClass().getSimpleName());
            System.out.println("  send " + event);
        }

        public void advanceBy(Duration duration) {
            currentTime += duration.toMillis();
            runtime.getEventService().advanceTime(currentTime);
            System.out.println("  time +" + duration + " -> " + currentTime);
        }

        public void advanceTo(ZonedDateTime dateTime) {
            currentTime = dateTime.toInstant().toEpochMilli();
            runtime.getEventService().advanceTime(currentTime);
            System.out.println("  time -> " + dateTime);
        }

        @Override
        public void close() {
            try {
                runtime.getDeploymentService().undeployAll();
            } catch (Exception ignored) {
            }
            runtime.destroy();
        }

        private static void configureEventTypes(Configuration configuration) {
            configuration.getCommon().addEventType("A", Events.A.class);
            configuration.getCommon().addEventType("B", Events.B.class);
            configuration.getCommon().addEventType("C", Events.C.class);
            configuration.getCommon().addEventType("LoginEvent", Events.LoginEvent.class);
            configuration.getCommon().addEventType("LogoutEvent", Events.LogoutEvent.class);
            configuration.getCommon().addEventType("ServiceOrder", Events.ServiceOrder.class);
            configuration.getCommon().addEventType("ProductOrder", Events.ProductOrder.class);
            configuration.getCommon().addEventType("RfidEvent", Events.RfidEvent.class);
            configuration.getCommon().addEventType("Sample", Events.Sample.class);
            configuration.getCommon().addEventType("TemperatureEvent", Events.TemperatureEvent.class);
            configuration.getCommon().addEventType("AlarmEvent", Events.AlarmEvent.class);
            configuration.getCommon().addEventType("MyEvent", Events.MyEvent.class);
        }

        private static String sanitize(String value) {
            return value.toLowerCase().replace(' ', '-');
        }
    }

    private static final class StatementCapture implements UpdateListener {
        private final String statementName;
        private final List<Map<String, Object>> matches = new ArrayList<>();

        private StatementCapture(String statementName) {
            this.statementName = statementName;
        }

        @Override
        public void update(EventBean[] newEvents, EventBean[] oldEvents, EPStatement statement, EPRuntime runtime) {
            if (newEvents == null) {
                return;
            }
            for (EventBean event : newEvents) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (String propertyName : event.getEventType().getPropertyNames()) {
                    row.put(propertyName, simplify(event.get(propertyName)));
                }
                matches.add(row);
            }
        }

        public void printSummary() {
            System.out.println("  matches for " + statementName + ": " + matches.size());
            if (matches.isEmpty()) {
                System.out.println("    (no matches)");
                return;
            }
            for (int i = 0; i < matches.size(); i++) {
                System.out.println("    " + (i + 1) + ". " + matches.get(i));
            }
        }

        private static Object simplify(Object value) {
            if (value == null) {
                return null;
            }
            if (value instanceof EventBean bean) {
                Map<String, Object> mapped = new LinkedHashMap<>();
                for (String propertyName : bean.getEventType().getPropertyNames()) {
                    mapped.put(propertyName, simplify(bean.get(propertyName)));
                }
                return mapped;
            }
            if (value.getClass().isArray()) {
                int length = Array.getLength(value);
                List<Object> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(simplify(Array.get(value, i)));
                }
                return items;
            }
            return value;
        }
    }
}
