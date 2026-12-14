package org.example;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.DoubleConsumer;

/** Swing workflow for timed patient measurements and saving condition-specific CSV files. */
public final class MeasurementWindow extends JFrame {

    private static final int MAX_DURATION_SECONDS = 3600;

    private final ShimmerController controller;
    private final Runnable onClose;
    private final ShimmerController.PacketListener packetListener = this::onPacket;
    private final ShimmerController.ConnectionListener connectionListener = this::onConnectionStatus;
    private final MeasurementCapture capture = new MeasurementCapture();
    private final Timer refreshTimer = new Timer(100, event -> refreshCaptureStatus());

    private final JTextField rootFolderField = new JTextField(
            Path.of(System.getProperty("user.home"), "OneDrive", "Desktop", "Parkinson").toString(), 30);
    private final JTextField patientFolderField = new JTextField(20);
    private final JComboBox<String> existingPatientsCombo = new JComboBox<>();
    private final JButton refreshPatientsButton = new JButton("Refresh list");
    private final JButton createPatientFolderButton = new JButton("Create / select patient");
    private final JButton refreshMeasurementFilesButton = new JButton("Refresh measurements");
    private final JButton openPatientFolderButton = new JButton("Open patient folder");
    private final JComboBox<String> samplingRateCombo = new JComboBox<>(new String[]{"10.24", "51.2", "128", "256", "512", "1024"});
    private final DoubleConsumer samplingRateListener = rate -> SwingUtilities.invokeLater(
            () -> samplingRateCombo.setSelectedItem(formatSamplingRate(rate)));
    private final JComboBox<MeasurementCondition> conditionCombo = new JComboBox<>(MeasurementCondition.values());
    private final JSpinner durationSpinner = new JSpinner(new SpinnerNumberModel(60, 1, MAX_DURATION_SECONDS, 1));
    private final JSpinner trialNumberSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
    private final JTextField fileNameField = new JTextField(24);
    private final JLabel filePreviewLabel = new JLabel("Will save as: —");
    private final JButton chooseRootButton = new JButton("Browse…");
    private final JButton startStreamButton = new JButton("Start sensor stream");
    private final JButton stopStreamButton = new JButton("Stop sensor stream");
    private final JButton startMeasurementButton = new JButton("Start measurement");
    private final JButton stopMeasurementButton = new JButton("Stop & save now");
    private final JButton retrySaveButton = new JButton("Retry CSV save");
    private final JLabel connectionStatusLabel = new JLabel("Disconnected");
    private final JLabel measurementStatusLabel = new JLabel("Ready when sensor is streaming.");
    private final JLabel elapsedLabel = new JLabel("Elapsed: 0 s");
    private final JLabel samplesLabel = new JLabel("Samples: 0");
    private final JLabel lastSavedLabel = new JLabel("No measurement saved in this window yet.");
    private final JTextArea patientFilesArea = new JTextArea(4, 50);
    private final JLabel patientFolderPathLabel = new JLabel("Patient folder: —");
    private final JProgressBar progressBar = new JProgressBar(0, 1000);
    private final JTextArea instructionsArea = new JTextArea(
            "Attach the sensor securely over the lower back at L3. Select the surface and eye condition, then record each condition as a separate measurement.");

    private volatile boolean updatingPatientList;
    private volatile boolean completingMeasurement;
    private Path lastSavedPath;
    private List<SensorSnapshot> pendingSnapshots = List.of();
    private String pendingCompletionMessage = "Measurement complete";

    /**
     * Creates the measurement window and subscribes it to sensor and sampling-rate updates.
     *
     * @param controller shared controller for the active Shimmer connection
     * @param onClose action to run when the window is closed; may be {@code null}
     */
    public MeasurementWindow(ShimmerController controller, Runnable onClose) {
        super("Patient Measurements");
        this.controller = Objects.requireNonNull(controller, "controller");
        this.onClose = onClose == null ? () -> { } : onClose;

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(780, 650));
        setSize(900, 760);
        setLocationRelativeTo(null);

        samplingRateCombo.setSelectedItem(formatSamplingRate(controller.samplingRateHz()));
        instructionsArea.setEditable(false);
        instructionsArea.setLineWrap(true);
        instructionsArea.setWrapStyleWord(true);
        instructionsArea.setRows(2);
        instructionsArea.setBackground(getBackground());
        patientFilesArea.setEditable(false);
        patientFilesArea.setLineWrap(true);
        patientFilesArea.setWrapStyleWord(true);
        patientFilesArea.setText("Select or create a patient folder to see saved measurements.");
        progressBar.setStringPainted(true);
        progressBar.setString("0%");
        conditionCombo.setSelectedItem(MeasurementCondition.FIRM_EYES_OPEN);

        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        content.add(buildConnectionControls(), BorderLayout.NORTH);
        content.add(buildMeasurementForm(), BorderLayout.CENTER);
        content.add(buildCaptureStatus(), BorderLayout.SOUTH);
        setContentPane(content);

