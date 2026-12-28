# WaitMonitor — Database Time Monitor

## Project overview

WaitMonitor is a Java Swing application for monitoring Oracle Database wait events and CPU time across multiple databases. Each database has a chart and a table of its largest sampled events. It helps users see where database time is being spent during a monitoring session.

This summary describes the checked-in source and build configuration. It does not establish that a particular Java or Oracle Database version has been tested successfully.

## Monitoring and display

- Each configured database has its own `AnalysisThread` for connection management and polling, owned by a `DatabaseMonitor` with its own worker group, so databases can be added and removed while the rest keep running.
- Queries read non-idle events from `V$SYSTEM_EVENT`, CPU time from `V$SYS_TIME_MODEL`, and CPU information from `V$OSSTAT` or `V$PARAMETER`, depending on platform.
- Successive cumulative samples are used to calculate interval changes, normalized by actual elapsed monotonic time. Raw cumulative values are subtracted before time rates are rounded. Table wait counts are interval counts, so single waits remain visible at longer refresh intervals.
- The event table contains up to nine currently active wait events plus a synthetic CPU Time entry when CPU time is nonzero. Wait events with both zero wait count and zero time are omitted before selecting the top nine; count-only activity is retained. An idle interval leaves the table empty, even when events were active previously. Chart and CSV class values are unaffected. Its percentages use the sum of those displayed entries, rather than all database time.
- The area chart displays CPU time and eleven wait classes, with a CPU-core reference line. It is drawn by `WaitHistoryChart`.
- Charts keep the last 120 samples. This is a rolling display, not a persistent historical database.
- Oracle version branches use foreground-specific counters on version 11 and later when Foreground Only is selected. The version 10-and-earlier branch uses combined counters regardless of that preference. These branches do not constitute a tested compatibility guarantee.

A complete poll now reads event counters and CPU counters once, derives class
aggregates from those same events, and atomically publishes a `SampleSnapshot`.
Snapshots retain their sequence, completion timestamp and CPU count; defensive
copies prevent readers from mutating published data. Failed queries leave the
previous snapshot intact. The first reading, a decreased counter, a reconnect or
a monitoring-mode change establishes a baseline with zero rates. Zero totals
produce zero percentages. Combined mode includes background CPU time. CSV
records retain long-valued rates; chart inputs saturate at the integer limit.

## Controls and preferences

The header holds Preferences, the white/black switch, Small window and Record. The list on the left selects all databases or one; Add, Edit and Remove change `databases.xml` through `DatabaseStore` as well as the display. Legends beside the charts show the wait classes in use.

Preferences allow a refresh interval of 1–10 seconds, automatic Y-axis rescaling, and selection of foreground-only or combined foreground/background events. The main window starts with a two-second interval, automatic rescaling enabled, and foreground-only monitoring. These are held in memory and not saved between runs. The appearance (white, black or match the system) is saved in `~/.waitmonitor/preferences.properties`.

Record writes sampled CPU and wait-class values to a timestamped `waits*.csv` file in the working directory. Pressing Record again stops recording and closes the file. Each recording has one header, followed by at most one row per monitor per completed reading. Disconnected monitors and already-recorded snapshots are skipped; timestamps identify measurement completion rather than recording-loop time. Gaps in a recording therefore indicate unavailable readings. Every row starts with the monitor's `DisplayName` and timestamp, then twelve metric values. Names containing commas, quotes or line breaks are CSV-escaped. There is no connection-string preamble or trailing comma.

```csv
Name,Time,CPU Time,Scheduler,User I/O,System I/O,Concurrency,Application,Commit,Configuration,Administrative,Network,Queuing,Other
Production DB,20:15:18,18,0,16,0,0,0,2,0,0,1,0,0
Reporting DB,20:15:18,17,0,16,0,0,0,2,0,0,0,0,0
```

Existing recordings retain their original format; newly started recordings use this layout.

## Background lifecycle

Constructing a monitor, chart panel or main frame does not start background work.
`WaitMonitorMain` explicitly calls `startMonitoring()` after frame initialization.
Each `DatabaseMonitor` has a `WorkerGroup` for its polling, and the frame has one for
recording. A group owns a fixed set of named executor tasks. It stops all tasks before waiting, and shares one five-second
shutdown deadline across the group. Disposing the main frame starts cleanup off
the Swing event thread and disposes auxiliary windows. A JVM shutdown hook also
requests the same cleanup; forced process termination cannot run that hook.

