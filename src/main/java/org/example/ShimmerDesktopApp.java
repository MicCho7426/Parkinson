package org.example;

import org.knowm.xchart.XChartPanel;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.XYSeries;
import org.knowm.xchart.style.Styler;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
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
import javax.swing.JToggleButton;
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
import java.util.function.DoubleConsumer;

/** Main Swing dashboard for device control, live data, charts, and session export. */
public final class ShimmerDesktopApp extends JFrame implements ShimmerController.Listener {

    private static final Locale LOCALE = Locale.US;
    private static final int MAX_DISPLAY_SNAPSHOTS = 20_000;
    private static final String NONE_CHANNEL = "(none)";
    private static final String[] SERIES_KEYS = {"Line 1", "Line 2", "Line 3"};
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FILE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final List<String> DERIVED_CHART_CHANNELS = List.of(
            SensorSnapshot.DERIVED_ACCEL_MAGNITUDE,
            SensorSnapshot.DERIVED_GYRO_MAGNITUDE,
            SensorSnapshot.DERIVED_SAMPLE_RATE,
            SensorSnapshot.DERIVED_PACKET_RECEPTION,
            SensorSnapshot.DERIVED_BATTERY_PERCENT);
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
    private final JButton openMeasurementWindowButton = new JButton("Take measurements");
    private final JComboBox<String> samplingRateCombo = new JComboBox<>(new String[]{"10.24", "51.2", "128", "256", "512", "1024"});
    private final DoubleConsumer samplingRateListener = rate -> SwingUtilities.invokeLater(
            () -> samplingRateCombo.setSelectedItem(formatSamplingRate(rate)));
    private final JButton openChartWindowButton = new JButton("Open chart window");
    private final JButton applyPresetButton = new JButton("Apply preset");
    private final JButton resetChartViewButton = new JButton("Reset view");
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
    private final JLabel sidebarPacketsValue = new JLabel("0");
    private final JLabel sidebarSampleRateValue = new JLabel("—");
    private final JLabel sidebarBatteryValue = new JLabel("—");
    private final JLabel sidebarPacketReceptionValue = new JLabel("—");

    private final JSpinner accelThresholdSpinner = new JSpinner(new SpinnerNumberModel(15.0, 0.1, 200.0, 0.5));
    private final JSpinner gyroThresholdSpinner = new JSpinner(new SpinnerNumberModel(250.0, 1.0, 5000.0, 5.0));
    private final JSpinner batteryThresholdSpinner = new JSpinner(new SpinnerNumberModel(20.0, 1.0, 100.0, 1.0));
    private final JSpinner receptionThresholdSpinner = new JSpinner(new SpinnerNumberModel(95.0, 1.0, 100.0, 1.0));
    private final JSpinner sampleRateThresholdSpinner = new JSpinner(new SpinnerNumberModel(100.0, 1.0, 1024.0, 1.0));

    private final JTextArea warningsArea = new JTextArea(8, 30);
    private final JTextArea logArea = new JTextArea(12, 40);
    private final DefaultListModel<String> channelsModel = new DefaultListModel<>();

