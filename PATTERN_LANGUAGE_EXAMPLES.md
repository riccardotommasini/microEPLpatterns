# EPL Pattern Language Examples

This document turns the Chapter 7 pattern-language material into a practical example set.
The goal is breadth first: each major operator or construct gets a concrete EPL example,
plus a short note describing what it detects.

## Assumed Event Types

The examples below assume event types such as:

- `A(id, aprop, timestamp, waittime)`
- `B(id, beta, bprop)`
- `C(id)`
- `LoginEvent(userId, ipAddress)`
- `LogoutEvent(userId)`
- `ServiceOrder(custId, name, price)`
- `ProductOrder(custId, name, price)`
- `RfidEvent(assetId, zone, category, x, y)`
- `Sample(sensor, value, timestamp)`
- `TemperatureEvent(sensorId, value)`
- `AlarmEvent(sensorId, severity)`
- `PaymentEvent(txnId, customerId, amount)`
- `ShipmentEvent(orderId, status)`

## 1. Basic Filters

Match the first event of a given type:

```sql
select * from pattern [RfidEvent]
```

Keep matching every event of that type:

```sql
select * from pattern [every RfidEvent]
```

Match only events that satisfy a property filter:

```sql
select * from pattern [every RfidEvent(category = 'Perishable')]
```

Use multiple filter predicates:

```sql
select * from pattern [every RfidEvent(zone = 1, category = 'Perishable')]
```

Use an arbitrary boolean expression:

```sql
select * from pattern [
  every RfidEvent((x < 0 and y < 0) or zone in (1, 2, 3))
]
```

## 2. Tagging And Correlation

Tag an event for later reference:

```sql
select a.id as firstId, b.id as secondId
from pattern [a=A -> b=B(id = a.id)]
```

Detect repeated reads for the same asset:

```sql
select e1.assetId, e2.zone
from pattern [every e1=RfidEvent -> e2=RfidEvent(assetId = e1.assetId)]
```

Correlate on more than one field:

```sql
select *
from pattern [
  every a=PaymentEvent ->
  b=ShipmentEvent(orderId = a.txnId, status in ('CREATED', 'PACKED'))
]
```

Use previous-event values inside expressions:

```sql
select *
from pattern [
  every a=RfidEvent ->
  b=RfidEvent(zone in (a.zone, a.zone + 1))
]
```

## 3. Followed-By (`->`)

One event followed by another:

```sql
select * from pattern [A -> B]
```

Three-step sequence:

```sql
select * from pattern [A -> B -> C]
```

Every A starts a new search for B:

```sql
select * from pattern [every A -> B]
```

Only restart after a full A-then-B match:

```sql
select * from pattern [every (A -> B)]
```

Correlated sequence with timeout:

```sql
select a.id, b.id, c.id
from pattern [
  every a=A ->
  (b=B(id = a.id) -> c=C(id = a.id)) where timer:within(1 hour)
]
```

## 4. Boolean Composition

Require both conditions to become true:

```sql
select * from pattern [A and B]
```

Either branch can satisfy the pattern:

```sql
select * from pattern [A or B]
```

Alert when both filter conditions can be satisfied by the same incoming event:

```sql
select * from pattern [(RfidEvent(zone > 1) and RfidEvent(zone < 10))]
```

Detect a sequence followed by an alternative branch:

```sql
select * from pattern [(A -> B) or (C -> D)]
```

## 5. Absence With `not`

Fire when A is not followed by B within 60 seconds:

```sql
select a.id
from pattern [
  every a=A -> (timer:interval(60 sec) and not B(id = a.id))
]
```

Detect logins without logout within 1 minute:

```sql
select a.userId
from pattern [
  every a=LoginEvent ->
  (timer:interval(1 min) and not LogoutEvent(userId = a.userId))
]
```

Invalidate a subexpression when a canceling event arrives:

```sql
select a[0].id, a[1].id
from pattern [every [2] (a=A and not C)]
```

## 6. The `every` Operator

Keep matching every A:

```sql
select * from pattern [every A]
```

Each A can pair with the next matching B:

```sql
select * from pattern [every A -> B]
```

One A can pair with every later B:

```sql
select * from pattern [A -> every B]
```

Every A can pair with every later B:

```sql
select * from pattern [every A -> every B]
```

Every correlated A can start its own B-then-C search:

```sql
select a.id, b.id, c.id
from pattern [
  every a=A ->
  (b=B(id = a.id) -> c=C(id = a.id)) where timer:within(1 hour)
]
```

## 7. `every-distinct`

Match the first A for each `aprop` value:

```sql
select * from pattern [every-distinct(a.aprop) a=A]
```

Match the first sample seen for each sensor:

```sql
select * from pattern [every-distinct(s.sensor) s=Sample]
```

Distinct across a composite key:

```sql
select * from pattern [every-distinct(a.aprop, b.bprop) (a=A and b=B)]
```

Correlated sequence, but only once per A key:

```sql
select a.aprop, b.bprop
from pattern [
  every-distinct(a.aprop) a=A -> b=B(bprop = a.aprop)
]
```

Expire distinct keys after 10 seconds:

```sql
select * from pattern [every-distinct(a.timestamp, 10 seconds) a=A]
```

## 8. Repeat (`[n]`)

Match when the fifth A arrives:

```sql
select * from pattern [[5] A]
```

Match when any combination of five A or B events has occurred:

```sql
select * from pattern [[5] (A or B)]
```

Without parentheses, precedence changes the meaning:

```sql
select * from pattern [[5] A or B]
```

Capture two A-then-B pairs:

```sql
select a[0].id as firstA, a[1].id as secondA
from pattern [[2] (a=A -> b=B)]
```

