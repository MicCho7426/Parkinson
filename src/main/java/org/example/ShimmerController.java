package org.example;

import com.shimmerresearch.bluetooth.ShimmerBluetooth.BT_STATE;
import com.shimmerresearch.driver.BasicProcessWithCallBack;
import com.shimmerresearch.driver.CallbackObject;
import com.shimmerresearch.driver.FormatCluster;
import com.shimmerresearch.driver.ObjectCluster;
import com.shimmerresearch.driver.ShimmerMsg;
import com.shimmerresearch.driver.ShimmerObject;
import com.shimmerresearch.pcDriver.ShimmerPC;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.DoubleConsumer;

/** Coordinates Shimmer connection, sensor configuration, streaming, and packet delivery. */
public final class ShimmerController {

    private static final long INIT_TIMEOUT_SECONDS = 30;
    private static final long UI_DISPATCH_INTERVAL_NANOS = 50_000_000L;
    private static final String[] FORMAT_PRIORITY = {"CAL", "UNCAL", "RAW"};
    public static final List<Double> SUPPORTED_SAMPLING_RATES_HZ = List.of(10.24, 51.2, 128.0, 256.0, 512.0, 1024.0);

    private final Listener listener;
    private final ExecutorService executor;
    private final List<SensorSnapshot> recordedSnapshots = Collections.synchronizedList(new ArrayList<>());
    private final List<PacketListener> packetListeners = new CopyOnWriteArrayList<>();
    private final List<ConnectionListener> connectionListeners = new CopyOnWriteArrayList<>();
    private final List<DoubleConsumer> samplingRateListeners = new CopyOnWriteArrayList<>();

    private volatile ShimmerPC shimmer;
    private volatile DataReceiver receiver;
    private volatile ConnectionStatus connectionStatus = ConnectionStatus.DISCONNECTED;
    private volatile double samplingRateHz = 256.0;

    private volatile CountDownLatch initLatch;
    private final AtomicBoolean initSuccess = new AtomicBoolean(false);
    private final AtomicBoolean connecting = new AtomicBoolean(false);

    public ShimmerController(Listener listener) {
        this.listener = listener;
        this.executor = Executors.newSingleThreadExecutor(new NamedThreadFactory());
    }

    /**
     * Schedules a connection attempt; completion is reported through the registered listeners.
     *
     * @param comPort Windows COM port to open
     * @param deviceName device label used by the Shimmer library
     */
    public void connect(String comPort, String deviceName) {
        executor.submit(() -> doConnect(comPort, deviceName, false));
    }

    /** Tests connection and initialization without starting a data stream. */
    public void testConnection(String comPort, String deviceName) {
        executor.submit(() -> doConnect(comPort, deviceName, true));
    }

    /** Schedules streaming with the selected rate and the accelerometer and gyroscope enabled. */
    public void startStreaming() {
        executor.submit(this::doStartStreaming);
    }

    /** Schedules a streaming stop; the device connection remains open. */
    public void stopStreaming() {
        executor.submit(this::doStopStreaming);
    }

    /** Schedules device disconnection on the controller's worker thread. */
    public void disconnect() {
        executor.submit(this::doDisconnect);
    }

    /** Returns an immutable copy of all snapshots recorded in the current connection session. */
    public List<SensorSnapshot> getRecordedSnapshots() {
        synchronized (recordedSnapshots) {
            return List.copyOf(recordedSnapshots);
        }
    }

    public void addPacketListener(PacketListener packetListener) {
        if (packetListener != null) {
            packetListeners.add(packetListener);
        }
    }

    public void removePacketListener(PacketListener packetListener) {
        if (packetListener != null) {
            packetListeners.remove(packetListener);
        }
    }

    public ConnectionStatus currentConnectionStatus() {
        return connectionStatus;
    }

    public double samplingRateHz() {
        return samplingRateHz;
    }

