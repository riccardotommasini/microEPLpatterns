package org.example;

public final class Events {
    private Events() {
    }

    public static final class A {
        private final String id;
        private final String aprop;
        private final long timestamp;
        private final int waittime;

        public A(String id) {
            this(id, id, 0L, 0);
        }

        public A(String id, String aprop, long timestamp, int waittime) {
            this.id = id;
            this.aprop = aprop;
            this.timestamp = timestamp;
            this.waittime = waittime;
        }

        public String getId() {
            return id;
        }

        public String getAprop() {
            return aprop;
        }

        public long getTimestamp() {
            return timestamp;
        }

        public int getWaittime() {
            return waittime;
        }

        @Override
        public String toString() {
            return "A{id='%s', aprop='%s'}".formatted(id, aprop);
        }
    }

    public static final class B {
        private final String id;
        private final String beta;
        private final String bprop;

        public B(String id) {
            this(id, id, id);
        }

        public B(String id, String beta, String bprop) {
            this.id = id;
            this.beta = beta;
            this.bprop = bprop;
        }

        public String getId() {
            return id;
        }

        public String getBeta() {
            return beta;
        }

        public String getBprop() {
            return bprop;
        }

        @Override
        public String toString() {
            return "B{id='%s', beta='%s', bprop='%s'}".formatted(id, beta, bprop);
        }
    }

    public static final class C {
        private final String id;

        public C(String id) {
            this.id = id;
        }

        public String getId() {
            return id;
        }

        @Override
        public String toString() {
            return "C{id='%s'}".formatted(id);
        }
    }

    public static final class LoginEvent {
        private final String userId;
        private final String ipAddress;

        public LoginEvent(String userId, String ipAddress) {
            this.userId = userId;
            this.ipAddress = ipAddress;
        }

        public String getUserId() {
            return userId;
        }

        public String getIpAddress() {
            return ipAddress;
        }

        @Override
        public String toString() {
            return "LoginEvent{userId='%s', ipAddress='%s'}".formatted(userId, ipAddress);
        }
    }

    public static final class LogoutEvent {
        private final String userId;

        public LogoutEvent(String userId) {
            this.userId = userId;
        }

        public String getUserId() {
            return userId;
        }

        @Override
        public String toString() {
            return "LogoutEvent{userId='%s'}".formatted(userId);
        }
    }

    public static final class ServiceOrder {
        private final String custId;
        private final String name;
        private final double price;

        public ServiceOrder(String custId, String name, double price) {
            this.custId = custId;
            this.name = name;
            this.price = price;
        }

        public String getCustId() {
            return custId;
        }

        public String getName() {
            return name;
        }

        public double getPrice() {
            return price;
        }

        @Override
        public String toString() {
            return "ServiceOrder{custId='%s', name='%s', price=%s}".formatted(custId, name, price);
        }
    }

    public static final class ProductOrder {
        private final String custId;
        private final String name;
        private final double price;

        public ProductOrder(String custId, String name, double price) {
            this.custId = custId;
            this.name = name;
            this.price = price;
        }

        public String getCustId() {
            return custId;
        }

        public String getName() {
            return name;
        }

        public double getPrice() {
            return price;
        }

        @Override
        public String toString() {
            return "ProductOrder{custId='%s', name='%s', price=%s}".formatted(custId, name, price);
        }
    }

    public static final class RfidEvent {
        private final String assetId;
        private final int zone;
        private final String category;
        private final double x;
        private final double y;

        public RfidEvent(String assetId, int zone, String category, double x, double y) {
            this.assetId = assetId;
            this.zone = zone;
            this.category = category;
            this.x = x;
            this.y = y;
        }

        public String getAssetId() {
            return assetId;
        }

        public int getZone() {
            return zone;
        }

        public String getCategory() {
            return category;
        }

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        @Override
        public String toString() {
            return "RfidEvent{assetId='%s', zone=%s, category='%s'}".formatted(assetId, zone, category);
        }
    }

    public static final class Sample {
        private final String sensor;
        private final double value;
        private final long timestamp;

        public Sample(String sensor, double value, long timestamp) {
            this.sensor = sensor;
            this.value = value;
            this.timestamp = timestamp;
        }

        public String getSensor() {
            return sensor;
        }

        public double getValue() {
            return value;
        }

        public long getTimestamp() {
            return timestamp;
        }

        @Override
        public String toString() {
            return "Sample{sensor='%s', value=%s, timestamp=%s}".formatted(sensor, value, timestamp);
        }
    }

    public static final class TemperatureEvent {
        private final String sensorId;
        private final double value;

        public TemperatureEvent(String sensorId, double value) {
            this.sensorId = sensorId;
            this.value = value;
        }

        public String getSensorId() {
            return sensorId;
        }

        public double getValue() {
            return value;
        }

        @Override
        public String toString() {
            return "TemperatureEvent{sensorId='%s', value=%s}".formatted(sensorId, value);
        }
    }

    public static final class AlarmEvent {
        private final String sensorId;
        private final String severity;

        public AlarmEvent(String sensorId, String severity) {
            this.sensorId = sensorId;
            this.severity = severity;
        }

        public String getSensorId() {
            return sensorId;
        }

        public String getSeverity() {
            return severity;
        }

        @Override
        public String toString() {
            return "AlarmEvent{sensorId='%s', severity='%s'}".formatted(sensorId, severity);
        }
    }

    public static final class MyEvent {
        private final String name;

        public MyEvent(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return "MyEvent{name='%s'}".formatted(name);
        }
    }
}
