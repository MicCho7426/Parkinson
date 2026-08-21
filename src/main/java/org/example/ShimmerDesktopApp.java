package org.example;

import org.knowm.xchart.XChartPanel;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.style.Styler;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.event.ChangeListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

public final class ShimmerDesktopApp extends JFrame implements ShimmerController.Listener {

    private static final Locale LOCALE = Locale.US;
    private static final int MAX_POINTS = 240;
    private static final int MAX_DISPLAY_SNAPSHOTS = 2_000;
    private static final String NONE_CHANNEL = "(none)";
    private static final String[] SERIES_KEYS = {"Line 1", "Line 2", "Line 3"};
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FILE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final String[][] DEFAULT_CHANNEL_ALIASES = {
            {"Accel_WR_X", "Accel_LN_X", "Wide Range Accelerometer X", "Low Noise Accelerometer X", "Accelerometer X"},
            {"Accel_WR_Y", "Accel_LN_Y", "Wide Range Accelerometer Y", "Low Noise Accelerometer Y", "Accelerometer Y"},
            {"Accel_WR_Z", "Accel_LN_Z", "Wide Range Accelerometer Z", "Low Noise Accelerometer Z", "Accelerometer Z"},
            {"Gyro_X", "Gyroscope X"},
            {"Gyro_Y", "Gyroscope Y"},
            {"Gyro_Z", "Gyroscope Z"}
    };

    private final ShimmerController controller = new ShimmerController(this);

    private final JComboBox<String> comPortCombo = new JComboBox<>();
    private final JTextField deviceNameField = new JTextField("Shimmer3_5500", 14);
    private final JButton refreshPortsButton = new JButton("Refresh ports");
    private final JButton connectButton = new JButton("Connect");
    private final JButton testConnectionButton = new JButton("Test connection");
    private final JButton startButton = new JButton("Start streaming");
    private final JButton stopButton = new JButton("Stop streaming");
    private final JButton disconnectButton = new JButton("Disconnect");
    private final JButton exportCsvButton = new JButton("Export CSV");
    private final JButton openChartWindowButton = new JButton("Open chart window");
    private final JLabel statusValue = new JLabel("Disconnected");

    private final JLabel packetsValue = new JLabel("0");
    private final JLabel sampleRateValue = new JLabel("—");
    private final JLabel accelXValue = new JLabel("—");
    private final JLabel accelYValue = new JLabel("—");
    private final JLabel accelZValue = new JLabel("—");
    private final JLabel accelMagnitudeValue = new JLabel("—");
    private final JLabel gyroXValue = new JLabel("—");
    private final JLabel gyroYValue = new JLabel("—");
    private final JLabel gyroZValue = new JLabel("—");
    private final JLabel gyroMagnitudeValue = new JLabel("—");
    private final JLabel batteryValue = new JLabel("—");
    private final JLabel packetReceptionValue = new JLabel("—");
    private final JLabel timestampValue = new JLabel("—");

    private final JSpinner accelThresholdSpinner = new JSpinner(new SpinnerNumberModel(15.0, 0.1, 200.0, 0.5));
    private final JSpinner gyroThresholdSpinner = new JSpinner(new SpinnerNumberModel(250.0, 1.0, 5000.0, 5.0));
    private final JSpinner batteryThresholdSpinner = new JSpinner(new SpinnerNumberModel(20.0, 1.0, 100.0, 1.0));
    private final JSpinner receptionThresholdSpinner = new JSpinner(new SpinnerNumberModel(95.0, 1.0, 100.0, 1.0));
    private final JSpinner sampleRateThresholdSpinner = new JSpinner(new SpinnerNumberModel(100.0, 1.0, 1024.0, 1.0));

    private final JTextArea warningsArea = new JTextArea(8, 30);
    private final JTextArea logArea = new JTextArea(12, 40);
    private final DefaultListModel<String> channelsModel = new DefaultListModel<>();

    private final JComboBox<ChartLayoutMode> chartLayoutCombo = new JComboBox<>(ChartLayoutMode.values());
    private final JComboBox<String> chart1Line1Combo = createChannelSelector();
    private final JComboBox<String> chart1Line2Combo = createChannelSelector();
    private final JComboBox<String> chart1Line3Combo = createChannelSelector();
    private final JComboBox<String> chart2Line1Combo = createChannelSelector();
    private final JComboBox<String> chart2Line2Combo = createChannelSelector();
    private final JComboBox<String> chart2Line3Combo = createChannelSelector();
    private final List<JComboBox<String>> chartSelectors = List.of(
            chart1Line1Combo,
            chart1Line2Combo,
            chart1Line3Combo,
            chart2Line1Combo,
            chart2Line2Combo,
            chart2Line3Combo);