    /**
     * Selects the sampling rate to apply when streaming starts.
     *
     * @param samplingRateHz one of {@link #SUPPORTED_SAMPLING_RATES_HZ}
     * @throws IllegalArgumentException if the rate is not supported
     */
    public void setSamplingRateHz(double samplingRateHz) {
        if (!SUPPORTED_SAMPLING_RATES_HZ.contains(samplingRateHz)) {
            throw new IllegalArgumentException("Unsupported sampling rate: " + samplingRateHz);
        }
        if (Double.compare(this.samplingRateHz, samplingRateHz) == 0) {
            return;
        }
        this.samplingRateHz = samplingRateHz;
        for (DoubleConsumer samplingRateListener : samplingRateListeners) {
            samplingRateListener.accept(samplingRateHz);
        }
    }

    public void addSamplingRateListener(DoubleConsumer samplingRateListener) {
        if (samplingRateListener != null) {
            samplingRateListeners.add(samplingRateListener);
        }
    }

    public void removeSamplingRateListener(DoubleConsumer samplingRateListener) {
        if (samplingRateListener != null) {
            samplingRateListeners.remove(samplingRateListener);
        }
    }

    public void addConnectionListener(ConnectionListener connectionListener) {
        if (connectionListener != null) {
            connectionListeners.add(connectionListener);
        }
    }

    public void removeConnectionListener(ConnectionListener connectionListener) {
        if (connectionListener != null) {
            connectionListeners.remove(connectionListener);
        }
    }

    /** Disconnects the device and shuts down the controller's worker thread. */
    public void shutdown() {
        try {
            doDisconnect();
        } finally {
            executor.shutdownNow();
        }
    }