    private final JComboBox<ChartLayoutMode> chartLayoutCombo = new JComboBox<>(ChartLayoutMode.values());
    private final JComboBox<ChartTimeWindow> timeWindowCombo = new JComboBox<>(ChartTimeWindow.values());
    private final JComboBox<ChartPreset> chartPresetCombo = new JComboBox<>(ChartPreset.values());
    private final JToggleButton pauseChartsToggle = new JToggleButton("Pause charts");
    private final JComboBox<String> chart1Line1Combo = createChannelSelector();
    private final JComboBox<String> chart1Line2Combo = createChannelSelector();
    private final JComboBox<String> chart1Line3Combo = createChannelSelector();
    private final JComboBox<String> chart2Line1Combo = createChannelSelector();
    private final JComboBox<String> chart2Line2Combo = createChannelSelector();
    private final JComboBox<String> chart2Line3Combo = createChannelSelector();
    private final JCheckBox chartAAutoRangeCheck = new JCheckBox("Auto Y range", true);
    private final JSpinner chartAMinSpinner = new JSpinner(new SpinnerNumberModel(-20.0, -10_000.0, 10_000.0, 0.5));
    private final JSpinner chartAMaxSpinner = new JSpinner(new SpinnerNumberModel(20.0, -10_000.0, 10_000.0, 0.5));
    private final JCheckBox chartBAutoRangeCheck = new JCheckBox("Auto Y range", true);
    private final JSpinner chartBMinSpinner = new JSpinner(new SpinnerNumberModel(-250.0, -10_000.0, 10_000.0, 1.0));
    private final JSpinner chartBMaxSpinner = new JSpinner(new SpinnerNumberModel(250.0, -10_000.0, 10_000.0, 1.0));
    private final List<JComboBox<String>> chartSelectors = List.of(
            chart1Line1Combo,
            chart1Line2Combo,
            chart1Line3Combo,
            chart2Line1Combo,
            chart2Line2Combo,
            chart2Line3Combo);

    private final XYChart chartA = createChart("Chart A");
    private final XYChart chartB = createChart("Chart B");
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
    private volatile boolean chartsPaused;
    private ShimmerController.ConnectionStatus lastConnectionStatus = ShimmerController.ConnectionStatus.DISCONNECTED;
    private String lastConnectionMessage = "Disconnected";
    private SensorSnapshot lastSnapshot;
    private ChartWindow chartWindow;
    private MeasurementWindow measurementWindow;