        controller.addPacketListener(packetListener);
        controller.addConnectionListener(connectionListener);
        controller.addSamplingRateListener(samplingRateListener);
        registerListeners();
        updateConnectionButtons(controller.currentConnectionStatus());
        refreshPatientFolders();
        updateFilePreview();
        refreshTimer.start();
    }

    private JPanel buildConnectionControls() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        panel.setBorder(BorderFactory.createTitledBorder("Sensor connection"));
        panel.add(startStreamButton);
        panel.add(stopStreamButton);
        panel.add(new JLabel("Sampling rate (Hz):"));
        panel.add(samplingRateCombo);
        panel.add(new JLabel("Status:"));
        panel.add(connectionStatusLabel);
        return panel;
    }

    private JPanel buildMeasurementForm() {
        JPanel outer = new JPanel(new BorderLayout(8, 12));
        outer.add(instructionsArea, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Patient and measurement setup"));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(6, 8, 6, 8);
        constraints.anchor = GridBagConstraints.WEST;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 0;

        addRow(form, constraints, 0, "Measurements folder:", rootFolderField, chooseRootButton);
        addRow(form, constraints, 1, "Existing patient:", existingPatientsCombo, refreshPatientsButton);
        addRow(form, constraints, 2, "Patient ID / folder name:", patientFolderField, createPatientFolderButton);
        addRow(form, constraints, 3, "Measurement condition:", conditionCombo, new JLabel("Four standing conditions"));
        addRow(form, constraints, 4, "Duration (seconds):", durationSpinner, new JLabel("1–3600 seconds"));
        addRow(form, constraints, 5, "Trial number:", trialNumberSpinner, new JLabel("Included in the CSV filename"));
        addRow(form, constraints, 6, "File name:", fileNameField, new JLabel("Condition, trial number and .csv are added"));
        addRow(form, constraints, 7, "File preview:", filePreviewLabel, new JLabel(""));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        actions.add(startMeasurementButton);
        actions.add(stopMeasurementButton);
        retrySaveButton.setVisible(false);
        actions.add(retrySaveButton);
        outer.add(form, BorderLayout.CENTER);
        JPanel lower = new JPanel(new BorderLayout(4, 8));
        lower.add(actions, BorderLayout.NORTH);
        lower.add(buildPatientFilesPanel(), BorderLayout.CENTER);
        outer.add(lower, BorderLayout.SOUTH);
        return outer;
    }

    private JPanel buildPatientFilesPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createTitledBorder("Saved measurements for this patient"));
        JPanel controls = new JPanel(new BorderLayout(8, 4));
        controls.add(patientFolderPathLabel, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.add(refreshMeasurementFilesButton);
        buttons.add(openPatientFolderButton);
        controls.add(buttons, BorderLayout.EAST);
        panel.add(controls, BorderLayout.NORTH);
        panel.add(new JScrollPane(patientFilesArea), BorderLayout.CENTER);
        return panel;
    }

    private void addRow(JPanel panel, GridBagConstraints constraints, int row, String label, java.awt.Component field, java.awt.Component trailing) {
        constraints.gridy = row;
        constraints.gridx = 0;
        constraints.weightx = 0;
        panel.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        panel.add(field, constraints);
        constraints.gridx = 2;
        constraints.weightx = 0;
        panel.add(trailing, constraints);
    }

    private JPanel buildCaptureStatus() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("Current measurement"));
        JPanel details = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2));
        details.add(measurementStatusLabel);
        details.add(elapsedLabel);
        details.add(samplesLabel);
        panel.add(details, BorderLayout.NORTH);
        panel.add(progressBar, BorderLayout.CENTER);
        panel.add(lastSavedLabel, BorderLayout.SOUTH);
        return panel;
    }

    private void registerListeners() {
        chooseRootButton.addActionListener(event -> chooseRootFolder());
        refreshPatientsButton.addActionListener(event -> refreshPatientFolders());
        refreshMeasurementFilesButton.addActionListener(event -> refreshPatientFiles());
        openPatientFolderButton.addActionListener(event -> openPatientFolder());
        createPatientFolderButton.addActionListener(event -> createPatientFolder());
        existingPatientsCombo.addActionListener(event -> selectExistingPatient());
        startStreamButton.addActionListener(event -> controller.startStreaming());
        samplingRateCombo.addActionListener(event -> {
            Object selected = samplingRateCombo.getSelectedItem();
            if (selected != null) {
                controller.setSamplingRateHz(Double.parseDouble(selected.toString()));
            }
        });
        stopStreamButton.addActionListener(event -> {
            if (capture.isActive()) {
                finishMeasurement("Sensor streaming stopped; partial measurement saved");
            }
            controller.stopStreaming();
        });
        startMeasurementButton.addActionListener(event -> startMeasurement());
        stopMeasurementButton.addActionListener(event -> finishMeasurement("Measurement stopped early; partial data saved"));
        retrySaveButton.addActionListener(event -> savePendingMeasurement());

        DocumentListener previewListener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                updateFilePreview();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                updateFilePreview();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                updateFilePreview();
            }
        };
        rootFolderField.getDocument().addDocumentListener(previewListener);
        patientFolderField.getDocument().addDocumentListener(previewListener);
        fileNameField.getDocument().addDocumentListener(previewListener);
        conditionCombo.addActionListener(event -> updateFilePreview());
        trialNumberSpinner.addChangeListener(event -> updateFilePreview());

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                closeWindow();
            }
        });
    }

    private void chooseRootFolder() {
        JFileChooser chooser = new JFileChooser(rootFolderField.getText());
        chooser.setDialogTitle("Choose the main Parkinson measurements folder");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            rootFolderField.setText(chooser.getSelectedFile().toPath().toString());
            refreshPatientFolders();
        }
    }

    private void refreshPatientFolders() {
        Path root = measurementRoot();
        updatingPatientList = true;
        existingPatientsCombo.removeAllItems();
        existingPatientsCombo.addItem("Select an existing patient…");
        if (root != null && Files.isDirectory(root)) {
            try (var directories = Files.list(root)) {
                directories.filter(Files::isDirectory)
                        .map(path -> path.getFileName().toString())
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .forEach(existingPatientsCombo::addItem);
            } catch (IOException exception) {
                showError("Could not read patient folders: " + exception.getMessage());
            }
        }
        existingPatientsCombo.setSelectedIndex(0);
        updatingPatientList = false;
    }

    private void selectExistingPatient() {
        if (updatingPatientList || existingPatientsCombo.getSelectedIndex() <= 0) {
            return;
        }
        String selected = (String) existingPatientsCombo.getSelectedItem();
        if (selected == null) {
            return;
        }
        patientFolderField.setText(selected);
        fileNameField.setText(selected);
        refreshPatientFiles();
    }

    private void createPatientFolder() {
        try {
            Path folder = patientDirectory();
            Files.createDirectories(folder);
            fileNameField.setText(folder.getFileName().toString());
            refreshPatientFolders();
            existingPatientsCombo.setSelectedItem(folder.getFileName().toString());
            refreshPatientFiles();
            measurementStatusLabel.setText("Patient folder ready: " + folder.getFileName());
        } catch (Exception exception) {
            showError("Could not create patient folder: " + exception.getMessage());
        }
    }

    private void startMeasurement() {
        if (controller.currentConnectionStatus() != ShimmerController.ConnectionStatus.STREAMING) {
            showError("Start the sensor stream first. You can start it from this window.");
            return;
        }
        if (capture.isActive() || completingMeasurement) {
            return;
        }
        if (!pendingSnapshots.isEmpty()) {
            showError("Save or discard the previous measurement before starting another one.");
            return;
        }

        MeasurementCondition condition = (MeasurementCondition) conditionCombo.getSelectedItem();
        if (condition == null) {
            showError("Select a measurement condition.");
            return;
        }

        try {
            Path patientDirectory = patientDirectory();
            Files.createDirectories(patientDirectory);
            refreshPatientFiles();
            String customName = fileNameField.getText().isBlank()
                    ? patientDirectory.getFileName().toString()
                    : fileNameField.getText();
            int trialNumber = ((Number) trialNumberSpinner.getValue()).intValue();
            Path outputPath = MeasurementFileNaming.createUniqueCsvPath(patientDirectory, customName, trialNumber, condition);
            int durationSeconds = ((Number) durationSpinner.getValue()).intValue();
            capture.start(System.nanoTime(), durationSeconds);
            lastSavedPath = outputPath;
            measurementStatusLabel.setText("Recording: " + condition + " — " + durationSeconds + " seconds");
            elapsedLabel.setText("Elapsed: 0 s");
            samplesLabel.setText("Samples: 0");
            progressBar.setValue(0);
            progressBar.setString("0%");
            setSetupEnabled(false);
            startMeasurementButton.setEnabled(false);
            stopMeasurementButton.setEnabled(true);
        } catch (Exception exception) {
            showError("Could not start measurement: " + exception.getMessage());
        }
    }

    private void onPacket(SensorSnapshot snapshot) {
        if (capture.isActive()) {
            capture.accept(snapshot, System.nanoTime());
        }
    }

    private void onConnectionStatus(ShimmerController.ConnectionStatus status, String message) {
        SwingUtilities.invokeLater(() -> {
            updateConnectionButtons(status);
            if (capture.isActive() && status != ShimmerController.ConnectionStatus.STREAMING) {
                finishMeasurement("Stream ended; partial measurement saved");
            }
        });
    }

    private void updateConnectionButtons(ShimmerController.ConnectionStatus status) {
        boolean streaming = status == ShimmerController.ConnectionStatus.STREAMING;
        boolean ready = status == ShimmerController.ConnectionStatus.READY;
        connectionStatusLabel.setText(status.toString());
        startStreamButton.setEnabled(ready);
        stopStreamButton.setEnabled(streaming);
        samplingRateCombo.setEnabled(!streaming && status != ShimmerController.ConnectionStatus.CONNECTING);
        startMeasurementButton.setEnabled(streaming && !capture.isActive() && !completingMeasurement);
        stopMeasurementButton.setEnabled(capture.isActive());
        if (!streaming && !capture.isActive()) {
            measurementStatusLabel.setText(ready ? "Ready — start the sensor stream to measure." : "Connect the sensor in the main window first.");
        }
    }

    private void refreshCaptureStatus() {
        if (!capture.isActive()) {
            return;
        }
        long now = System.nanoTime();
        double elapsed = capture.elapsedSeconds(now);
        double duration = ((Number) durationSpinner.getValue()).doubleValue();
        int percent = (int) Math.min(1000, Math.round((elapsed / duration) * 1000.0));
        elapsedLabel.setText(String.format(Locale.ROOT, "Elapsed: %.1f / %.0f s", Math.min(elapsed, duration), duration));
        samplesLabel.setText("Samples: " + capture.sampleCount());
        progressBar.setValue(percent);
        progressBar.setString(String.format(Locale.ROOT, "%.0f%%", Math.min(100.0, elapsed / duration * 100.0)));
        if (capture.isExpired(now)) {
            finishMeasurement("Measurement complete");
        }
    }

    private void finishMeasurement(String message) {
        if (!capture.isActive() || completingMeasurement) {
            return;
        }
        List<SensorSnapshot> snapshots = capture.finish();
        pendingSnapshots = snapshots;
        pendingCompletionMessage = message;
        refreshTimer.stop();
        setSetupEnabled(true);
        stopMeasurementButton.setEnabled(false);
        updateConnectionButtons(controller.currentConnectionStatus());

        if (pendingSnapshots.isEmpty()) {
            measurementStatusLabel.setText("No samples captured; measurement was not saved.");
            lastSavedLabel.setText("No CSV was created.");
            refreshTimer.start();
            return;
        }
        savePendingMeasurement();
    }

    private void savePendingMeasurement() {
        if (pendingSnapshots.isEmpty() || completingMeasurement) {
            return;
        }
        completingMeasurement = true;
        try {
            CsvExporter.export(lastSavedPath, pendingSnapshots);
            measurementStatusLabel.setText(pendingCompletionMessage + " — " + pendingSnapshots.size() + " samples");
            lastSavedLabel.setText("Saved: " + lastSavedPath.toAbsolutePath());
            lastSavedLabel.setToolTipText(lastSavedPath.toAbsolutePath().toString());
            pendingSnapshots = List.of();
            retrySaveButton.setVisible(false);
            refreshPatientFiles();
        } catch (IOException exception) {
            measurementStatusLabel.setText("CSV save failed; captured data is retained for retry.");
            retrySaveButton.setVisible(true);
            showError("CSV save failed: " + exception.getMessage());
        } finally {
            completingMeasurement = false;
            refreshTimer.start();
            updateConnectionButtons(controller.currentConnectionStatus());
        }
    }

    private void setSetupEnabled(boolean enabled) {
        rootFolderField.setEnabled(enabled);
        chooseRootButton.setEnabled(enabled);
        existingPatientsCombo.setEnabled(enabled);
        refreshPatientsButton.setEnabled(enabled);
        patientFolderField.setEnabled(enabled);
        createPatientFolderButton.setEnabled(enabled);
        conditionCombo.setEnabled(enabled);
        durationSpinner.setEnabled(enabled);
        trialNumberSpinner.setEnabled(enabled);
        fileNameField.setEnabled(enabled);
    }

    private Path measurementRoot() {
        String rootText = rootFolderField.getText().trim();
        return rootText.isBlank() ? null : Path.of(rootText).toAbsolutePath().normalize();
    }

    private Path patientDirectory() throws IOException {
        Path root = measurementRoot();
        if (root == null) {
            throw new IOException("Choose a valid measurements folder.");
        }
        String folderName = patientFolderField.getText().trim();
        if (folderName.isBlank()) {
            throw new IOException("Enter a patient ID or select an existing patient folder.");
        }
        String safeName = MeasurementFileNaming.sanitizeFilePart(folderName);
        Path folder = root.resolve(safeName).normalize();
        if (!folder.startsWith(root)) {
            throw new IOException("Patient folder must be inside the selected measurements folder.");
        }
        return folder;
    }

    private void closeWindow() {
        if (capture.isActive()) {
            int choice = JOptionPane.showConfirmDialog(this,
                    "A measurement is in progress. Stop and save the captured data before closing?",
                    "Measurement in progress",
                    JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
                return;
            }
            if (choice == JOptionPane.YES_OPTION) {
                finishMeasurement("Measurement stopped early; partial data saved");
            } else {
                capture.finish();
            }
        }
        if (!pendingSnapshots.isEmpty()) {
            int choice = JOptionPane.showConfirmDialog(this,
                    "The measurement has not been saved. Retry saving before closing?",
                    "Unsaved measurement",
                    JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
                return;
            }
            if (choice == JOptionPane.YES_OPTION) {
                savePendingMeasurement();
                if (!pendingSnapshots.isEmpty()) {
                    return;
                }
            } else {
                pendingSnapshots = List.of();
            }
        }
        refreshTimer.stop();
        controller.removePacketListener(packetListener);
        controller.removeConnectionListener(connectionListener);
        controller.removeSamplingRateListener(samplingRateListener);
        dispose();
        onClose.run();
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Measurement setup", JOptionPane.ERROR_MESSAGE);
    }

    private void updateFilePreview() {
        try {
            Path directory = patientDirectory();
            String baseName = fileNameField.getText().isBlank()
                    ? directory.getFileName().toString()
                    : fileNameField.getText();
            MeasurementCondition condition = (MeasurementCondition) conditionCombo.getSelectedItem();
            if (condition == null) {
                filePreviewLabel.setText("Will save as: —");
                return;
            }
            Path preview = MeasurementFileNaming.previewCsvPath(directory, baseName,
                    ((Number) trialNumberSpinner.getValue()).intValue(), condition);
            String display = "Will save as: " + preview.toAbsolutePath();
            filePreviewLabel.setText(display);
            filePreviewLabel.setToolTipText(display);
        } catch (Exception exception) {
            filePreviewLabel.setText("Will save as: enter a valid patient folder name");
            filePreviewLabel.setToolTipText(exception.getMessage());
        }
    }

    private String formatSamplingRate(double rate) {
        return rate == Math.rint(rate) ? Long.toString((long) rate) : Double.toString(rate);
    }

    private void refreshPatientFiles() {
        try {
            Path directory = patientDirectory();
            patientFolderPathLabel.setText("Patient folder: " + directory.toAbsolutePath());
            patientFolderPathLabel.setToolTipText(directory.toAbsolutePath().toString());
            if (!Files.isDirectory(directory)) {
                patientFilesArea.setText("No saved measurements yet.");
                return;
            }
            try (var files = Files.list(directory)) {
                List<String> names = files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv"))
                        .map(path -> path.getFileName().toString())
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
                patientFilesArea.setText(names.isEmpty() ? "No saved measurements yet." : String.join("\n", names));
                patientFilesArea.setCaretPosition(0);
            }
        } catch (Exception exception) {
            patientFolderPathLabel.setText("Patient folder: —");
            patientFilesArea.setText("Could not list patient measurements: " + exception.getMessage());
        }
    }

    private void openPatientFolder() {
        try {
            Path directory = patientDirectory();
            if (!Files.isDirectory(directory)) {
                showError("Create or select the patient folder before opening it.");
                return;
            }
            if (!Desktop.isDesktopSupported()) {
                showError("Opening folders is not supported on this computer.");
                return;
            }
            Desktop.getDesktop().open(directory.toFile());
        } catch (IOException | UnsupportedOperationException exception) {
            showError("Could not open the patient folder: " + exception.getMessage());
        }
    }
}