Return two A events as an array:

```sql
select a, a[0], a[0].id, a[1], a[1].id
from pattern [every [2] a=A]
```

## 9. Repeat Until

Collect A events until a B arrives:

```sql
select a, b
from pattern [every [1:] a=A until b=B]
```

Collect up to three temperature samples until an alarm arrives:

```sql
select t, alarm
from pattern [
  every [1:3] t=TemperatureEvent until alarm=AlarmEvent(sensorId = t[0].sensorId)
]
```

Collect payments until a settlement marker appears:

```sql
select p, s
from pattern [
  every [0:] p=PaymentEvent(customerId = 'C1') until s=ShipmentEvent(status = 'SETTLED')
]
```

## 10. Guards With `where timer:within`

Match the first event within 10 seconds after pattern start:

```sql
select * from pattern [MyEvent where timer:within(10 sec)]
```

Each matching event starts a new guarded search:

```sql
select * from pattern [every MyEvent where timer:within(10 sec)]
```

Guard the entire `every` expression instead of each instance:

```sql
select * from pattern [(every MyEvent) where timer:within(10 sec)]
```

Bound the lifetime of a correlated subexpression:

```sql
select *
from pattern [
  every a=A -> (B(id = a.id) -> C(id = a.id)) where timer:within(30 min)
]
```

## 11. Timer Observers

Wait 10 seconds after A before firing:

```sql
select * from pattern [A -> timer:interval(10 seconds)]
```

Fire every 20 seconds:

```sql
select * from pattern [every timer:interval(20 sec)]
```

Use an event property as part of the wait time:

```sql
select a.id
from pattern [
  every a=A -> (timer:interval(a.waittime + 2) and not B(id = a.id))
]
```

## 12. Crontab-Style `timer:at`

Fire every day at 1:00 PM:

```sql
select * from pattern [every timer:at(0, 13, *, *, *)]
```

Fire every 5 minutes past the hour:

```sql
select * from pattern [every timer:at(5, *, *, *, *)]
```

Fire every 15 minutes between 08:00 and 17:45 on selected days:

```sql
select * from pattern [timer:at(*/15, 8:17, [*/2, 1], *, *)]
```

Fire every second:

```sql
select * from pattern [every timer:at(*, *, *, *, *, *)]
```

Use a specific time zone:

```sql
select * from pattern [timer:at(0, 17, *, *, *, *, 'PST')]
```

## 13. Pattern Matches In Full EPL Statements

Use a pattern inside a richer statement with grouping and filtering:

```sql
select a.custId, sum(a.price + b.price) as totalPrice
from pattern [
  every a=ServiceOrder ->
  b=ProductOrder(custId = a.custId) where timer:within(1 min)
]#time(2 hour)
where a.name in ('Repair', b.name)
group by a.custId
having sum(a.price + b.price) > 100
```

Insert pattern matches into another stream:

```sql
insert into ExpensiveRepairFlow
select a.custId as custId, a.price + b.price as combinedPrice
from pattern [
  every a=ServiceOrder(name = 'Repair') ->
  b=ProductOrder(custId = a.custId) where timer:within(1 min)
]
```

Keep recent pattern matches in a window for later joining:

```sql
select p.a.id, s.status
from pattern [
  every a=A -> b=B(id = a.id)
]#time(30 min) as p,
ShipmentEvent as s
where s.orderId = p.a.id
```

## 14. Overlap Control

Allow overlapping partial matches:

```sql
select * from pattern [every a=A -> B and C(id = a.id)]
```

Discard overlapping partial matches once one match completes:

```sql
select * from pattern @DiscardPartialsOnMatch [
  every a=A -> B and C(id = a.id)
]
```

This is useful when one shared event, such as the same `B`, should not continue to
participate in other partially-completed matches after a successful match is emitted.

## 15. Practical Pattern Recipes

Detect a payment that is not settled in 30 seconds:

```sql
select p.txnId, p.customerId, p.amount
from pattern [
  every p=PaymentEvent ->
  (timer:interval(30 sec) and not ShipmentEvent(orderId = p.txnId, status = 'SETTLED'))
]
```

Detect two alarms for the same sensor:

```sql
select a[0].sensorId, a[0].severity, a[1].severity
from pattern [every [2] a=AlarmEvent]
```

Detect a temperature spike followed by a critical alarm:

```sql
select t.sensorId, t.value, a.severity
from pattern [
  every t=TemperatureEvent(value > 80) ->
  a=AlarmEvent(sensorId = t.sensorId, severity = 'CRITICAL')
]
```

Detect an asset moving from one zone to another:

```sql
select e1.assetId, e1.zone as fromZone, e2.zone as toZone
from pattern [
  every e1=RfidEvent ->
  e2=RfidEvent(assetId = e1.assetId, zone != e1.zone)
]
```

Emit the first high reading per sensor every 5 minutes:

```sql
select *
from pattern [
  every-distinct(t.sensorId, 5 minutes)
  t=TemperatureEvent(value > 75)
]
```

## 16. Common Gotchas

`every (A -> B)` is not the same as `every A -> B`.
The first restarts only after a completed `A -> B` sequence.
The second starts a new `B` watcher for every A.

`[5] (A or B)` is not the same as `[5] A or B`.
Parentheses decide whether the repeat applies to the whole choice or only to `A`.

`where timer:within(...)` controls lifecycle.
It does not behave like the EPL `where` clause.

Use `every-distinct(..., expiry)` when keys are unbounded.
Otherwise distinct-state can grow forever.

Patterns with `not` can become permanently false.
Use `every` when you want the runtime to restart and keep detecting new cases.
