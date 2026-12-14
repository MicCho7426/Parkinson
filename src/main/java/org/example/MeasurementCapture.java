package org.example;

import java.util.ArrayList;
import java.util.List;

/** Buffers packets for one timed measurement and rebases them when capture ends. */
final class MeasurementCapture {

    private final List<SensorSnapshot> snapshots = new ArrayList<>();
    private long startedAtNanos;
    private long durationNanos;
    private boolean active;

    /** Starts a new capture and discards samples from any previous capture. */
    synchronized void start(long nowNanos, double durationSeconds) {
        if (!Double.isFinite(durationSeconds) || durationSeconds <= 0.0) {
            throw new IllegalArgumentException("Duration must be a positive finite number.");
        }
        snapshots.clear();
        startedAtNanos = nowNanos;
        durationNanos = (long) (durationSeconds * 1_000_000_000L);
        active = true;
    }

    /** Adds a packet only while the capture is active and within its requested duration. */
    synchronized boolean accept(SensorSnapshot snapshot, long nowNanos) {
        if (!active || nowNanos < startedAtNanos || nowNanos - startedAtNanos > durationNanos) {
            return false;
        }
        snapshots.add(snapshot);
        return true;
    }

    synchronized boolean isActive() {
        return active;
    }

    synchronized boolean isExpired(long nowNanos) {
        return active && nowNanos - startedAtNanos >= durationNanos;
    }

    synchronized double elapsedSeconds(long nowNanos) {
        if (startedAtNanos == 0L) {
            return 0.0;
        }
        return Math.max(0.0, (nowNanos - startedAtNanos) / 1_000_000_000.0);
    }

    /** Stops capture and returns immutable snapshots with time and packet counts rebased. */
    synchronized List<SensorSnapshot> finish() {
        active = false;
        if (snapshots.isEmpty()) {
            return List.of();
        }

        double firstTime = snapshots.get(0).timeSeconds();
        List<SensorSnapshot> rebased = new ArrayList<>(snapshots.size());
        for (int i = 0; i < snapshots.size(); i++) {
            SensorSnapshot snapshot = snapshots.get(i);
            rebased.add(new SensorSnapshot(
                    Math.max(0.0, snapshot.timeSeconds() - firstTime),
                    i + 1L,
                    snapshot.sampleRateHz(),
                    snapshot.accelX(),
                    snapshot.accelY(),
                    snapshot.accelZ(),
                    snapshot.gyroX(),
                    snapshot.gyroY(),
                    snapshot.gyroZ(),
                    snapshot.batteryPercent(),
                    snapshot.packetReceptionRateCurrent(),
                    snapshot.packetReceptionRateTrial(),
                    snapshot.sensorTimestampMs(),
                    snapshot.availableChannels(),
                    snapshot.channelValues()));
        }
        snapshots.clear();
        return List.copyOf(rebased);
    }

    synchronized int sampleCount() {
        return snapshots.size();
    }
}

