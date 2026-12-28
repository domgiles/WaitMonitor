# Database Time Monitor

Database Time Monitor (WaitMonitor) is a compact desktop application for seeing
where Oracle Database time is being spent. Monitor several databases in one
window, compare CPU activity with wait classes, and identify the wait events
contributing to the load.

Databases are added, changed and removed in the window itself, and it comes in a
white and a black look. It also shrinks into a corner of the screen, to keep an eye
on things while you work.

The optional Sessions view shows recent Active Session History (ASH), with coloured
bars representing each session's activity. Open a session to inspect its details
and syntax-highlighted SQL without leaving the tool.

![Database overview with CPU and wait-class activity](docs/guide/images/all-databases.png)

New here? [The guide](docs/guide/README.md) covers installing it, setting up your
databases and finding your way around.

## Features

- Add, edit and remove databases in the window, without editing a configuration file.
- White and black looks, or whichever your system uses.
- A small window for a corner of the screen, from the header or with `--small`.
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

1. Download the ZIP from [GitHub Releases](https://github.com/domgiles/WaitMonitor/releases/latest) and unzip it.
2. Keep the extracted `dbtimemonitor/bin` and `dbtimemonitor/lib` directories together.
3. Start the application using the launcher for your platform.
4. Choose **Add database…** and fill in the connection details.

On macOS or Linux, from the extracted package directory:

```sh
cd dbtimemonitor/bin
./dbtimemonitor
```

If extracting the ZIP lost the executable permission, run `chmod +x dbtimemonitor`.

On Windows, open Command Prompt in the extracted package directory:

```bat
cd dbtimemonitor\bin
dbtimemonitor.bat
```

The launchers use their own `bin` directory as the working directory, so the default
configuration and CSV recordings are located there. To use a different configuration:

```sh
./dbtimemonitor -c /path/to/databases.xml
```

## Add and remove databases

- **Add database…**, at the foot of the list, asks for a name, connect string,
  username and password, and a wallet ZIP for Oracle Cloud. **Test connection**
  tries them before you save.
- To change or remove a database, select it and use **Edit…** or **Remove…**, or
  right-click it in the list. Removing one takes it off the display and out of the
  configuration file; the database itself isn't affected.

Changes take effect at once, without interrupting the other databases, and are
saved in `databases.xml` in the launcher's `bin` directory, or the file given with
`-c`. Saving rewrites that file, so XML comments in it aren't kept. A database given
on the command line with `-u`, `-p` and `-cs` is never saved.

## Keep it in a corner of the screen

**Small window** in the header shrinks the display into a corner of the screen; the
same button there goes back to the full window. To start that way:

```sh
./dbtimemonitor --small
./dbtimemonitor --small top-left
```

The corner can be `top-left`, `top-right`, `bottom-left` or `bottom-right`, which is
the default.

![The small window](docs/guide/images/small-window.png)

## Edit the configuration file by hand

Terminal mode needs a configuration file with at least one database, and you may
prefer to prepare one yourself. Start from `databases.example.xml`. A minimal `databases.xml` looks like this:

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

Sessions is disabled by default. To enable it, tick **Show active sessions as well**
when adding or editing the database; ticking it is your acknowledgement. In the
configuration file, that's this element inside its `MonitoredDatabase` entry:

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

![Sessions view with coloured activity bars](docs/guide/images/sessions.png)

Double-click a session row, click its SQL ID, or select a row and press **Enter**
to open session details. Sampled SQL and current SQL appear separately when they
differ. A session may have ended since sampling, and SQL text may no longer be
available in the shared pool. The tool explains these cases rather than querying
AWR history. SQL display is limited to 262,144 characters.

![Session details with highlighted SQL](docs/guide/images/session-details.png)

## Controls and troubleshooting

- **All databases** shows a chart for each database; select one in the list for its
  figures, a larger chart and more of its wait events.
- Hold the pointer over a chart to read its values at that moment.
- **Black** / **White** switches the look. **Preferences** can also match the system.
  The choice is kept in `~/.waitmonitor/preferences.properties`.
- **Preferences** also adjusts refresh rate, chart scaling and monitoring mode, for this run.
- **Record** starts or stops CSV recording of CPU and wait-class samples.
- Closing the main window stops monitoring, performs cleanup and exits the application.

Use `./dbtimemonitor -h` (or `dbtimemonitor.bat -h`) to list command-line options.
Add `-debug` to include exception details when troubleshooting:

```sh
./dbtimemonitor -c /path/to/databases.xml -debug
```

If a database can't be reached, the tool makes three tries, five seconds apart, and
then shows it as **Stopped** with a **Try again** button. If its details are wrong,
choose **Edit…**, correct them and save. For connection errors,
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
for 30 days. Successful builds on `main` also publish the ZIP as a GitHub Release,
which remains available after the Actions artifact expires. Branch and pull-request
builds do not publish releases.
GitHub requires you to sign in to download Actions artifacts.

Each ZIP contains a `dbtimemonitor` directory with the launchers, runtime libraries,
example configuration, a README for users, the guide and screenshots. `BUILD-INFO.json` records the
application revision. Local `databases.xml`, recordings and logs
are excluded.

CI uses Java 17, runs the regression tests and packaging checks, and builds in a
clean staging directory. The required charting, layout and Oracle metadata
utilities are included in this repository. No SwingBench checkout or private
repository token is needed. The build job uses read-only repository permissions. A separate release job has
Contents write permission to create a unique build tag and attach the ZIP after
checks pass on `main`. No additional secrets are required.

## Build from source

Source builds require Java 17 or later, Ant and the runtime libraries in `lib/`.
Application classes target Java 17 even when compiled by a newer JDK. A standard
Ant installation can be used (`ant` in place of `./ant/bin/ant`); the bundled
launcher also requires an installed Ant runtime or the matching Ant libraries.

From the repository root:

```sh
./ant/bin/ant
```

That's the full deployment, and the same as `ant deploy`. It cleans, compiles,
builds `waitmonitor.jar` and puts a copy that's ready to run in `dbtimemonitor`:

- `lib` has `waitmonitor.jar`, which contains the application and its libraries,
  and the Oracle JARs, which stay separate so you can swap the driver. Each
  deployment replaces the JARs in there, including any driver you've swapped in.
- `bin` has the launchers and the example configuration. An existing
  `databases.xml` is left alone.
- `README.md` and `docs` are for the people using it. That README comes from
  `resources/deployment/README.md`, so make any changes there.

To run it without deploying:

```sh
./ant/bin/ant run
./ant/bin/ant run -Drun.args='--enable-ash "Example Database"'
```

`run` uses the repository root as its working directory. `ant -p` lists the other
targets.

To distribute it, ZIP the deployed `dbtimemonitor` directory after excluding any
local configuration containing credentials and any CSV recordings or logs.

Run the regression tests and compilation checks with:

```sh
./ant/bin/ant -f test/build.xml clean test lint
python3 test/package-smoke.py
```

See [the test guide](test/README.md) for testing details and
[the project summary](PROJECT_SUMMARY.md) for implementation notes.

## Terminal mode

Run the same application in a real terminal, without a graphical desktop:

```sh
./dbtimemonitor --terminal
./dbtimemonitor --terminal --monitor "Example Database"
./dbtimemonitor --terminal --ascii
```

`--cl` is an alias for `--terminal`. Use the usual XML, connection and ASH consent
options. One database is visible at a time; overview monitoring and CSV recording
cover all configured databases. Only the selected Sessions view polls ASH.

The terminal Overview combines the CPU and wait-class chart with the top wait events:

![Terminal Overview showing CPU and wait-class history alongside top wait events](docs/images/terminal-overview.png)

Switch to Sessions to see active sessions and their coloured activity proportions:

![Terminal Sessions showing session identifiers, SQL IDs and stacked activity bars](docs/images/terminal-sessions.png)

| Key | Action |
| --- | --- |
| `[` / `]` | Previous / next database |
| Tab | Overview / Sessions; sampled / current SQL in details |
| Up / Down, Page Up / Page Down | Select a session or scroll details |
| Enter | Open selected session details |
| Left / Right | Scroll SQL horizontally |
| `r` | Start / stop CSV recording |
| `t` | Try again with a database that has stopped |
| `+` / `-` | Increase / decrease refresh interval (1-10 seconds) |
| `f` | Toggle foreground / combined monitoring |
| `p` / Space | Pause / resume the display; monitoring and recording continue |
| `l` | Show / hide the wait-class colour legend |
| `?` | Show / hide help |
| Esc | Close details/help, or quit from the main view |
| `q` / Ctrl+C | Quit and restore the terminal |

A 120x35 terminal gives the chart and wait table room to sit side by side; 80x24
uses a reduced layout. Larger windows show more rows. The terminal controls the
font. Chart graphics use Unicode half blocks; `--ascii` uses simple blocks instead.
The colour palette is mapped to true colour or 256 colours depending on terminal
capabilities. Diagnostics go to a private temporary `waitmonitor-terminal-*.log`
file, with the path shown in the status line.

Run the packaged launcher directly so it inherits the terminal. For source builds,
use `ant createjar` followed by `java -jar jar/waitmonitor.jar --terminal` from the
repository root. `ant run` uses a forked Java task and is unsuitable for interactive
terminal input. Redirected input/output is rejected; use CSV recording for files.