    private void doConnect(String comPortRaw, String deviceNameRaw, boolean testOnly) {
        String comPort = comPortRaw == null ? "" : comPortRaw.trim();
        String deviceName = (deviceNameRaw == null || deviceNameRaw.isBlank()) ? "Shimmer3" : deviceNameRaw.trim();

        if (comPort.isBlank()) {
            publishStatus(ConnectionStatus.ERROR, "Please choose a valid COM port.");
            publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
            return;
        }

        if (connectionStatus != ConnectionStatus.DISCONNECTED) {
            publishLog("A connection attempt is already in progress or the device is still connected.");
            return;
        }

        resetSessionState();
        initLatch = new CountDownLatch(1);
        initSuccess.set(false);
        connecting.set(true);

        publishStatus(ConnectionStatus.CONNECTING, (testOnly ? "Testing connection on " : "Connecting to ") + comPort + "...");
        publishLog((testOnly ? "Testing" : "Starting") + " connection to device " + deviceName + " on port " + comPort + ".");

        try {
            shimmer = new ShimmerPC(deviceName);
            receiver = new DataReceiver();
            receiver.setWaitForData(shimmer);
            shimmer.connect(comPort, "");

            boolean initialized = initLatch.await(INIT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            connecting.set(false);

            if (!initialized || !initSuccess.get()) {
                publishStatus(ConnectionStatus.ERROR, "The device did not finish full initialization.");
                publishLog("Connection did not reach NOTIFICATION_SHIMMER_FULLY_INITIALIZED within " + INIT_TIMEOUT_SECONDS + " seconds.");
                safeDisconnectSilently();
                publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
                return;
            }

            String readyMessage = String.format(
                    Locale.ROOT,
                    "Connected. HW=%s, FW=%s",
                    shimmer.getHardwareVersion(),
                    shimmer.getFirmwareIdentifier());
            publishStatus(ConnectionStatus.READY, readyMessage);

            if (testOnly) {
                publishLog("Connection test passed. Streaming will not be started.");
                doDisconnect();
            } else {
                publishLog("Shimmer is ready for streaming.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            publishStatus(ConnectionStatus.ERROR, "Waiting for device initialization was interrupted.");
            safeDisconnectSilently();
            publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
        } catch (Exception e) {
            publishStatus(ConnectionStatus.ERROR, "Connection error: " + e.getMessage());
            publishLog("Exception during connect(): " + e.getClass().getSimpleName() + " — " + e.getMessage());
            safeDisconnectSilently();
            publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
        } finally {
            connecting.set(false);
        }
    }

    private void doStartStreaming() {
        if (shimmer == null) {
            publishLog("Connect to the device first.");
            return;
        }
        try {
            double requestedSamplingRate = samplingRateHz;
            shimmer.writeEnabledSensors(ShimmerObject.SENSOR_ACCEL | ShimmerObject.SENSOR_GYRO);
            publishLog("Enabled accelerometer and gyroscope channels.");
            shimmer.writeShimmerAndSensorsSamplingRate(requestedSamplingRate);
            publishLog(String.format(Locale.ROOT, "Configured sampling rate: %.2f Hz.", requestedSamplingRate));
            publishLog("Starting streaming...");
            shimmer.startStreaming();
        } catch (Exception e) {
            publishStatus(ConnectionStatus.ERROR, "Could not start streaming: " + e.getMessage());
        }
    }

    private void doStopStreaming() {
        if (shimmer == null) {
            return;
        }
        try {
            publishLog("Stopping streaming...");
            shimmer.stopStreaming();
        } catch (Exception e) {
            publishStatus(ConnectionStatus.ERROR, "Could not stop streaming: " + e.getMessage());
        }
    }

    private void doDisconnect() {
        ShimmerPC current = shimmer;
        if (current == null) {
            publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
            return;
        }

        try {
            if (connectionStatus == ConnectionStatus.STREAMING) {
                try {
                    current.stopStreaming();
                } catch (Exception ignored) {
                    publishLog("Could not stop streaming cleanly before disconnect().");
                }
            }
            current.disconnect();
            publishLog("Connection closed.");
        } catch (Exception e) {
            publishStatus(ConnectionStatus.ERROR, "Disconnect error: " + e.getMessage());
        } finally {
            shimmer = null;
            receiver = null;
            publishStatus(ConnectionStatus.DISCONNECTED, "Disconnected.");
        }
    }

    private void safeDisconnectSilently() {
        try {
            if (shimmer != null) {
                shimmer.disconnect();
            }
        } catch (Exception ignored) {
            // Intentionally ignored during cleanup after a failure.
        } finally {
            shimmer = null;
            receiver = null;
        }
    }

    private void resetSessionState() {
        synchronized (recordedSnapshots) {
            recordedSnapshots.clear();
        }
        listener.onSessionReset();
    }

    private void publishStatus(ConnectionStatus status, String message) {
        connectionStatus = status;
        listener.onConnectionStateChanged(status, message);
        for (ConnectionListener connectionListener : connectionListeners) {
            connectionListener.onConnectionStatus(status, message);
        }
    }

    private void publishLog(String message) {
        listener.onLogMessage(message);
    }

    public enum ConnectionStatus {
        DISCONNECTED,
        CONNECTING,
        READY,
        STREAMING,
        ERROR
    }

    /** Receives controller updates intended for the main application UI. */
    public interface Listener {
        void onConnectionStateChanged(ConnectionStatus status, String message);

        void onSnapshot(SensorSnapshot snapshot);

        void onChannelsDiscovered(Set<String> channels);

        void onLogMessage(String message);

        void onSessionReset();
    }

    /** Receives every parsed packet, before dashboard display throttling is applied. */
    @FunctionalInterface
    public interface PacketListener {
        void onPacket(SensorSnapshot snapshot);
    }

    /** Receives connection-state changes independently of the primary UI listener. */
    @FunctionalInterface
    public interface ConnectionListener {
        void onConnectionStatus(ConnectionStatus status, String message);
    }

    private final class DataReceiver extends BasicProcessWithCallBack {

        private final Set<String> availableChannels = new TreeSet<>();
        private long packetCount;
        private Double firstTimestampMs;
        private double smoothedSampleRateHz = Double.NaN;
        private long lastUiDispatchNanos;

        @Override
        protected void processMsgFromCallback(ShimmerMsg shimmerMessage) {
            int id = shimmerMessage.mIdentifier;
            Object payload = shimmerMessage.mB;

            if (id == ShimmerPC.MSG_IDENTIFIER_STATE_CHANGE) {
                handleStateChange((CallbackObject) payload);
            } else if (id == ShimmerPC.MSG_IDENTIFIER_NOTIFICATION_MESSAGE) {
                handleNotification((CallbackObject) payload);
            } else if (id == ShimmerPC.MSG_IDENTIFIER_DATA_PACKET) {
                handleDataPacket((ObjectCluster) payload);
            } else if (id == ShimmerPC.MSG_IDENTIFIER_PACKET_RECEPTION_RATE_OVERALL) {
                publishLog("Received a packet reception quality update.");
            }
        }

        private void handleStateChange(CallbackObject callbackObject) {
            BT_STATE state = callbackObject.mState;
            publishLog("Bluetooth state: " + state);

            String stateName = state == null ? "" : state.name().toUpperCase(Locale.ROOT);

            if (state == BT_STATE.CONNECTING) {
                publishStatus(ConnectionStatus.CONNECTING, "Connection initialized, waiting for full device setup...");
            } else if ("CONNECTED".equals(stateName) || "READY".equals(stateName)) {
                publishStatus(ConnectionStatus.READY, "Serial port is open — waiting for FULLY_INITIALIZED.");
            } else if ("STREAMING".equals(stateName)) {
                publishStatus(ConnectionStatus.STREAMING, "Streaming is active.");
            } else if ((state == BT_STATE.DISCONNECTED || state == BT_STATE.CONNECTION_LOST) && connecting.get()) {
                initSuccess.set(false);
                CountDownLatch latch = initLatch;
                if (latch != null) {
                    latch.countDown();
                }
            } else if (state == BT_STATE.DISCONNECTED || state == BT_STATE.CONNECTION_LOST) {
                publishStatus(ConnectionStatus.DISCONNECTED, "Connection was closed or lost.");
            }
        }

        private void handleNotification(CallbackObject callbackObject) {
            int indicator = callbackObject.mIndicator;
            if (indicator == ShimmerPC.NOTIFICATION_SHIMMER_FULLY_INITIALIZED) {
                initSuccess.set(true);
                CountDownLatch latch = initLatch;
                if (latch != null) {
                    latch.countDown();
                }
                publishLog("Device reported FULLY_INITIALIZED.");
                publishStatus(ConnectionStatus.READY, "Shimmer is ready.");
            } else if (indicator == ShimmerPC.NOTIFICATION_SHIMMER_START_STREAMING) {
                publishStatus(ConnectionStatus.STREAMING, "Streaming is active.");
                publishLog("Shimmer started streaming.");
            } else if (indicator == ShimmerPC.NOTIFICATION_SHIMMER_STOP_STREAMING) {
                publishStatus(ConnectionStatus.READY, "Streaming stopped.");
                publishLog("Shimmer stopped streaming.");
            }
        }

        private void handleDataPacket(ObjectCluster cluster) {
            packetCount++;
            if (availableChannels.addAll(cluster.getChannelNamesFromKeySet())) {
                listener.onChannelsDiscovered(Set.copyOf(availableChannels));
                publishLog("Detected channels: " + String.join(", ", availableChannels));
            }

            SensorSnapshot snapshot = createSnapshot(cluster, packetCount, availableChannels);
            recordedSnapshots.add(snapshot);
            for (PacketListener packetListener : packetListeners) {
                packetListener.onPacket(snapshot);
            }

            long now = System.nanoTime();
            if (now - lastUiDispatchNanos >= UI_DISPATCH_INTERVAL_NANOS) {
                lastUiDispatchNanos = now;
                listener.onSnapshot(snapshot);
            }
        }

        private SensorSnapshot createSnapshot(ObjectCluster cluster, long currentPacketCount, Set<String> channels) {
            Map<String, Double> channelValues = buildChannelValues(cluster);
            Double timestampMs = firstNonNull(
                    channelValues.get("System_Timestamp_Plot_Zeroed"),
                    channelValues.get("System Timestamp Plot Zeroed"),
                    channelValues.get("System_Timestamp_Plot"),
                    channelValues.get("System Timestamp Plot"),
                    channelValues.get("Timestamp"));

            double timeSeconds = toRelativeSeconds(timestampMs);
            updateSampleRate(timeSeconds);

            return new SensorSnapshot(
                    timeSeconds,
                    currentPacketCount,
                    smoothedSampleRateHz,
                    firstNonNull(channelValues.get("Accel_WR_X"), channelValues.get("Accel_LN_X"), channelValues.get("Wide Range Accelerometer X"), channelValues.get("Low Noise Accelerometer X"), channelValues.get("Accelerometer X")),
                    firstNonNull(channelValues.get("Accel_WR_Y"), channelValues.get("Accel_LN_Y"), channelValues.get("Wide Range Accelerometer Y"), channelValues.get("Low Noise Accelerometer Y"), channelValues.get("Accelerometer Y")),
                    firstNonNull(channelValues.get("Accel_WR_Z"), channelValues.get("Accel_LN_Z"), channelValues.get("Wide Range Accelerometer Z"), channelValues.get("Low Noise Accelerometer Z"), channelValues.get("Accelerometer Z")),
                    firstNonNull(channelValues.get("Gyro_X"), channelValues.get("Gyroscope X")),
                    firstNonNull(channelValues.get("Gyro_Y"), channelValues.get("Gyroscope Y")),
                    firstNonNull(channelValues.get("Gyro_Z"), channelValues.get("Gyroscope Z")),
                    firstNonNull(channelValues.get("Batt_Percentage"), channelValues.get("Battery Percentage"), channelValues.get("Battery Level")),
                    firstNonNull(channelValues.get("Packet_Reception_Rate_Current"), channelValues.get("Packet Reception Rate Current")),
                    firstNonNull(channelValues.get("Packet_Reception_Rate_Trial"), channelValues.get("Packet Reception Rate Trial")),
                    timestampMs,
                    channels,
                    channelValues);
        }

        private Map<String, Double> buildChannelValues(ObjectCluster cluster) {
            Map<String, Double> values = new LinkedHashMap<>();
            for (String channelName : cluster.getChannelNamesFromKeySet()) {
                Double value = valueFromFormats(cluster.getCollectionOfFormatClusters(channelName));
                if (value != null) {
                    values.put(channelName, value);
                }
            }
            return values;
        }

        private Double firstNonNull(Double... values) {
            for (Double value : values) {
                if (value != null) {
                    return value;
                }
            }
            return null;
        }

        private double toRelativeSeconds(Double timestampMs) {
            if (timestampMs == null) {
                return Math.max(0L, packetCount - 1L) / samplingRateHz;
            }
            if (firstTimestampMs == null) {
                firstTimestampMs = timestampMs;
            }
            return (timestampMs - firstTimestampMs) / 1000.0;
        }

        private void updateSampleRate(double timeSeconds) {
            if (timeSeconds <= 0.0 || packetCount <= 1) {
                return;
            }
            double rate = packetCount / timeSeconds;
            if (Double.isNaN(smoothedSampleRateHz)) {
                smoothedSampleRateHz = rate;
            } else {
                smoothedSampleRateHz = (smoothedSampleRateHz * 0.85) + (rate * 0.15);
            }
        }

        private Double valueFromFormats(Collection<FormatCluster> formats) {
            if (formats == null || formats.isEmpty()) {
                return null;
            }
            for (String format : FORMAT_PRIORITY) {
                FormatCluster formatCluster = ObjectCluster.returnFormatCluster(formats, format);
                if (formatCluster != null) {
                    return formatCluster.mData;
                }
            }
            return formats.iterator().next().mData;
        }
    }

    private static final class NamedThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "shimmer-controller");
            thread.setDaemon(true);
            return thread;
        }
    }
}
