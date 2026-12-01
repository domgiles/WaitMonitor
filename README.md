# Database Time Monitor

Database Time Monitor (WaitMonitor) is a compact desktop application for seeing
where Oracle Database time is being spent. Monitor several databases in one
window, compare CPU activity with wait classes, and identify the wait events
contributing to the load.

The optional Sessions view shows recent Active Session History (ASH), with coloured
bars representing each session's activity. Open a session to inspect its details
and syntax-highlighted SQL without leaving the tool.

![Database overview with CPU and wait-class activity](docs/images/database-overview.png)

## Features

- Rolling CPU and wait-class charts for each monitored database, with a CPU-core reference line.
- A table of the most active wait events, omitting entries with no activity.
- Foreground-only or combined foreground/background monitoring, adjustable refresh intervals and automatic chart scaling.
- CSV recording with a monitor name and timestamp on each sample.
- Optional Overview/Sessions tabs for each enabled monitor: the top 20 sessions from the last 60 seconds, refreshed every five seconds while selected.
- Session details and sampled/current SQL, with syntax highlighting in a monospaced font.

ASH bars show proportions of **active samples**, rather than elapsed wait time.
The Sessions view covers the connected local instance; it is not a RAC-wide view.

## Install from a ZIP package

You need **Java 17 or later**, a graphical desktop, and network access to the Oracle
databases you want to monitor. Runtime dependencies are included in the deployed
package. Check your Java installation with:

```sh
java -version
```

1. Download and unzip the deployed Database Time Monitor ZIP package.
2. Keep the extracted `dbtimemonitor/bin` and `dbtimemonitor/lib` directories together.
3. In `dbtimemonitor/bin`, copy `databases.example.xml` to `databases.xml` and edit the connection details.
4. Start the application using the launcher for your platform.

On macOS or Linux, from the extracted package directory:

```sh
cd dbtimemonitor/bin
cp databases.example.xml databases.xml
# Edit databases.xml before starting the application.
./dbtimemonitor
```

If extracting the ZIP lost the executable permission, run `chmod +x dbtimemonitor`.

On Windows, open Command Prompt in the extracted package directory:

```bat
cd dbtimemonitor\bin
copy databases.example.xml databases.xml
rem Edit databases.xml before starting the application.
dbtimemonitor.bat
```

The launchers use their own `bin` directory as the working directory, so the default
configuration and CSV recordings are located there. To use a different configuration:

```sh
./dbtimemonitor -c /path/to/databases.xml
```

## Configure your databases

A minimal `databases.xml` looks like this:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<WaitMonitor xmlns="http://www.dominicgiles.com/waitmonitor"
             Title="Database Time Monitor">
    <MonitoredDatabase>
        <DisplayName>Example Database</DisplayName>
        <Username>monitor_user</Username>
        <Password>env(DB_MONITOR_PASSWORD)</Password>
        <ConnectString>//database-host:1521/service-name</ConnectString>
    </MonitoredDatabase>