    private final XYChart chartA = createChart("Chart A", "Sensor value");
    private final XYChart chartB = createChart("Chart B", "Sensor value");
    private final XChartPanel<XYChart> chartAPanel = new XChartPanel<>(chartA);
    private final XChartPanel<XYChart> chartBPanel = new XChartPanel<>(chartB);
    private final List<XChartPanel<XYChart>> chartPanels = new ArrayList<>();
    private final JPanel chartACard = buildChartCard("Chart A", chartAPanel);
    private final JPanel chartBCard = buildChartCard("Chart B", chartBPanel);
    private final JPanel chartsViewport = new JPanel(new BorderLayout());

    private final List<SensorSnapshot> displaySnapshots = new ArrayList<>();
    private final List<Double> timeData = new ArrayList<>();
    private final List<List<Double>> chartSeriesData = List.of(
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

    private volatile boolean updatingChannelSelectors;
    private SensorSnapshot lastSnapshot;
    private ChartWindow chartWindow;

    public ShimmerDesktopApp() {
        super("Shimmer Monitor Desktop");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1500, 940));
        setLocationRelativeTo(null);

        configureControls();
        chartPanels.add(chartAPanel);
        chartPanels.add(chartBPanel);
        setContentPane(buildContent());
        registerListeners();
        updateButtons(ShimmerController.ConnectionStatus.DISCONNECTED);
        seedCharts();
        rebuildChartLayout();
        refreshDetectedPorts(false);