Workers respect interruption during polling delays and retries, and close their
connections on exit. A connection returned after cancellation is closed before
use. Workers are daemon threads so a driver ignoring cancellation cannot hold the
process open indefinitely. Monitor connections now set a 10-second socket-connect timeout, 15-second
login/session-negotiation timeouts and a 20-second socket-read timeout. Application
polling statements request a 10-second query timeout. These are driver-level
limits, not a guaranteed total wall-clock deadline across DNS, multiple addresses,
wallet processing and cancellation; connection-descriptor settings may override
driver properties. Interruption alone cannot guarantee cancellation.

A database that can't be reached gets three tries, five seconds apart
(`RetryPolicy`), and then waits until the user asks for another go with **Try
again**, or `t` in the terminal. A working connection that drops gets three tries
to reconnect. Known authentication, privilege, SQL syntax and malformed
connection-name failures, and anything that isn't a database error, stop at once.
The ASH worker follows the same rules with its own connection. Baselines are cleared on reconnection so counters
from different sessions are not subtracted. The last published values remain
available while the monitor is unavailable.

Recording writes, stopping and closing share one session owner. Shutdown flushes
and closes the recording when its worker exits. Detected write failures stop that
recording and are logged, with a concise error dialog and Record-button reset.
`RecordingWorker` owns file creation, writing and closing; the Swing thread only
submits bounded start/stop commands and handles confirmations. Pending operations
disable the Record button until acknowledged. Filenames use the familiar timestamp
prefix plus an atomically created unique suffix, so rapid restarts cannot truncate
an earlier recording. A failed start removes its new incomplete file. Completed
rows are preserved when a later write fails. CSV formatting is unchanged and is
handled by `RecordingCsv`.

## Source structure

All application classes are under `src/com/dom/waitmonitor/`.

| Component | Responsibility |
| --- | --- |
| `WaitMonitorMain` | Entry point, command-line parsing and startup |
| `WaitMonitorFrame` | Main window, full size or small; adding and removing databases; recording |
| `DatabaseMonitor` | One database: its workers, latest sample and chart history |
| `DatabaseStore` | Adds, replaces and removes databases in the configuration file |
| `DatabaseDialog` | Adding or editing a database, with a connection test |
| `DatabaseStrip`, `DatabasePage` | One database among the others, and on its own |
| `WaitMonitorFactory` | Schema-validated XML loading, saving and password conversion |
| `WaitHistoryChart`, `WaitEventsTable` | Chart of active sessions by wait class, and the busiest wait events |
| `Theme`, `Ui` | The white and black looks, and the shared controls |
| `AppSettings` | The remembered appearance |
| `Preference`, `PreferenceListener`, `PreferencesFrame` | In-memory settings, change notifications and settings dialog |
| `dbmonitor/AnalysisThread` | Runnable task for connections, polling, deltas and event aggregation |
| `dbmonitor/MonitorConnections`, `dbmonitor/RetryPolicy` | Connection-local deadlines and controlled recovery |
| `concurrent/WorkerGroup` | Explicit task startup, cancellation and bounded shutdown |
| `RecordingSession` | Serialized recording writes and checked close/flush failures |
| `RecordingWorker` | Background file ownership, unique filenames and queued recording commands |
| `RecordingCsv` | One CSV header and escaped, named, timestamped sample rows |
| `dbmonitor/WaitEvent`, `dbmonitor/WaitEventComparator` | Event data and ranking |
| `dbmonitor/WaitEventsTestHarness` | Standalone monitoring test harness |
| `jaxb/` | Generated XML-binding classes, including `WaitMonitor`, `MonitoredDatabase` and `ObjectFactory` |

## Configuration

### Command-line options

```text
-c <filename>          XML configuration file (default: databases.xml)
-u <username>          Database username with access to the queried V$ views
-p <password>          Database password
-cs <connect string>   Oracle Net connection string, e.g. //server/service
-d <display name>      Label for the monitored database
-cf <credentials file> Oracle Cloud credentials location
--small [corner]      Start as a small window: top-left, top-right, bottom-left or bottom-right (default)
-debug                Include diagnostic error details and exception stack traces
-h, --help            Display help
```

Supplying any of `-u`, `-p`, `-cs` or `-cf` selects a single database built from command-line arguments instead of loading the XML file. Supply the username, password and connect string together for a direct connection. Use `-d` to choose the monitor name; if omitted in this mode, the connection string is used as its name. A supplied blank name is rejected. `-d` alone does not select this mode.

