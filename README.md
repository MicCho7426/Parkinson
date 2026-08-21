# Shimmer Monitor Desktop

A lightweight desktop application for working with `Shimmer3` over Bluetooth SPP / COM port on Windows. The project has been upgraded from a one-off console test into a small desktop monitor with:

- a connection panel with automatic COM port detection,
- a dedicated **Test connection** action that does not start streaming,
- live status updates for initialization and streaming,
- configurable charts where you can choose which detected channels are displayed,
- threshold-based alerts for key metrics,
- a detected channel list from `ObjectCluster`,
- a session log,
- CSV export of recorded session data,
- a short Bluetooth connection guide.

## Requirements

- Java 17
- Windows with a properly paired `Shimmer3`
- a COM port created by Bluetooth SPP
- a GitHub PAT with `read:packages` permission if the Shimmer libraries are not already present in the Gradle cache

## GitHub Packages authentication

The easiest option is to configure one of the following:

### Option A — environment variables

```powershell
$env:GITHUB_ACTOR="your_github_login"
$env:GITHUB_TOKEN="your_read_packages_pat"
```

### Option B — `~/.gradle/gradle.properties`

```properties
gpr.user=your_github_login
gpr.key=your_read_packages_pat
```

## Run the application

```powershell
Set-Location "C:\Users\miszk\IdeaProjects\ShimmerTest"
$env:GITHUB_ACTOR = [System.Environment]::GetEnvironmentVariable("GITHUB_ACTOR", "User")
$env:GITHUB_TOKEN = [System.Environment]::GetEnvironmentVariable("GITHUB_TOKEN", "User")
.\gradlew.bat run
```

## Run tests

```powershell
Set-Location "C:\Users\miszk\IdeaProjects\ShimmerTest"
$env:GITHUB_ACTOR = [System.Environment]::GetEnvironmentVariable("GITHUB_ACTOR", "User")
$env:GITHUB_TOKEN = [System.Environment]::GetEnvironmentVariable("GITHUB_TOKEN", "User")
.\gradlew.bat test
```

## Main desktop features

### Automatic COM port detection

The app can query Windows for available COM ports and populate the port selector automatically. You can still type the port manually if the device is not detected.

### Test connection (without streaming)

The **Test connection** button opens the COM port, waits for `FULLY_INITIALIZED`, reports the result, and disconnects without starting the data stream.

### Configurable charts

Each chart has three configurable lines. Once channels are discovered, you can choose which channel is shown on each line.

### CSV export

The app stores the current session in memory while receiving data packets. Use **Export CSV** to save the recorded session to disk, including:

- generic session columns such as time, packet count, sample rate, battery and packet reception,
- detected channel names,
- dynamically exported channel values present in the session.

## Recommended Bluetooth connection procedure for Shimmer3

1. Pair `Shimmer3` once in Windows Bluetooth settings.
2. Check the COM port number in Device Manager.
3. If Windows created two COM ports, the outgoing (`Outgoing`) SPP port is usually the correct one.
4. Launch the app and click **Connect**.
5. Wait for full initialization — opening the COM port alone is not enough.
6. Only start streaming after the ready state is reached.
7. When the session is finished, click **Stop streaming** first and **Disconnect** afterwards.
8. You should not need to remove and pair the device again before every run — repeated re-pairing is usually a workaround for a stale COM port or a previous session that left the device in streaming mode.

## What to do if re-pairing still seems necessary

Usually one of these issues is behind it:

- another application still owns the COM port,
- Shimmer stayed in streaming mode after the previous session,
- Windows lost the virtual SPP port,
- the wrong COM port is being used,
- the device did not finish initialization cleanly.

Recommended order of actions:

1. Close every application that may still be using Shimmer.
2. Power-cycle the device.
3. Check whether the COM port still exists in Device Manager.
4. Try connecting again without removing the pairing.
5. Re-pair only if the COM port has disappeared or Windows keeps a broken Bluetooth binding.

## Project structure

- `Main` — Swing launcher
- `ShimmerDesktopApp` — application UI
- `ShimmerController` — Shimmer lifecycle and callback handling
- `SensorSnapshot` — current sample model plus all discovered channel values
- `ThresholdConfig` — thresholds and alert logic
- `PortDetector` — COM port detection on Windows
- `CsvExporter` — CSV export for recorded session data

## Practical notes

- The app waits for `NOTIFICATION_SHIMMER_FULLY_INITIALIZED` before treating the device as ready.
- Channel names are detected dynamically because they may vary across firmware and configuration profiles.
- Charts are refreshed at a limited rate to keep the UI responsive.
- CSV export uses the full recorded session buffer, while the charts display a throttled live view.