</WaitMonitor>
```

Repeat `MonitoredDatabase` for additional databases. Each entry requires a nonblank
`DisplayName`, username, password and connect string. Use distinct display names
so CLI consent and CSV recordings clearly identify each monitor.

The example above reads the password from an environment variable. For example,
on macOS or Linux, set it in the terminal that will launch the application:

```sh
export DB_MONITOR_PASSWORD='your-database-password'
./dbtimemonitor
```

Plaintext passwords and legacy `enc(...)` values are also accepted. Plaintext
passwords are automatically rewritten using the existing legacy encoding; treat
that encoding as obfuscation and protect the configuration file. Environment
references are retained without saving the resolved secret. Do not commit real
credentials or local configuration files to source control.

The database account needs access to the monitoring performance views, including
`V$SYSTEM_EVENT`, `V$SYS_TIME_MODEL`, and the CPU/version information queried by
the tool. Sessions additionally needs access to `V$ACTIVE_SESSION_HISTORY`,
`V$DATABASE` and `V$PARAMETER`; session details use `V$SESSION` and `V$SQL`.
Ask your DBA to provide the required access for your database environment.

For an Oracle Cloud wallet ZIP, add a `CredentialsLocation` element pointing to
the archive. The wallet must contain `cwallet.sso` and `tnsnames.ora` at its root;
use the appropriate service alias in `ConnectString`.

## Enable the optional Sessions view

**ASH uses Oracle Diagnostics Pack, a licensed option. Enable it only when you
have the appropriate entitlement.** The application records acknowledgement;
it does not verify licensing entitlement or change database pack settings.

Sessions is disabled by default. To enable it for a configured monitor, add this
element inside its `MonitoredDatabase` entry:

```xml
<ActiveSessionHistory enabled="true" diagnosticsPackAcknowledged="true"/>
```

Alternatively, request consent for one exact display name at launch:

```sh
./dbtimemonitor --enable-ash "Example Database"
```

The tool displays a licensing warning and asks for confirmation. After validation,
CLI consent is remembered in `~/.waitmonitor/ash-consents.properties`, scoped to
the monitor endpoint and connected database identity. Future launches do not need
the flag. A changed database identity requires acknowledgement again. Explicit
XML `enabled="false"` takes precedence over remembered consent; an explicit CLI
acknowledgement can enable that run. Remove the consent file to revoke all stored
CLI acknowledgements.

Select **Sessions** for the database to begin polling ASH; select **Overview** to
pause ASH polling. Regular overview monitoring continues independently.

![Sessions view with coloured activity bars](docs/images/session-activity.png)

Double-click a session row, click its SQL ID, or select a row and press **Enter**
to open session details. Sampled SQL and current SQL appear separately when they
differ. A session may have ended since sampling, and SQL text may no longer be
available in the shared pool. The tool explains these cases rather than querying
AWR history. SQL display is limited to 262,144 characters.

![Session details with highlighted SQL](docs/images/session-details.png)

## Controls and troubleshooting

- **Record** starts or stops CSV recording of CPU and wait-class samples.
- **Colour key** explains the activity colours.
- **Preferences** adjusts refresh rate, chart scaling and monitoring mode.
- Closing the main window stops monitoring, performs cleanup and exits the application.

Use `./dbtimemonitor -h` (or `dbtimemonitor.bat -h`) to list command-line options.
Add `-debug` to include exception details when troubleshooting:

```sh
./dbtimemonitor -c /path/to/databases.xml -debug
```

If the default configuration is missing, create `bin/databases.xml` from the
bundled example, or specify an absolute path with `-c`. For connection errors,
check the service name, network access, account status and monitoring privileges.
If Sessions reports that Diagnostics Pack access is disabled, consult your DBA;
the application does not enable it automatically.

## Automated builds

Each push and pull request runs the **Build distribution** GitHub Actions workflow.
You can also start it manually from the repository's **Actions** tab. After a
successful run, open its **Artifacts** section and download the distribution ZIP.

Archives follow the existing naming convention, such as `dbtimemonitor01122026.zip`
(product name plus UTC date in `DDMMYYYY` format). Builds made on the same day
have the same filename but belong to separate workflow runs. Artifacts are kept
for 30 days; they are build downloads, rather than permanent GitHub Releases.
GitHub requires you to sign in to download Actions artifacts.

Each ZIP contains a `dbtimemonitor` directory with the launchers, runtime libraries,
example configuration, this README and screenshots. `BUILD-INFO.json` records the
application and SwingBench revisions. Local `databases.xml`, recordings and logs
are excluded. Copy the example configuration after extracting the ZIP.

CI uses Java 17, compiles the required utilities from a pinned SwingBench
revision, runs the regression tests and packaging checks, and builds in a clean
staging directory. The workflow uses read-only repository permissions.

SwingBench is private, so a repository administrator must add an Actions secret
named `SWINGBENCH_READ_TOKEN` to **this repository** before the hosted build can
succeed. Use a fine-grained personal access token restricted to
`domgiles/swingbench`, with **Contents: Read-only** permission. No repository write
permission is needed. Store the token under **Settings > Secrets and variables >
Actions**, never in a workflow or source file. Pull requests from forks cannot use
this secret; their builds stop at the dependency access check.

## Build from source

Source builds require a JDK supporting Java 17, Ant, the repository's runtime
libraries, and the SwingBench classes expected by the build. By default, the
SwingBench checkout is a sibling directory and its compiled classes are under
`../swingbench/out/production/swingbench`; override `swing.classes` for another
location. Application classes target Java 17 even when compiled by a newer JDK.

From the repository root:

```sh
./ant/bin/ant run
./ant/bin/ant run -Drun.args='--enable-ash "Example Database"'
./ant/bin/ant deploy
```

`run` uses the repository root as its working directory. `deploy` builds the JAR
and dependencies into `dbtimemonitor/lib` and installs the launchers and example
configuration in `dbtimemonitor/bin`. It preserves an existing `databases.xml`.
To distribute it, ZIP the deployed `dbtimemonitor` directory after excluding any
local configuration containing credentials and any CSV recordings or logs.

Run the regression tests and compilation checks with:

```sh
./ant/bin/ant -f test/build.xml clean test lint
python3 test/package-smoke.py
```

See [the test guide](test/README.md) for testing details and
[the project summary](PROJECT_SUMMARY.md) for implementation notes.