### XML configuration

The schema is `resources/schema/WaitMonitor.xsd`. The root uses the namespace `http://www.dominicgiles.com/waitmonitor`; `Title` is an attribute. The schema allows a file with no `MonitoredDatabase`, which is what removing the last one leaves. The desktop also starts empty when the default file is missing; a file named with `-c` must exist, and terminal mode needs at least one database.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<WaitMonitor xmlns="http://www.dominicgiles.com/waitmonitor"
             Title="Database Time Monitor">
    <MonitoredDatabase>
        <Username>monitor_user</Username>
        <Password>replace_with_database_password</Password>
        <ConnectString>//server/servicename</ConnectString>
        <DisplayName>Production DB</DisplayName>
    </MonitoredDatabase>
</WaitMonitor>
```

Replace the example credentials before connecting. Each database requires `Username`, `Password`, `ConnectString` and `DisplayName`. The schema rejects missing, empty or whitespace-only display names. `DisplayNameType` derives from `xsd:token`, so XML whitespace is collapsed before checking its minimum length of one character. Optional elements are `Position`, `Comment` and `CredentialsLocation`. The schema accepts these optional fields; that alone does not imply each affects the UI.

On loading a valid file, literal plaintext passwords are converted to `enc(...)` values and the configuration file is rewritten. The file must therefore be writable when conversion is needed. Loading rejects
missing files, incomplete database entries and malformed encrypted passwords
before starting workers or rewriting configuration. XML loading uses the JDK SAX
parser with DOCTYPE declarations and external entities disabled; schema processing
also denies external DTD and schema access.

Saving validates the complete configuration and writes UTF-8 to a temporary file
in the same directory, closing it before atomic replacement. A failed write leaves
the previous file intact and removes the temporary file. Existing POSIX permission
bits are preserved. Symbolic-link destinations and filesystems without atomic
replacement support fail explicitly instead of using a destructive fallback.
This protects against failed writes; it is not a guarantee against power loss. An `enc(...)` value must contain actual application-generated ciphertext, not an arbitrary placeholder.

### Credential handling

Password conversion uses `PBEWithMD5AndDES`, an embedded passphrase, a fixed eight-byte salt and 20 iterations, followed by Base64 encoding. This is reversible credential obfuscation with the decryption material shipped in the application. It should not be described as strong protection for stored credentials.

Passwords can optionally reference an inherited environment variable:

```xml
<Password>env(SOE_MONITOR_PASSWORD)</Password>
```

Set that variable before starting Ant or the application. Missing or empty values
fail startup validation. References are resolved for connection use, never
converted to `enc(...)` or replaced with secret values when XML is saved. To
migrate an existing monitor, replace its Password element with the reference;
existing encrypted values remain supported. This is an opt-in alternative, not
automatic migration to an OS keychain. Secrets remain in application memory and
are inherited by the process through its environment.

Oracle Cloud `CredentialsLocation` and `-cf` now accept a ZIP with root-level
`cwallet.sso` and `tnsnames.ora`. Each monitor extracts its own private temporary
wallet once and reuses it on reconnect. The JDBC datasource receives its own
`oracle.net.tns_admin`, `oracle.net.wallet_location` and server-identity checking
properties, following [Oracle's wallet connection guidance](https://docs.oracle.com/en/cloud/paas/autonomous-database/adbsa/connect-jdbc-thin-wallet.html).
The application no longer changes JVM-wide wallet/TLS properties or generates
JKS files with a shared hardcoded password.

Extraction rejects absolute/traversing paths, duplicates, more than 64 entries,
entries larger than 8 MiB, and total uncompressed data above 32 MiB. Only the two
required auto-login files are copied; archive `ojdbc.properties` is not loaded.
Extraction failures remove staged files. Normal worker exit removes its wallet;
a JVM shutdown hook also attempts cleanup, including when JDBC ignores
interruption. Forced termination can prevent cleanup. JKS-only and nested-root
wallet archives are not supported by this path. Oracle Cloud handshake testing
is still outstanding. Command-line passwords are visible in process arguments. Startup no longer logs the complete parsed argument map; connection strings are still logged in some paths.

## Build and dependencies

The build uses Apache Ant (`build.xml`), with an Ivy descriptor (`ivy.xml`) for dependency retrieval.

| Target | Behaviour |
| --- | --- |
| `compile` | Creates output directories and compiles UTF-8 source; does not change a build counter |
| `run` | Compiles and launches the application using classes, resources, SwingBench utilities and `lib/` |
| `createjar` | Cleans output, compiles, then packages the application and its non-Oracle libraries into `jar/waitmonitor.jar`, with the Oracle JARs beside it |
| `all` | Alias for `deploy` |
| `download-libs` | Installs Ivy and retrieves dependencies into `lib/` |
| `download-jaxb` | Retrieves the pinned JAXB 2.3.2 compiler and dependencies into `.build/jaxb-tools/` |
| `generate-jaxb` | Stages and compiles bindings before replacing the checked-in generated package |
| `verify-jaxb` | Regenerates in isolation and detects drift without changing checked-in sources |
| `create waitmonitor jaxb` | Compatibility alias for `generate-jaxb` |
| `increment-build-number` | Explicitly increments the separate local release counter |
| `deploy` (default) | Full deployment: runs `createjar`, replaces the JARs in `dbtimemonitor/lib/`, then installs the launch scripts and an example configuration in `bin/`, and the user README (`resources/deployment/README.md`) and guide beside them |

Compilation outputs go to `classes/`. The classpath includes `lib/*.jar` and the sibling SwingBench project's `out/production/swingbench` directory. SwingBench supplies shared graph, Oracle connection and logging utilities, and its compiled classes are included in the application JAR. Unused CPUMonitor, Oracle 12c, OraclePKI and JDeveloper directory properties have been removed.

Dependencies include Oracle JDBC and supporting Oracle libraries, JGoodies Forms, Commons CLI, Commons Codec and JAXB API/runtime. `ivy.xml` also declares additional shared libraries. Dependency retrieval is a separate target; compilation does not automatically run it.

### Reproducible dependencies and JAXB generation

`ivy.xml` now uses fixed versions, including Oracle JDBC production 23.9.0.25.07,
Commons CLI 1.10.0, Codec 1.19.0, Lang 3.19.0 and JAXB 2.3.2. Retrieval uses Maven
Central over HTTPS and a project-local `.build/ivy-cache/`. Existing installed
libraries are not changed by normal compilation or JAXB tooling downloads. The
runtime descriptor has been resolved into an isolated directory and tested with
the regression suite and package smoke check. Its coherent Oracle bundle differs
from some older security JARs in the existing `lib/` directory; real Cloud wallet
handshake testing remains necessary before replacing a deployed runtime.

The XSD remains authoritative. Generated `javax.xml.bind` sources stay checked in,
so normal builds need neither XJC nor network access. For schema changes:

```sh
./ant/bin/ant download-jaxb
./ant/bin/ant generate-jaxb
./ant/bin/ant verify-jaxb
```

These developer targets use Python 3 and the active modern full JDK.
Java 8 and its nested JRE layout are not supported. Generation and Java compilation must both succeed before the
generated package is replaced. Verification compares source content (normalizing
line endings), including the file set. Generated timestamps are suppressed. The
old generation target name remains an alias; the destructive purge target is gone.

`build.properties` now contains build settings only. `javac.debug` is wired into
the compiler, while obsolete `oracle.home` and unused warning flags are removed.
The writable counter defaults to ignored `.build/build-number.properties`; use
`increment-build-number` explicitly and override `build.number.file` when needed.
Compilation and `run` no longer increment or rewrite the counter/settings file.

This is not yet a guarantee of byte-identical release archives: the JDK/compiler,
archive timestamps and sibling SwingBench compiled output still influence builds.
A fixed, versioned shared-utilities artifact remains preferable to packaging an
arbitrary IDE output directory.

## Running the application

### With Ant

From the project root:

```bash
./ant/bin/ant run
./ant/bin/ant run -Drun.args='-c /path/to/databases.xml'
./ant/bin/ant run -Drun.args='-u monitor_user -p example_password -cs //localhost/orcl -d "My Database"'
```

`run` compiles current source, then starts the application in a separate JVM.
It includes `resources/`, the compiled SwingBench utilities and `lib/*.jar` on
the runtime classpath, and does not build or use the packaged JAR. By default,
the working directory is the project root, so it reads `databases.xml` there.
Override it with `-Drun.dir=/path/to/directory` if needed. Relative configuration
and recording paths are resolved against that working directory. Compilation and running do not change the build counter.

### Packaged release

```bash
./ant/bin/ant createjar
java -jar jar/waitmonitor.jar -c databases.xml
```

The manifest selects `com.dom.waitmonitor.WaitMonitorMain` and references the
Oracle JARs beside it in `jar/`. Every other library is merged into the application
JAR. The Oracle ones (the `oracle.jars` property in `build.xml`) stay separate so the
driver can be swapped. Keep that directory's JARs together; the application JAR
does not contain a driver. The bundled libraries' licence files are kept under
`META-INF/licences/`.

`./ant/bin/ant deploy` prepares `dbtimemonitor/lib/` and its launchers. The Unix
script preserves quoted arguments. The Windows script anchors itself to its own
directory and forwards all arguments. Both load every JAR in `lib/`, so a driver
with a different file name is picked up; `java -jar` only finds the original names.
Both use the `bin/` directory as their working directory. For a fresh distribution,
copy `bin/databases.example.xml` to `bin/databases.xml` and edit the placeholders,
or supply `-c /path/to/databases.xml`. Deployment does not overwrite an existing
`databases.xml`. Legacy Commons Launcher files may remain but are no longer used.
Help is parsed before desktop initialization, so `java -jar jar/waitmonitor.jar -h`
works headlessly. `-Dbuild.number.file=/path/to/counter.properties` can redirect
the build counter for isolated builds.

### With an explicit Java classpath

With a successfully built application JAR and the dependencies in `lib/`, use an explicit classpath to select the source entry point and include the external Oracle libraries. From the project root on macOS or Linux:

```bash
# XML configuration
java -cp 'jar/waitmonitor.jar:lib/*' com.dom.waitmonitor.WaitMonitorMain -c databases.xml

# Direct connection
java -cp 'jar/waitmonitor.jar:lib/*' com.dom.waitmonitor.WaitMonitorMain -u monitor_user -p example_password -cs //localhost/orcl -d 'My Database'

# Oracle Cloud credentials
java -cp 'jar/waitmonitor.jar:lib/*' com.dom.waitmonitor.WaitMonitorMain -u admin -p example_password -cs connection_alias -cf /path/to/credentials

# Debug logging
java -cp 'jar/waitmonitor.jar:lib/*' com.dom.waitmonitor.WaitMonitorMain -c databases.xml -debug
```

On Windows, use `;` as the classpath separator and double quotes around the classpath. In an IDE, run `com.dom.waitmonitor.WaitMonitorMain` with the same dependencies and arguments, and include `resources/` on the runtime classpath for images and the schema.

## Error reporting

Normal startup and background failure messages describe the problem and suggest
what to check without printing exception stacks or raw driver diagnostics.
Missing configuration files include the requested path, explain working-directory
resolution and suggest `-c <filename>`. XML and configuration validation runs before
the window opens. Authentication, missing privileges, connection failures
and file access failures have specific messages. Startup failures retain a nonzero
exit code; background failures retain their existing recovery policy.

Use `-debug` to attach full exception details to application error reports:

```bash
java -jar jar/waitmonitor.jar -c databases.xml -debug
```

This diagnostic policy is shared by the startup path, monitor workers, recording
and UI error reports. It does not reconfigure global logging through SwingBench's
legacy logging initializer.

## Operational limits

- A graphical desktop and an Oracle connection with access to the queried performance views are required. Use an account granted the necessary access; `SYSTEM` is not intrinsically required.
- Connection validation and retry logic exist. An exception escaping the polling loop marks that monitor as failed, logs the error and closes its connection; other monitors continue. Interruption stops the worker and preserves the interrupt flag. A monitor that gives up doesn't affect the others. Normal shutdown cancels the worker group and waits up to five seconds.
- Chart and table updates run on the Swing event-dispatch thread. One Swing timer looks for new samples twice a second and redraws only what changed.
- Chart history is bounded at 120 samples. File recording is separate and must be enabled explicitly.
- The code contains Oracle version-specific queries and platform-specific launch scripts, but no tested Java/Oracle/platform compatibility matrix is provided here.
- Build settings are in `build.properties`; the optional local release counter is separate under `.build/`. Neither constitutes a comprehensive release history.

Startup configuration is loaded off the Swing thread; main-window creation, showing and disposal run on its event-dispatch thread.

## ASH feature branch status

The optional per-database XML element below is now schema-bound and validated:

```xml
<ActiveSessionHistory enabled="true" diagnosticsPackAcknowledged="true"/>
```

Absent settings are disabled. Enabling without explicit Diagnostics Pack
acknowledgement fails validation before workers start or XML is rewritten.
Acknowledgement is per monitor. Alternatively run `--enable-ash "Exact DisplayName"`
with the normal `-c` configuration or direct connection arguments. This displays a
Diagnostics Pack licensing warning and requires confirmation (type `yes` in a
terminal, or accept the desktop dialog when no console is available). Consent is
saved only after the database identity and pack setting have been checked; no ASH
query is used to perform those checks. Declining stops startup.

Command-line acknowledgements are stored in `~/.waitmonitor/ash-consents.properties`,
scoped to the display name, endpoint, wallet location and connected DBID/container/
instance identity. No passwords are stored there. Subsequent runs offer Sessions
without the flag; changed database identity requires acknowledgement again.
An explicit XML `enabled="false"` overrides remembered consent (an explicit CLI
acknowledgement can enable that run). Delete the consent file to revoke all saved
CLI acknowledgements. `-Dwaitmonitor.state.dir=...` overrides the state directory.
These acknowledgements record user consent; they do not establish entitlement.

Each enabled database has an Overview/Sessions selector in its existing panel.
Sessions shows the top twenty sessions sampled in the past sixty seconds on the
local instance, refreshed every five seconds while selected. Rows distinguish SID,
serial number and container and include user ID, sample count and latest sampled
SQL ID. Stacked bars use the overview wait-class colours; tooltip details give
sample counts and proportions. ON CPU samples are classified as CPU regardless
of their previous wait event. These are sampled proportions, not wait durations.
The view queries V$ACTIVE_SESSION_HISTORY only, never AWR/DBA_HIST views.

The independent session worker owns its JDBC connection/wallet, uses bounded
connection/read/query timeouts and the same limited retries, and participates in
normal worker shutdown. Disabled pack settings, missing privileges and identity
mismatches leave the overview and CSV recording operational. No ASH polling occurs
while Overview is selected; initial CLI consent validation can connect and persist
before Sessions is selected. No live licensed database or graphical integration
check has yet been performed; automated JDBC and renderer checks use synthetic data.

Sessions now supports on-demand details: double-click a row, single-click its SQL
ID, or press Enter. A modeless, read-only details window shows the selected sampled
session, its current user/status/module/action/wait and sampled versus current SQL.
Lookups use the existing authorized session worker and connection, never the Swing
thread, and bind SID, serial and container before reading V$SESSION. V$SQL text is
bound by SQL ID/container, fetched on demand, and capped at 262144 characters.
SQL uses 11-point monospaced syntax highlighting with the existing dark theme.
Ended sessions and SQL evicted from the shared pool are described explicitly;
missing privileges and other lookup errors remain local to the details window.
Only one details window per monitor is kept open; the pending lookup queue is
bounded and pending requests receive an error when monitoring stops. No AWR
history, SQL execution, or session modification is performed by this feature.

## Self-contained build

The desktop no longer uses `com.dom.util.graphs` or `VerticalFlowLayout`; they remain
with their tests.

The required chart, graph support, layout, constants and key/value utilities now
compile from `src/com/dom/util`. They originated from SwingBench revision
`5451c6e97c6c901cfc53d99539532a7bdd8c0792`. Only the Oracle version/platform
helpers used by WaitMonitor were extracted from OracleUtilities; unrelated
SwingBench database operations are excluded. Generic collections in the chart
helpers were typed and the value comparator now obeys the comparator contract
with a name tie-break for equal values. Builds, tests, packaging and GitHub
Actions no longer read a SwingBench checkout or require its credentials.

## Terminal feature branch

`feature/terminal-mode` adds a TamboUI 0.6.0/JLine 3.30.17 interface. Terminal
rendering adapts New Data Monitor's event-loop approach and copies its PixelCanvas
and TermColors helpers locally. No build dependency on that repository is added.
Shared palette, snapshot history, recording and SQL tokenization are independent
of Swing. Terminal mode starts no Swing windows, renders one database at a time,
retains overview workers for every configured database, and activates ASH only
for the visible acknowledged Sessions view. Session details use the same worker
and read-only lookups as the desktop. Live terminal/Oracle validation is still
needed; pseudo-terminal checks use synthetic monitors without database access.