    /** Builds the dashboard and registers it as the Shimmer controller's UI listener. */
    public ShimmerDesktopApp() {
        super("Shimmer Monitor Desktop");
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1360, 860));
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
        timeWindowCombo.setSelectedItem(ChartTimeWindow.LAST_15_SECONDS);
        chartPresetCombo.setSelectedItem(ChartPreset.SHIMMER_DEFAULT);
        samplingRateCombo.setSelectedItem("256");
        pauseChartsToggle.setFocusPainted(false);
        updateRangeControlsEnabledState();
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
        rowTwo.add(openMeasurementWindowButton);
        rowTwo.add(Box.createHorizontalStrut(12));
        rowTwo.add(new JLabel("Status:"));
        rowTwo.add(statusValue);

        JPanel samplingRatePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        samplingRatePanel.add(new JLabel("Sampling rate (Hz):"));
        samplingRatePanel.add(samplingRateCombo);

        panel.add(rowOne, BorderLayout.NORTH);
        panel.add(rowTwo, BorderLayout.CENTER);
        panel.add(samplingRatePanel, BorderLayout.EAST);
        return panel;
    }

    private JPanel buildDashboardTab() {
        JPanel dashboard = new JPanel(new BorderLayout(12, 12));

        JPanel chartArea = buildChartWorkspace();

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartArea, buildBottomSection());
        splitPane.setResizeWeight(0.55);
        splitPane.setOneTouchExpandable(true);
        splitPane.setContinuousLayout(true);
        dashboard.add(splitPane, BorderLayout.CENTER);
        return dashboard;
    }

    private JPanel buildChartWorkspace() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.add(buildChartToolbar(), BorderLayout.NORTH);
        panel.add(chartsViewport, BorderLayout.CENTER);
        panel.add(buildChartSidebar(), BorderLayout.EAST);
        return panel;
    }

    private JPanel buildChartToolbar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 220, 220)),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
        panel.add(new JLabel("Chart layout:"));
        panel.add(chartLayoutCombo);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(new JLabel("Time window:"));
        panel.add(timeWindowCombo);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(pauseChartsToggle);
        panel.add(resetChartViewButton);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(openChartWindowButton);
        panel.add(Box.createHorizontalStrut(10));
        panel.add(new JLabel("Use the right sidebar tabs for presets, ranges and compact session info."));
        return panel;
    }

    private JPanel buildChartSidebar() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setPreferredSize(new Dimension(360, 0));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Chart sidebar"),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        panel.add(buildCompactLiveSummaryPanel(), BorderLayout.NORTH);
        panel.add(buildSidebarTabs(), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildCompactLiveSummaryPanel() {
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("Session quick status"));
        panel.add(compactMetricLabel("Packets"));
        panel.add(compactMetricValue(sidebarPacketsValue));
        panel.add(compactMetricLabel("Hz"));
        panel.add(compactMetricValue(sidebarSampleRateValue));
        panel.add(compactMetricLabel("Battery"));
        panel.add(compactMetricValue(sidebarBatteryValue));
        panel.add(compactMetricLabel("Reception"));
        panel.add(compactMetricValue(sidebarPacketReceptionValue));
        return panel;
    }

    private JTabbedPane buildSidebarTabs() {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Quick", wrapSidebarContent(buildQuickActionGroup()));
        tabs.addTab("Chart A", wrapSidebarContent(buildSingleRangePanel(
                "Chart A",
                "Use auto range for fast browsing or lock Y range for stable comparisons.",
                chartAAutoRangeCheck,
                chartAMinSpinner,
                chartAMaxSpinner)));
        tabs.addTab("Chart B", wrapSidebarContent(buildSingleRangePanel(
                "Chart B",
                "This tab gives full access to the second chart range even on smaller screens.",
                chartBAutoRangeCheck,
                chartBMinSpinner,
                chartBMaxSpinner)));
        tabs.addTab("Help", wrapSidebarContent(buildChartHelpPanel()));
        return tabs;
    }

    private JPanel buildQuickActionGroup() {
        JPanel panel = new JPanel(new GridLayout(0, 1, 8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("Live view"));

        JPanel presetRow = new JPanel(new BorderLayout(8, 6));
        presetRow.add(chartPresetCombo, BorderLayout.CENTER);
        presetRow.add(applyPresetButton, BorderLayout.EAST);

        panel.add(new JLabel("Preset channels:"));
        panel.add(presetRow);
        panel.add(new JLabel("Tip: use 5-15 s for live work, 30-60 s for calmer overview."));
        panel.add(new JLabel("Need exact scale? Open the Chart A / Chart B tabs in the right sidebar."));
        return panel;
    }

    private JPanel buildSingleRangePanel(String title, String description, JCheckBox autoRangeCheck, JSpinner minSpinner, JSpinner maxSpinner) {
        JPanel wrapper = new JPanel(new BorderLayout(0, 10));
        JLabel descriptionLabel = new JLabel("<html><body style='width:270px'>" + description + "</body></html>");
        descriptionLabel.setForeground(new Color(85, 85, 85));
        wrapper.add(descriptionLabel, BorderLayout.NORTH);

        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(autoRangeCheck);
        panel.add(new JLabel(""));
        panel.add(new JLabel("Y min:"));
        panel.add(minSpinner);
        panel.add(new JLabel("Y max:"));
        panel.add(maxSpinner);
        wrapper.add(panel, BorderLayout.CENTER);
        return wrapper;
    }

    private JPanel buildChartHelpPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel note = new JLabel("<html><body style='width:270px'>Derived channels are available in selectors: <b>|Accel|</b>, <b>|Gyro|</b>, sample rate, packet reception and battery.<br><br>Use manual Y range when comparing channels with different amplitude. If you want a cleaner workspace, keep only one chart in focus and move detailed channel selection to the <b>Chart setup</b> tab below.</body></html>");
        note.setForeground(new Color(85, 85, 85));
        panel.add(note, BorderLayout.NORTH);
        return panel;
    }

    private JScrollPane wrapSidebarContent(JPanel content) {
        JScrollPane scrollPane = new JScrollPane(content);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(14);
        return scrollPane;
    }

    private JLabel compactMetricLabel(String text) {
        JLabel label = new JLabel(text + ":");
        label.setForeground(new Color(80, 80, 80));
        return label;
    }

    private JLabel compactMetricValue(JLabel source) {
        source.setFont(source.getFont().deriveFont(Font.BOLD, 13f));
        return source;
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
        topBar.add(new JLabel("Choose channels here, then tune time window and Y ranges in the quick panel next to the charts."));

        JPanel selectorGrid = new JPanel(new GridLayout(0, 1, 12, 12));
        selectorGrid.add(buildChartSelectorGroup("Chart A channels", chart1Line1Combo, chart1Line2Combo, chart1Line3Combo));
        selectorGrid.add(buildChartSelectorGroup("Chart B channels", chart2Line1Combo, chart2Line2Combo, chart2Line3Combo));

        wrapper.add(topBar, BorderLayout.NORTH);
        JScrollPane scrollPane = new JScrollPane(selectorGrid);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(14);
        wrapper.add(scrollPane, BorderLayout.CENTER);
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
        JPanel panel = new JPanel(new GridLayout(0, 2, 12, 8));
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

        JScrollPane scrollPane = new JScrollPane(panel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(14);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(scrollPane, BorderLayout.CENTER);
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
        openMeasurementWindowButton.addActionListener(e -> openMeasurementWindow());
        samplingRateCombo.addActionListener(event -> {
            Object selected = samplingRateCombo.getSelectedItem();
            if (selected != null) {
                controller.setSamplingRateHz(Double.parseDouble(selected.toString()));
            }
        });
        controller.addSamplingRateListener(samplingRateListener);
        openChartWindowButton.addActionListener(e -> openChartWindow());
        applyPresetButton.addActionListener(e -> applySelectedPreset());
        resetChartViewButton.addActionListener(e -> resetChartView());
        chartLayoutCombo.addActionListener(e -> rebuildChartLayout());
        timeWindowCombo.addActionListener(e -> rebuildChartsFromDisplaySnapshots());
        pauseChartsToggle.addActionListener(e -> toggleChartPause());

        ChangeListener thresholdListener = e -> refreshWarnings(lastSnapshot);
        accelThresholdSpinner.addChangeListener(thresholdListener);
        gyroThresholdSpinner.addChangeListener(thresholdListener);
        batteryThresholdSpinner.addChangeListener(thresholdListener);
        receptionThresholdSpinner.addChangeListener(thresholdListener);
        sampleRateThresholdSpinner.addChangeListener(thresholdListener);

        registerRangeListeners(chartAAutoRangeCheck, chartAMinSpinner, chartAMaxSpinner);
        registerRangeListeners(chartBAutoRangeCheck, chartBMinSpinner, chartBMaxSpinner);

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
                controller.removeSamplingRateListener(samplingRateListener);
                controller.shutdown();
            }
        });
    }

    @Override
    public void onConnectionStateChanged(ShimmerController.ConnectionStatus status, String message) {
        SwingUtilities.invokeLater(() -> {
            lastConnectionStatus = status;
            lastConnectionMessage = message;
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
        sidebarPacketsValue.setText(Long.toString(snapshot.packetCount()));
        sampleRateValue.setText(formatValue(snapshot.sampleRateHz(), "Hz"));
        sidebarSampleRateValue.setText(formatValue(snapshot.sampleRateHz(), "Hz"));
        accelXValue.setText(formatValue(snapshot.accelX(), "m/s²"));
        accelYValue.setText(formatValue(snapshot.accelY(), "m/s²"));
        accelZValue.setText(formatValue(snapshot.accelZ(), "m/s²"));
        accelMagnitudeValue.setText(formatValue(snapshot.accelMagnitude(), "m/s²"));
        gyroXValue.setText(formatValue(snapshot.gyroX(), "deg/s"));
        gyroYValue.setText(formatValue(snapshot.gyroY(), "deg/s"));
        gyroZValue.setText(formatValue(snapshot.gyroZ(), "deg/s"));
        gyroMagnitudeValue.setText(formatValue(snapshot.gyroMagnitude(), "deg/s"));
        batteryValue.setText(formatValue(snapshot.batteryPercent(), "%"));
        sidebarBatteryValue.setText(formatValue(snapshot.batteryPercent(), "%"));

        Double reception = snapshot.packetReceptionRateCurrent() != null
                ? snapshot.packetReceptionRateCurrent()
                : snapshot.packetReceptionRateTrial();
        packetReceptionValue.setText(formatValue(reception, "%"));
        sidebarPacketReceptionValue.setText(formatValue(reception, "%"));
        timestampValue.setText(formatValue(snapshot.sensorTimestampMs(), "ms"));

        displaySnapshots.add(snapshot);
        while (displaySnapshots.size() > MAX_DISPLAY_SNAPSHOTS) {
            displaySnapshots.remove(0);
        }

        if (!chartsPaused) {
            rebuildChartsFromDisplaySnapshots();
        }
        refreshWarnings(snapshot);
        exportCsvButton.setEnabled(true);
    }

    private void rebuildChartsFromDisplaySnapshots() {
        timeData.clear();
        chartSeriesData.forEach(List::clear);

        List<SensorSnapshot> visibleSnapshots = visibleSnapshots();
        if (visibleSnapshots.isEmpty()) {
            seedCharts();
            return;
        }

        for (SensorSnapshot snapshot : visibleSnapshots) {
            timeData.add(snapshot.timeSeconds());
            for (int i = 0; i < chartSelectors.size(); i++) {
                chartSeriesData.get(i).add(valueOrNaN(snapshot.channelValue(selectedChannel(chartSelectors.get(i)))));
            }
        }

        refreshChartSeries();
    }

    private void refreshChartSeries() {
        chartA.updateXYSeries(SERIES_KEYS[0], timeData, chartSeriesData.get(0), null);
        chartA.updateXYSeries(SERIES_KEYS[1], timeData, chartSeriesData.get(1), null);
        chartA.updateXYSeries(SERIES_KEYS[2], timeData, chartSeriesData.get(2), null);
        chartB.updateXYSeries(SERIES_KEYS[0], timeData, chartSeriesData.get(3), null);
        chartB.updateXYSeries(SERIES_KEYS[1], timeData, chartSeriesData.get(4), null);
        chartB.updateXYSeries(SERIES_KEYS[2], timeData, chartSeriesData.get(5), null);
        updateChartLegend(chartA, 0);
        updateChartLegend(chartB, 3);
        applyChartPresentation(chartA, "Chart A", 0, chartAAutoRangeCheck, chartAMinSpinner, chartAMaxSpinner);
        applyChartPresentation(chartB, "Chart B", 3, chartBAutoRangeCheck, chartBMinSpinner, chartBMaxSpinner);
        repaintAllChartPanels();
    }

    private void updateChartLegend(XYChart chart, int seriesOffset) {
        for (int localIndex = 0; localIndex < SERIES_KEYS.length; localIndex++) {
            XYSeries series = chart.getSeriesMap().get(SERIES_KEYS[localIndex]);
            if (series == null) {
                continue;
            }

            String channel = selectedChannel(chartSelectors.get(seriesOffset + localIndex));
            boolean active = channel != null;
            series.setEnabled(active);
            series.setShowInLegend(active);
            series.setLabel(active ? ChartChannelMetadata.legendLabel(channel) : "");
        }
    }

    private List<SensorSnapshot> visibleSnapshots() {
        if (displaySnapshots.isEmpty()) {
            return List.of();
        }

        ChartTimeWindow selectedWindow = (ChartTimeWindow) timeWindowCombo.getSelectedItem();
        if (selectedWindow == null || selectedWindow.isFullSession()) {
            return List.copyOf(displaySnapshots);
        }

        double latestTime = displaySnapshots.get(displaySnapshots.size() - 1).timeSeconds();
        double cutoff = Math.max(0.0, latestTime - selectedWindow.windowSeconds());
        List<SensorSnapshot> visible = new ArrayList<>();
        for (SensorSnapshot snapshot : displaySnapshots) {
            if (snapshot.timeSeconds() >= cutoff) {
                visible.add(snapshot);
            }
        }
        return visible.isEmpty() ? List.of(displaySnapshots.get(displaySnapshots.size() - 1)) : visible;
    }

    private void applyChartPresentation(XYChart chart, String baseTitle, int seriesOffset, JCheckBox autoRangeCheck, JSpinner minSpinner, JSpinner maxSpinner) {
        chart.setTitle(buildChartTitle(baseTitle, seriesOffset));
        chart.setYAxisTitle(buildYAxisTitle(seriesOffset));
        applyXAxisRange(chart);

        double[] yRange = autoRangeCheck.isSelected()
                ? calculateAutoYRange(seriesOffset)
                : normalizedManualYRange(minSpinner, maxSpinner);
        chart.getStyler().setYAxisMin(yRange[0]);
        chart.getStyler().setYAxisMax(yRange[1]);
    }

    private void applyXAxisRange(XYChart chart) {
        if (timeData.isEmpty()) {
            chart.getStyler().setXAxisMin(0.0);
            chart.getStyler().setXAxisMax(1.0);
            return;
        }

        double min = timeData.get(0);
        double max = timeData.get(timeData.size() - 1);
        if (max <= min) {
            max = min + 1.0;
        }
        chart.getStyler().setXAxisMin(min);
        chart.getStyler().setXAxisMax(max);
    }

    private double[] calculateAutoYRange(int seriesOffset) {
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;

        for (int i = seriesOffset; i < seriesOffset + 3; i++) {
            for (double value : chartSeriesData.get(i)) {
                if (Double.isFinite(value)) {
                    min = Math.min(min, value);
                    max = Math.max(max, value);
                }
            }
        }

        if (!Double.isFinite(min) || !Double.isFinite(max)) {
            return new double[]{-1.0, 1.0};
        }
        if (min == max) {
            double padding = Math.max(1.0, Math.abs(min) * 0.15);
            return new double[]{min - padding, max + padding};
        }

        double padding = Math.max(0.1, (max - min) * 0.12);
        return new double[]{min - padding, max + padding};
    }

    private double[] normalizedManualYRange(JSpinner minSpinner, JSpinner maxSpinner) {
        double min = ((Number) minSpinner.getValue()).doubleValue();
        double max = ((Number) maxSpinner.getValue()).doubleValue();
        if (min >= max) {
            max = min + 1.0;
            maxSpinner.setValue(max);
        }
        return new double[]{min, max};
    }

    private String buildChartTitle(String baseTitle, int seriesOffset) {
        List<String> selectedNames = new ArrayList<>();
        for (int i = seriesOffset; i < seriesOffset + 3; i++) {
            String channel = selectedChannel(chartSelectors.get(i));
            if (channel != null) {
                selectedNames.add(ChartChannelMetadata.legendLabel(channel));
            }
        }
        return selectedNames.isEmpty()
                ? baseTitle + " — no channels selected"
                : baseTitle + " — " + String.join(" | ", selectedNames);
    }

    private String buildYAxisTitle(int seriesOffset) {
        List<String> channels = new ArrayList<>();
        for (int i = seriesOffset; i < seriesOffset + SERIES_KEYS.length; i++) {
            String channel = selectedChannel(chartSelectors.get(i));
            if (channel != null) {
                channels.add(channel);
            }
        }
        return ChartChannelMetadata.axisTitle(channels);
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
        sidebarPacketsValue.setText("0");
        sampleRateValue.setText("—");
        sidebarSampleRateValue.setText("—");
        accelXValue.setText("—");
        accelYValue.setText("—");
        accelZValue.setText("—");
        accelMagnitudeValue.setText("—");
        gyroXValue.setText("—");
        gyroYValue.setText("—");
        gyroZValue.setText("—");
        gyroMagnitudeValue.setText("—");
        batteryValue.setText("—");
        sidebarBatteryValue.setText("—");
        packetReceptionValue.setText("—");
        sidebarPacketReceptionValue.setText("—");
        timestampValue.setText("—");
        channelsModel.clear();
        displaySnapshots.clear();
        exportCsvButton.setEnabled(false);

        timeData.clear();
        chartSeriesData.forEach(List::clear);
        updateChannelSelectors(Set.of());
        seedCharts();
        chartsPaused = false;
        pauseChartsToggle.setSelected(false);
        pauseChartsToggle.setText("Pause charts");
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
        samplingRateCombo.setEnabled(status != ShimmerController.ConnectionStatus.CONNECTING
                && status != ShimmerController.ConnectionStatus.STREAMING);
    }

    private String formatSamplingRate(double rate) {
        return rate == Math.rint(rate) ? Long.toString((long) rate) : Double.toString(rate);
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
            DERIVED_CHART_CHANNELS.forEach(selector::addItem);
            sortedChannels.forEach(selector::addItem);

            String targetSelection = previousSelections.get(i);
            if (!isAvailableChartChannel(channels, targetSelection)) {
                targetSelection = defaultChannelForIndex(channels, i);
            }
            selector.setSelectedItem(targetSelection == null ? NONE_CHANNEL : targetSelection);
        }
        updatingChannelSelectors = false;
        rebuildChartsFromDisplaySnapshots();
    }

    private boolean isAvailableChartChannel(Set<String> channels, String targetSelection) {
        return targetSelection != null && (DERIVED_CHART_CHANNELS.contains(targetSelection) || channels.contains(targetSelection));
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

    private void applySelectedPreset() {
        ChartPreset preset = (ChartPreset) chartPresetCombo.getSelectedItem();
        if (preset == null) {
            return;
        }

        switch (preset) {
            case SHIMMER_DEFAULT -> applyDefaultMotionPreset();
            case MAGNITUDES -> applyPresetSelections(
                    SensorSnapshot.DERIVED_ACCEL_MAGNITUDE,
                    defaultChannelForIndex(currentChannels(), 0),
                    defaultChannelForIndex(currentChannels(), 1),
                    SensorSnapshot.DERIVED_GYRO_MAGNITUDE,
                    defaultChannelForIndex(currentChannels(), 3),
                    defaultChannelForIndex(currentChannels(), 4));
            case QUALITY -> applyPresetSelections(
                    SensorSnapshot.DERIVED_PACKET_RECEPTION,
                    SensorSnapshot.DERIVED_SAMPLE_RATE,
                    SensorSnapshot.DERIVED_BATTERY_PERCENT,
                    NONE_CHANNEL,
                    NONE_CHANNEL,
                    NONE_CHANNEL);
            case CLEAR -> applyPresetSelections(
                    NONE_CHANNEL,
                    NONE_CHANNEL,
                    NONE_CHANNEL,
                    NONE_CHANNEL,
                    NONE_CHANNEL,
                    NONE_CHANNEL);
        }
    }

    private void applyDefaultMotionPreset() {
        Set<String> channels = currentChannels();
        applyPresetSelections(
                defaultChannelForIndex(channels, 0),
                defaultChannelForIndex(channels, 1),
                defaultChannelForIndex(channels, 2),
                defaultChannelForIndex(channels, 3),
                defaultChannelForIndex(channels, 4),
                defaultChannelForIndex(channels, 5));
    }

    private void applyPresetSelections(String... selections) {
        updatingChannelSelectors = true;
        for (int i = 0; i < chartSelectors.size() && i < selections.length; i++) {
            String selection = selections[i];
            chartSelectors.get(i).setSelectedItem(selection == null ? NONE_CHANNEL : selection);
        }
        updatingChannelSelectors = false;
        rebuildChartsFromDisplaySnapshots();
    }

    private Set<String> currentChannels() {
        Set<String> channels = new TreeSet<>();
        for (int i = 0; i < channelsModel.size(); i++) {
            channels.add(channelsModel.get(i));
        }
        return channels;
    }

    private void toggleChartPause() {
        chartsPaused = pauseChartsToggle.isSelected();
        pauseChartsToggle.setText(chartsPaused ? "Resume charts" : "Pause charts");
        if (!chartsPaused) {
            rebuildChartsFromDisplaySnapshots();
        }
    }

    private void resetChartView() {
        timeWindowCombo.setSelectedItem(ChartTimeWindow.LAST_15_SECONDS);
        chartAAutoRangeCheck.setSelected(true);
        chartBAutoRangeCheck.setSelected(true);
        updateRangeControlsEnabledState();
        if (chartsPaused) {
            chartsPaused = false;
            pauseChartsToggle.setSelected(false);
            pauseChartsToggle.setText("Pause charts");
        }
        rebuildChartsFromDisplaySnapshots();
    }

    private void registerRangeListeners(JCheckBox autoRangeCheck, JSpinner minSpinner, JSpinner maxSpinner) {
        autoRangeCheck.addActionListener(e -> {
            updateRangeControlsEnabledState();
            refreshChartSeries();
        });

        ChangeListener listener = e -> refreshChartSeries();
        minSpinner.addChangeListener(listener);
        maxSpinner.addChangeListener(listener);
    }

    private void updateRangeControlsEnabledState() {
        chartAMinSpinner.setEnabled(!chartAAutoRangeCheck.isSelected());
        chartAMaxSpinner.setEnabled(!chartAAutoRangeCheck.isSelected());
        chartBMinSpinner.setEnabled(!chartBAutoRangeCheck.isSelected());
        chartBMaxSpinner.setEnabled(!chartBAutoRangeCheck.isSelected());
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

    private void openMeasurementWindow() {
        if (measurementWindow == null || !measurementWindow.isDisplayable()) {
            measurementWindow = new MeasurementWindow(controller, () -> measurementWindow = null);
        }
        measurementWindow.setVisible(true);
        measurementWindow.toFront();
        measurementWindow.requestFocus();
    }


    private void appendLog(String message) {
        logArea.append("[" + LocalTime.now().format(TIME_FORMATTER) + "] " + message + System.lineSeparator());
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private XYChart createChart(String title) {
        XYChart chart = new XYChartBuilder()
                .width(640)
                .height(320)
                .title(title)
                .xAxisTitle("Time [s]")
                .yAxisTitle("Sensor value")
                .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.InsideNE);
        chart.getStyler().setMarkerSize(2);
        chart.getStyler().setPlotGridLinesVisible(true);
        chart.getStyler().setChartBackgroundColor(Color.WHITE);
        chart.getStyler().setXAxisMin(0.0);
        chart.getStyler().setXAxisMax(15.0);
        chart.getStyler().setYAxisMin(-1.0);
        chart.getStyler().setYAxisMax(1.0);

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

    private enum ChartTimeWindow {
        LAST_5_SECONDS("Last 5 s", 5.0),
        LAST_15_SECONDS("Last 15 s", 15.0),
        LAST_30_SECONDS("Last 30 s", 30.0),
        LAST_60_SECONDS("Last 60 s", 60.0),
        FULL_SESSION("Full session", null);

        private final String label;
        private final Double windowSeconds;

        ChartTimeWindow(String label, Double windowSeconds) {
            this.label = label;
            this.windowSeconds = windowSeconds;
        }

        private boolean isFullSession() {
            return windowSeconds == null;
        }

        private double windowSeconds() {
            return windowSeconds == null ? 0.0 : windowSeconds;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private enum ChartPreset {
        SHIMMER_DEFAULT("Shimmer default"),
        MAGNITUDES("Magnitudes"),
        QUALITY("Signal quality"),
        CLEAR("Clear charts");

        private final String label;

        ChartPreset(String label) {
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