        warningsArea.setText("No measurement data yet — start streaming to see live values.");
        logArea.setText("Application ready. Choose a COM port, connect to the device, and wait for FULLY_INITIALIZED.\n");
        pack();
    }

    private void configureControls() {
        comPortCombo.setEditable(true);
        comPortCombo.setPreferredSize(new Dimension(120, 28));
        exportCsvButton.setEnabled(false);
        statusValue.setFont(statusValue.getFont().deriveFont(Font.BOLD));
        warningsArea.setEditable(false);
        warningsArea.setLineWrap(true);
        warningsArea.setWrapStyleWord(true);
        warningsArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        chartLayoutCombo.setSelectedItem(ChartLayoutMode.SIDE_BY_SIDE);
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        root.add(buildConnectionPanel(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Dashboard", buildDashboardTab());
        tabs.addTab("Bluetooth guide", buildBluetoothHelpPanel());

        root.add(tabs, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildConnectionPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("Shimmer3 connection"));

        JPanel rowOne = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        rowOne.add(new JLabel("Device name:"));
        rowOne.add(deviceNameField);
        rowOne.add(new JLabel("COM port:"));
        rowOne.add(comPortCombo);
        rowOne.add(refreshPortsButton);
        rowOne.add(connectButton);
        rowOne.add(testConnectionButton);

        JPanel rowTwo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        rowTwo.add(startButton);
        rowTwo.add(stopButton);
        rowTwo.add(disconnectButton);
        rowTwo.add(exportCsvButton);
        rowTwo.add(Box.createHorizontalStrut(12));
        rowTwo.add(new JLabel("Status:"));
        rowTwo.add(statusValue);

        panel.add(rowOne, BorderLayout.NORTH);
        panel.add(rowTwo, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildDashboardTab() {
        JPanel dashboard = new JPanel(new BorderLayout(12, 12));

        JPanel chartArea = new JPanel(new BorderLayout(8, 8));
        chartArea.add(buildChartToolbar(), BorderLayout.NORTH);
        chartArea.add(chartsViewport, BorderLayout.CENTER);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartArea, buildBottomSection());
        splitPane.setResizeWeight(0.76);
        splitPane.setOneTouchExpandable(true);
        splitPane.setContinuousLayout(true);
        dashboard.add(splitPane, BorderLayout.CENTER);
        return dashboard;
    }

    private JPanel buildChartToolbar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        panel.add(new JLabel("Chart layout:"));
        panel.add(chartLayoutCombo);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(openChartWindowButton);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(new JLabel("Use 'Chart setup' below to choose channels for each line."));
        return panel;
    }

    private JPanel buildChartCard(String title, XChartPanel<XYChart> chartPanel) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(chartPanel, BorderLayout.CENTER);
        return panel;
    }

    private JTabbedPane buildBottomSection() {
        JTabbedPane bottomTabs = new JTabbedPane();
        bottomTabs.addTab("Metrics", buildMetricsPanel());
        bottomTabs.addTab("Chart setup", buildChartSetupPanel());
        bottomTabs.addTab("Thresholds & alerts", buildThresholdPanel());
        bottomTabs.addTab("Detected channels", buildChannelsPanel());
        bottomTabs.addTab("Log", buildLogPanel());
        return bottomTabs;
    }

    private JPanel buildChartSetupPanel() {
        JPanel wrapper = new JPanel(new BorderLayout(12, 12));
        wrapper.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        topBar.add(new JLabel("Choose the chart layout from the toolbar above the charts."));

        JPanel selectorGrid = new JPanel(new GridLayout(1, 2, 12, 12));
        selectorGrid.add(buildChartSelectorGroup("Chart A channels", chart1Line1Combo, chart1Line2Combo, chart1Line3Combo));
        selectorGrid.add(buildChartSelectorGroup("Chart B channels", chart2Line1Combo, chart2Line2Combo, chart2Line3Combo));

        wrapper.add(topBar, BorderLayout.NORTH);
        wrapper.add(selectorGrid, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildChartSelectorGroup(String title, JComboBox<String> line1Combo, JComboBox<String> line2Combo, JComboBox<String> line3Combo) {
        JPanel panel = new JPanel(new GridLayout(3, 2, 8, 8));
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(new JLabel("Line 1 channel:"));
        panel.add(line1Combo);
        panel.add(new JLabel("Line 2 channel:"));
        panel.add(line2Combo);
        panel.add(new JLabel("Line 3 channel:"));
        panel.add(line3Combo);
        return panel;
    }

    private JPanel buildMetricsPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 4, 12, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        addMetric(panel, "Packets", packetsValue);
        addMetric(panel, "Effective sample rate", sampleRateValue);
        addMetric(panel, "Battery", batteryValue);
        addMetric(panel, "Packet reception", packetReceptionValue);

        addMetric(panel, "Accel X", accelXValue);
        addMetric(panel, "Accel Y", accelYValue);
        addMetric(panel, "Accel Z", accelZValue);
        addMetric(panel, "|Accel|", accelMagnitudeValue);

        addMetric(panel, "Gyro X", gyroXValue);
        addMetric(panel, "Gyro Y", gyroYValue);
        addMetric(panel, "Gyro Z", gyroZValue);
        addMetric(panel, "|Gyro|", gyroMagnitudeValue);

        addMetric(panel, "Sensor timestamp", timestampValue);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(panel, BorderLayout.NORTH);
        return wrapper;
    }

    private JPanel buildThresholdPanel() {
        JPanel container = new JPanel(new BorderLayout(12, 12));
        container.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel form = new JPanel(new GridLayout(0, 2, 12, 8));
        form.add(new JLabel("Max |Accel| [m/s²]"));
        form.add(accelThresholdSpinner);
        form.add(new JLabel("Max |Gyro| [deg/s]"));
        form.add(gyroThresholdSpinner);
        form.add(new JLabel("Min battery [%]"));
        form.add(batteryThresholdSpinner);
        form.add(new JLabel("Min packet reception [%]"));
        form.add(receptionThresholdSpinner);
        form.add(new JLabel("Min effective Hz"));
        form.add(sampleRateThresholdSpinner);

        container.add(form, BorderLayout.NORTH);
        container.add(new JScrollPane(warningsArea), BorderLayout.CENTER);
        return container;
    }

    private JPanel buildChannelsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(new JScrollPane(new JList<>(channelsModel)), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildLogPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildBluetoothHelpPanel() {
        JTextArea help = new JTextArea();
        help.setEditable(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        help.setText("""
                RECOMMENDED SHIMMER3 BLUETOOTH PROCEDURE (Windows)

                1. Pair the device only once in Windows Bluetooth settings.
                2. Check the COM port assigned to the device in Device Manager.
                   In most setups the outgoing SPP COM port is the correct one.
                3. Power on Shimmer and give Windows a moment to restore the virtual COM port.
                4. In the application, click Connect and wait for full initialization.
                   Opening the COM port alone does not mean the device is ready.
                5. Start streaming only after the device reaches the ready state.
                6. When you finish, stop streaming first and disconnect afterwards.
                7. If the previous session ended abruptly and the device remained in streaming mode,
                   first try stopping streaming or power-cycling Shimmer.
                8. You should not need to remove and re-pair the device before every run.
                   Re-pairing should be a fallback only when Windows loses the COM port or the SPP binding.

                GOOD PRACTICES
                - Do not keep the same COM port open in two applications at the same time.
                - If Windows created two COM ports, test the outgoing one first.
                - If initialization does not finish within ~30 seconds, the usual causes are a stale COM port,
                  another application still owning the device, or a previous session that did not shut down cleanly.
                - If you see warnings about unexpected packet headers, the device may already have been streaming
                  before the app finished synchronizing the Shimmer protocol.

                RECOMMENDED SESSION CYCLE
                Power on -> Connect -> Wait for FULLY_INITIALIZED -> Start streaming ->
                Stop streaming -> Disconnect -> Power off (optional)
                """);

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(new JScrollPane(help), BorderLayout.CENTER);
        return panel;
    }

    private void registerListeners() {
        connectButton.addActionListener(e -> controller.connect(selectedComPort(), deviceNameField.getText()));
        testConnectionButton.addActionListener(e -> controller.testConnection(selectedComPort(), deviceNameField.getText()));
        startButton.addActionListener(e -> controller.startStreaming());
        stopButton.addActionListener(e -> controller.stopStreaming());
        disconnectButton.addActionListener(e -> controller.disconnect());
        refreshPortsButton.addActionListener(e -> refreshDetectedPorts(true));
        exportCsvButton.addActionListener(e -> exportCsv());
        openChartWindowButton.addActionListener(e -> openChartWindow());
        chartLayoutCombo.addActionListener(e -> rebuildChartLayout());

        ChangeListener thresholdListener = e -> refreshWarnings(lastSnapshot);
        accelThresholdSpinner.addChangeListener(thresholdListener);
        gyroThresholdSpinner.addChangeListener(thresholdListener);
        batteryThresholdSpinner.addChangeListener(thresholdListener);
        receptionThresholdSpinner.addChangeListener(thresholdListener);
        sampleRateThresholdSpinner.addChangeListener(thresholdListener);

        for (JComboBox<String> selector : chartSelectors) {
            selector.addActionListener(e -> {
                if (!updatingChannelSelectors) {
                    rebuildChartsFromDisplaySnapshots();
                }
            });
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                controller.shutdown();
            }
        });
    }

    @Override
    public void onConnectionStateChanged(ShimmerController.ConnectionStatus status, String message) {
        SwingUtilities.invokeLater(() -> {
            statusValue.setText(message);
            statusValue.setForeground(colorForStatus(status));
            updateButtons(status);
        });
    }

    @Override
    public void onSnapshot(SensorSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> updateDashboard(snapshot));
    }

    @Override
    public void onChannelsDiscovered(Set<String> channels) {
        SwingUtilities.invokeLater(() -> {
            channelsModel.clear();
            channels.stream().sorted().forEach(channelsModel::addElement);
            updateChannelSelectors(channels);
        });
    }

    @Override
    public void onLogMessage(String message) {
        SwingUtilities.invokeLater(() -> appendLog(message));
    }

    @Override
    public void onSessionReset() {
        SwingUtilities.invokeLater(this::resetSessionData);
    }

    private void updateDashboard(SensorSnapshot snapshot) {
        lastSnapshot = snapshot;
        packetsValue.setText(Long.toString(snapshot.packetCount()));
        sampleRateValue.setText(formatValue(snapshot.sampleRateHz(), "Hz"));
        accelXValue.setText(formatValue(snapshot.accelX(), "m/s²"));
        accelYValue.setText(formatValue(snapshot.accelY(), "m/s²"));
        accelZValue.setText(formatValue(snapshot.accelZ(), "m/s²"));
        accelMagnitudeValue.setText(formatValue(snapshot.accelMagnitude(), "m/s²"));
        gyroXValue.setText(formatValue(snapshot.gyroX(), "deg/s"));
        gyroYValue.setText(formatValue(snapshot.gyroY(), "deg/s"));
        gyroZValue.setText(formatValue(snapshot.gyroZ(), "deg/s"));
        gyroMagnitudeValue.setText(formatValue(snapshot.gyroMagnitude(), "deg/s"));
        batteryValue.setText(formatValue(snapshot.batteryPercent(), "%"));

        Double reception = snapshot.packetReceptionRateCurrent() != null
                ? snapshot.packetReceptionRateCurrent()
                : snapshot.packetReceptionRateTrial();
        packetReceptionValue.setText(formatValue(reception, "%"));
        timestampValue.setText(formatValue(snapshot.sensorTimestampMs(), "ms"));

        displaySnapshots.add(snapshot);
        while (displaySnapshots.size() > MAX_DISPLAY_SNAPSHOTS) {
            displaySnapshots.remove(0);
        }

        appendChartPoint(snapshot);
        refreshWarnings(snapshot);
        exportCsvButton.setEnabled(true);
    }

    private void appendChartPoint(SensorSnapshot snapshot) {
        timeData.add(snapshot.timeSeconds());
        for (int i = 0; i < chartSelectors.size(); i++) {
            chartSeriesData.get(i).add(valueOrNaN(snapshot.channelValue(selectedChannel(chartSelectors.get(i)))));
        }
        trimSeriesIfNeeded();
        refreshChartSeries();
    }

    private void rebuildChartsFromDisplaySnapshots() {
        timeData.clear();
        chartSeriesData.forEach(List::clear);

        if (displaySnapshots.isEmpty()) {
            seedCharts();
            return;
        }

        for (SensorSnapshot snapshot : displaySnapshots) {
            timeData.add(snapshot.timeSeconds());
            for (int i = 0; i < chartSelectors.size(); i++) {
                chartSeriesData.get(i).add(valueOrNaN(snapshot.channelValue(selectedChannel(chartSelectors.get(i)))));
            }
        }

        trimSeriesIfNeeded();
        refreshChartSeries();
    }

    private void trimSeriesIfNeeded() {
        while (timeData.size() > MAX_POINTS) {
            timeData.remove(0);
            chartSeriesData.forEach(series -> series.remove(0));
        }
    }

    private void refreshChartSeries() {
        chartA.updateXYSeries(SERIES_KEYS[0], timeData, chartSeriesData.get(0), null);
        chartA.updateXYSeries(SERIES_KEYS[1], timeData, chartSeriesData.get(1), null);
        chartA.updateXYSeries(SERIES_KEYS[2], timeData, chartSeriesData.get(2), null);
        chartB.updateXYSeries(SERIES_KEYS[0], timeData, chartSeriesData.get(3), null);
        chartB.updateXYSeries(SERIES_KEYS[1], timeData, chartSeriesData.get(4), null);
        chartB.updateXYSeries(SERIES_KEYS[2], timeData, chartSeriesData.get(5), null);
        repaintAllChartPanels();
    }

    private void repaintAllChartPanels() {
        for (XChartPanel<XYChart> panel : List.copyOf(chartPanels)) {
            panel.repaint();
        }
    }

    private void rebuildChartLayout() {
        chartsViewport.removeAll();
        ChartLayoutMode layoutMode = (ChartLayoutMode) chartLayoutCombo.getSelectedItem();
        if (layoutMode == null) {
            layoutMode = ChartLayoutMode.SIDE_BY_SIDE;
        }

        switch (layoutMode) {
            case SIDE_BY_SIDE -> {
                JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, chartACard, chartBCard);
                splitPane.setResizeWeight(0.5);
                splitPane.setOneTouchExpandable(true);
                splitPane.setContinuousLayout(true);
                chartsViewport.add(splitPane, BorderLayout.CENTER);
            }
            case STACKED -> {
                JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartACard, chartBCard);
                splitPane.setResizeWeight(0.5);
                splitPane.setOneTouchExpandable(true);
                splitPane.setContinuousLayout(true);
                chartsViewport.add(splitPane, BorderLayout.CENTER);
            }
            case FOCUS_CHART_A -> chartsViewport.add(chartACard, BorderLayout.CENTER);
            case FOCUS_CHART_B -> chartsViewport.add(chartBCard, BorderLayout.CENTER);
        }

        chartsViewport.revalidate();
        chartsViewport.repaint();
    }

    private void resetSessionData() {
        lastSnapshot = null;
        packetsValue.setText("0");
        sampleRateValue.setText("—");
        accelXValue.setText("—");
        accelYValue.setText("—");
        accelZValue.setText("—");
        accelMagnitudeValue.setText("—");
        gyroXValue.setText("—");
        gyroYValue.setText("—");
        gyroZValue.setText("—");
        gyroMagnitudeValue.setText("—");
        batteryValue.setText("—");
        packetReceptionValue.setText("—");
        timestampValue.setText("—");
        channelsModel.clear();
        displaySnapshots.clear();
        exportCsvButton.setEnabled(false);

        timeData.clear();
        chartSeriesData.forEach(List::clear);
        updateChannelSelectors(Set.of());
        seedCharts();
        refreshWarnings(null);
    }

    private void refreshWarnings(SensorSnapshot snapshot) {
        ThresholdConfig config = currentThresholdConfig();
        List<String> warnings = config.evaluate(snapshot);
        boolean hasAlarm = warnings.stream().anyMatch(line -> !line.startsWith("No alerts"));
        warningsArea.setForeground(hasAlarm ? new Color(170, 30, 30) : new Color(0, 110, 0));
        warningsArea.setText(String.join("\n", warnings));
    }

    private ThresholdConfig currentThresholdConfig() {
        return new ThresholdConfig(
                ((Number) accelThresholdSpinner.getValue()).doubleValue(),
                ((Number) gyroThresholdSpinner.getValue()).doubleValue(),
                ((Number) batteryThresholdSpinner.getValue()).doubleValue(),
                ((Number) receptionThresholdSpinner.getValue()).doubleValue(),
                ((Number) sampleRateThresholdSpinner.getValue()).doubleValue());
    }

    private void updateButtons(ShimmerController.ConnectionStatus status) {
        connectButton.setEnabled(status == ShimmerController.ConnectionStatus.DISCONNECTED || status == ShimmerController.ConnectionStatus.ERROR);
        testConnectionButton.setEnabled(status == ShimmerController.ConnectionStatus.DISCONNECTED || status == ShimmerController.ConnectionStatus.ERROR);
        startButton.setEnabled(status == ShimmerController.ConnectionStatus.READY);
        stopButton.setEnabled(status == ShimmerController.ConnectionStatus.STREAMING);
        disconnectButton.setEnabled(status != ShimmerController.ConnectionStatus.DISCONNECTED);
    }

    private void refreshDetectedPorts(boolean logResult) {
        String previousSelection = selectedComPort();
        refreshPortsButton.setEnabled(false);

        CompletableFuture.supplyAsync(PortDetector::detectPorts)
                .whenComplete((ports, throwable) -> SwingUtilities.invokeLater(() -> {
                    refreshPortsButton.setEnabled(true);
                    if (throwable != null) {
                        appendLog("Failed to detect COM ports automatically: " + throwable.getMessage());
                        return;
                    }
                    applyDetectedPorts(ports, previousSelection);
                    if (logResult) {
                        if (ports.isEmpty()) {
                            appendLog("No COM ports were detected automatically. You can still type one manually.");
                        } else {
                            appendLog("Detected COM ports: " + String.join(", ", ports));
                        }
                    }
                }));
    }

    private void applyDetectedPorts(List<String> ports, String previousSelection) {
        comPortCombo.removeAllItems();
        for (String port : ports) {
            comPortCombo.addItem(port);
        }
        String preferred = (previousSelection != null && !previousSelection.isBlank())
                ? previousSelection
                : (ports.contains("COM6") ? "COM6" : ports.isEmpty() ? "COM6" : ports.get(0));
        comPortCombo.setSelectedItem(preferred);
        if (comPortCombo.isEditable()) {
            comPortCombo.getEditor().setItem(preferred);
        }
    }

    private void updateChannelSelectors(Set<String> channels) {
        updatingChannelSelectors = true;
        List<String> sortedChannels = new ArrayList<>(new TreeSet<>(channels));
        List<String> previousSelections = chartSelectors.stream()
                .map(this::selectedChannel)
                .toList();

        for (int i = 0; i < chartSelectors.size(); i++) {
            JComboBox<String> selector = chartSelectors.get(i);
            selector.removeAllItems();
            selector.addItem(NONE_CHANNEL);
            sortedChannels.forEach(selector::addItem);

            String targetSelection = previousSelections.get(i);
            if (targetSelection == null || !channels.contains(targetSelection)) {
                targetSelection = defaultChannelForIndex(channels, i);
            }
            selector.setSelectedItem(targetSelection == null ? NONE_CHANNEL : targetSelection);
        }
        updatingChannelSelectors = false;
        rebuildChartsFromDisplaySnapshots();
    }

    private String defaultChannelForIndex(Set<String> channels, int selectorIndex) {
        if (selectorIndex < 0 || selectorIndex >= DEFAULT_CHANNEL_ALIASES.length) {
            return NONE_CHANNEL;
        }
        return Arrays.stream(DEFAULT_CHANNEL_ALIASES[selectorIndex])
                .filter(channels::contains)
                .findFirst()
                .orElse(NONE_CHANNEL);
    }

    private void exportCsv() {
        List<SensorSnapshot> snapshots = controller.getRecordedSnapshots();
        if (snapshots.isEmpty()) {
            appendLog("No recorded data available yet. Start streaming first.");
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Export recorded session to CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files (*.csv)", "csv"));
        chooser.setSelectedFile(new File("shimmer-session-" + LocalDateTime.now().format(FILE_TIME_FORMATTER) + ".csv"));

        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path selectedPath = chooser.getSelectedFile().toPath();
        if (!selectedPath.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            selectedPath = selectedPath.resolveSibling(selectedPath.getFileName() + ".csv");
        }

        try {
            CsvExporter.export(selectedPath, snapshots);
            appendLog("CSV exported to: " + selectedPath.toAbsolutePath());
            JOptionPane.showMessageDialog(this,
                    "CSV export completed successfully.\n" + selectedPath.toAbsolutePath(),
                    "CSV export",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception e) {
            appendLog("CSV export failed: " + e.getMessage());
            JOptionPane.showMessageDialog(this,
                    "CSV export failed:\n" + e.getMessage(),
                    "CSV export",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openChartWindow() {
        if (chartWindow == null) {
            chartWindow = new ChartWindow();
        }
        chartWindow.setVisible(true);
        chartWindow.toFront();
        chartWindow.requestFocus();
    }

    private void appendLog(String message) {
        logArea.append("[" + LocalTime.now().format(TIME_FORMATTER) + "] " + message + System.lineSeparator());
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private XYChart createChart(String title, String yAxisTitle) {
        XYChart chart = new XYChartBuilder()
                .width(640)
                .height(320)
                .title(title)
                .xAxisTitle("Time [s]")
                .yAxisTitle(yAxisTitle)
                .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.InsideNE);
        chart.getStyler().setMarkerSize(2);
        chart.getStyler().setPlotGridLinesVisible(true);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);
        chart.getStyler().setXAxisMin(0.0);

        chart.addSeries(SERIES_KEYS[0], List.of(0.0), List.of(0.0));
        chart.addSeries(SERIES_KEYS[1], List.of(0.0), List.of(0.0));
        chart.addSeries(SERIES_KEYS[2], List.of(0.0), List.of(0.0));
        return chart;
    }

    private void seedCharts() {
        timeData.clear();
        chartSeriesData.forEach(List::clear);
        timeData.add(0.0);
        chartSeriesData.forEach(series -> series.add(0.0));
        refreshChartSeries();
    }

    private JComboBox<String> createChannelSelector() {
        JComboBox<String> selector = new JComboBox<>();
        selector.addItem(NONE_CHANNEL);
        return selector;
    }

    private void addMetric(JPanel panel, String label, JLabel valueLabel) {
        JPanel cell = new JPanel();
        cell.setLayout(new BoxLayout(cell, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(label);
        title.setForeground(new Color(80, 80, 80));
        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 16f));
        cell.add(title);
        cell.add(Box.createVerticalStrut(4));
        cell.add(valueLabel);
        cell.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        panel.add(cell);
    }

    private String selectedComPort() {
        Object editorItem = comPortCombo.isEditable() ? comPortCombo.getEditor().getItem() : comPortCombo.getSelectedItem();
        Object selectedItem = editorItem != null ? editorItem : comPortCombo.getSelectedItem();
        return selectedItem == null ? "" : selectedItem.toString().trim();
    }

    private String selectedChannel(JComboBox<String> selector) {
        Object selected = selector.getSelectedItem();
        if (selected == null) {
            return null;
        }
        String value = selected.toString().trim();
        return value.isBlank() || NONE_CHANNEL.equals(value) ? null : value;
    }

    private String formatValue(Double value, String unit) {
        if (value == null || Double.isNaN(value) || Double.isInfinite(value)) {
            return "—";
        }
        return String.format(LOCALE, "%.2f %s", value, unit).trim();
    }

    private String formatValue(double value, String unit) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "—";
        }
        return String.format(LOCALE, "%.2f %s", value, unit).trim();
    }

    private double valueOrNaN(Double value) {
        return value == null ? Double.NaN : value;
    }

    private Color colorForStatus(ShimmerController.ConnectionStatus status) {
        return switch (status) {
            case DISCONNECTED -> new Color(120, 120, 120);
            case CONNECTING -> new Color(190, 120, 0);
            case READY -> new Color(0, 110, 0);
            case STREAMING -> new Color(0, 70, 180);
            case ERROR -> new Color(170, 30, 30);
        };
    }

    private enum ChartLayoutMode {
        SIDE_BY_SIDE("Side by side"),
        STACKED("Top / bottom"),
        FOCUS_CHART_A("Chart A only"),
        FOCUS_CHART_B("Chart B only");

        private final String label;

        ChartLayoutMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final class ChartWindow extends JFrame {

        private final JComboBox<ChartLayoutMode> layoutCombo = new JComboBox<>(ChartLayoutMode.values());
        private final XChartPanel<XYChart> windowChartAPanel = new XChartPanel<>(chartA);
        private final XChartPanel<XYChart> windowChartBPanel = new XChartPanel<>(chartB);
        private final JPanel windowChartACard = buildChartCard("Chart A", windowChartAPanel);
        private final JPanel windowChartBCard = buildChartCard("Chart B", windowChartBPanel);
        private final JPanel viewport = new JPanel(new BorderLayout());

        private ChartWindow() {
            super("Charts - Full Window View");
            setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            setMinimumSize(new Dimension(1200, 800));
            setExtendedState(JFrame.MAXIMIZED_BOTH);

            chartPanels.add(windowChartAPanel);
            chartPanels.add(windowChartBPanel);

            layoutCombo.setSelectedItem(chartLayoutCombo.getSelectedItem());
            layoutCombo.addActionListener(e -> rebuildLayout());

            JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
            toolbar.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(220, 220, 220)),
                    BorderFactory.createEmptyBorder(4, 8, 4, 8)));
            toolbar.add(new JLabel("Chart layout:"));
            toolbar.add(layoutCombo);
            toolbar.add(Box.createHorizontalStrut(12));
            toolbar.add(new JLabel("This window is dedicated to charts only."));

            JPanel content = new JPanel(new BorderLayout(8, 8));
            content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            content.add(toolbar, BorderLayout.NORTH);
            content.add(viewport, BorderLayout.CENTER);

            setContentPane(content);
            rebuildLayout();

            addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    chartPanels.remove(windowChartAPanel);
                    chartPanels.remove(windowChartBPanel);
                    chartWindow = null;
                }
            });
        }

        private void rebuildLayout() {
            viewport.removeAll();
            ChartLayoutMode mode = (ChartLayoutMode) layoutCombo.getSelectedItem();
            if (mode == null) {
                mode = ChartLayoutMode.SIDE_BY_SIDE;
            }

            switch (mode) {
                case SIDE_BY_SIDE -> {
                    JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, windowChartACard, windowChartBCard);
                    splitPane.setResizeWeight(0.5);
                    splitPane.setOneTouchExpandable(true);
                    splitPane.setContinuousLayout(true);
                    viewport.add(splitPane, BorderLayout.CENTER);
                }
                case STACKED -> {
                    JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, windowChartACard, windowChartBCard);
                    splitPane.setResizeWeight(0.5);
                    splitPane.setOneTouchExpandable(true);
                    splitPane.setContinuousLayout(true);
                    viewport.add(splitPane, BorderLayout.CENTER);
                }
                case FOCUS_CHART_A -> viewport.add(windowChartACard, BorderLayout.CENTER);
                case FOCUS_CHART_B -> viewport.add(windowChartBCard, BorderLayout.CENTER);
            }

            viewport.revalidate();
            viewport.repaint();
            repaintAllChartPanels();
        }
    }
}
