# Regression tests

Run from the project root:

```sh
./ant/bin/ant -f test/build.xml test
```

The suite uses JUnit Jupiter through the pinned JUnit Platform Console Standalone
1.14.3 runner in `test/lib/`. Use Java 17 or later. Java 8 compatibility is not
supported or tested.

Application libraries must exist in `lib/`. Charting, layout and Oracle metadata
utilities compile directly from `src/com/dom/util`; no sibling SwingBench checkout
or external class directory is required. No dependencies are downloaded by the
normal test target. The runner originated from Maven Central:

https://repo.maven.apache.org/maven2/org/junit/platform/junit-platform-console-standalone/1.14.3/junit-platform-console-standalone-1.14.3.jar

The build compiles current production sources rather than relying on the existing
`classes/` directory. It writes only to `test/output/`, leaves release outputs
and `build.properties` untouched, runs headlessly in a separate JVM with a
60-second process deadline, fails if there are no tests, and emits XML reports
under `test/output/reports/`. `./ant/bin/ant -f test/build.xml clean` removes
only test output.

Run `./ant/bin/ant -f test/build.xml lint` for deprecation and unchecked compiler
warnings in the production sources. Like compilation, this is incremental; run
the test `clean` target first when a full warning inventory is needed.

Runner SHA-256: `909a20a8b173aca348fb7c1bb6dc8d9b234d3095c5b52b81699d742e14a7f61a`.

The runner includes the JDK 26+ final-field-mutation fix. CLI rejection tests
capture and assert their expected error/help output so successful runs do not
print misleading application errors. Unexpected exceptions still fail the tests.

## Packaged release smoke check

```sh
python3 test/package-smoke.py
```

This builds with isolated output and build-counter paths in a temporary directory.
It verifies the manifest, the bundled libraries, the separate Oracle JARs, swapping
the driver, resources, example configuration loading, JAXB services, legacy password compatibility, headless `-h`, and Unix
launcher quoting from a directory containing spaces. It does not access Oracle,
change local configuration, or rewrite release output. Windows launcher execution
requires a Windows test environment and remains outstanding.

## Schema generation checks

First run `./ant/bin/ant download-jaxb`, then:

```sh
./ant/bin/ant verify-jaxb
python3 test/jaxb-smoke.py --java-home /path/to/jdk
```

The smoke check verifies matching output, deliberately introduces drift in an
isolated copy, and confirms failed generation preserves the original sources and
cleans its staging directory. No JDK-bundled `xjc` is used. Normal unit tests do
not require the tooling download.

To validate a freshly resolved runtime without replacing installed libraries:

```sh
./ant/bin/ant download-libs -Dlibs=.build/resolved-libs
./ant/bin/ant -f test/build.xml -Dlibs=.build/resolved-libs test
python3 test/package-smoke.py --libs .build/resolved-libs
```

## Coverage and boundaries

- Event deltas, large counters, zero changes and ranking.
- Preference updates, time units and listener notification.
- CLI defaults, explicit connection arguments and rejected malformed arguments.
- A fixed legacy encrypted-password compatibility fixture and idempotent conversion.
- Required nonblank XML display names, programmatic startup name validation,
  and schema-validated multi-database configuration with automatic password conversion,
  reload without rewriting, invalid namespace and missing required fields.
- Sequential polling with synthetic JDBC responses: rates, CPU percentages,
  top-nine-plus-CPU selection, foreground/combined SQL, legacy Oracle selection,
  wait-class aggregation and statement/result-set closure.
- Query failure propagation and resource cleanup without launching a worker.

Fixtures use dummy secrets and temporary directories. No database, wallet,
network access or Swing window is used. The existing `WaitEventsTestHarness`
is deliberately excluded: it is not an isolated unit test and starts a worker.
Only this project's compiled test directory and the Jupiter engine are scanned,
so sibling-project tests and legacy bundled JUnit classes are not discovered.

The polling tests instantiate the existing no-argument AnalysisThread and set
private configuration reflectively because its configuration is not yet exposed
through the monitoring configuration API. Pure calculation tests use SampleCalculator directly. Constructors now configure objects only;
WorkerGroup starts their Runnable tasks explicitly. This is a temporary test
adapter, not a recommended design;
replace it with constructor-injected dependencies when that refactor is approved.
The JDBC double rejects unexpected API calls instead of silently accepting them.

This suite protects selected existing behaviour, not overall correctness or
thread safety. Sampling tests now cover actual elapsed time, zero totals,
counter resets, refresh and mode changes, background CPU, defensive snapshots,
filtering all-zero table rows while retaining count-only activity and active CPU,
partial query failure, class aggregation and long-valued CSV data. A headless
Swing test verifies event-thread model updates with one retained sample. Process termination on worker failure is now covered by a regression
test. The legacy Oracle and cipher cases document
compatibility obligations; revise them deliberately when support is retired.
Worker tests cover failure containment, active/invalid connection cleanup,
interruption during connection establishment, explicit one-shot startup, stopping
all workers, bounded waits, worker names, and late connection cleanup. Recording
tests cover flush/close, restart after stopping, failed writes and concurrent
close. CSV tests cover one header, named and timestamped rows for multiple
monitors and intervals, fourteen columns, escaping, and no trailing comma.
Expected worker failure diagnostics are captured rather than printed.
Connection recovery tests cover error classification, the three tries, trying again on request, local
timeout properties, administrative-user syntax, retries ending on authentication
failure and interruption between tries.
Real Oracle integration, graphical window-disposal integration, real driver
timeouts, and longer concurrency/load testing remain outstanding.

Configuration safety tests cover missing files, external-entity/DOCTYPE rejection,
incomplete inputs, malformed encrypted passwords, preservation of original files
on failed writes, UTF-8 names, and POSIX permission preservation. The legacy Oracle
XML provider is bypassed in favour of the JDK SAX implementation because it lacks
the required parser security features.

Wallet tests use synthetic ZIP files, not production credentials. They cover
per-monitor isolation without global TLS changes, path traversal/absolute paths,
size limits, incomplete archives and cleanup. Password-reference tests cover
lookup validation and a child-JVM XML load/save round trip with a dummy secret.
Real Oracle Cloud certificate/handshake and driver-version compatibility testing
remains outstanding.

Error-reporting tests check actionable messages, omission of raw diagnostics and
throwables in normal logging, retention of the cause in debug mode, and actual
headless startup with a missing configuration file both with and without `-debug`.
They verify nonzero exit status and absence of splash/HeadlessException errors.

Desktop tests paint the overview, page and small views in both looks from made-up
samples, without a display, and cover adding, replacing and removing databases in
the configuration file, one database stopping without affecting another, chart
history and gaps, the `--small` corners and the remembered appearance. Dialogs and
the main window itself need a display and aren't covered.

Recording-worker tests cover unique names for repeated timestamp prefixes,
Swing responsiveness during blocked file opening, background writer ownership,
shutdown cleanup, stopped writes after disk errors, failed-start cleanup and
closed-worker command rejection. Session tests also cover close/flush failures.

## Code quality and modernization backlog

1. Lifecycle ownership and recording-writer ownership are implemented. Continue
   separating connection/query access and sample calculation from scheduling.
   Inject connection factories and a monotonic clock. Keep constructors free of
   thread startup and I/O; expose explicit start/stop/close operations.
2. The Thread subclass plus wrapper thread has been replaced by managed tasks. Prevent
   overlapping polls per database and bound executor/queue sizes. Use named
   workers, retained Future handles and an explicit policy for unexpected task
   exceptions so scheduled polling cannot stop silently.
3. Interruption, JDBC cleanup and bounded group shutdown are implemented. Keep
   cancellation before awaitTermination, with an explicit deadline. Pair
   interruption with JDBC timeouts: interruption alone cannot guarantee a blocked
   driver call will return. Never use System.exit in a monitor worker.
4. Publish immutable whole-sample snapshots atomically. Give each JDBC connection
   one worker owner. Marshal existing display updates onto the Swing event thread
   and coalesce queued updates; no visual changes are required.
5. Validate settings in the model, apply them at sample boundaries and reset
   baselines where required. Use raw counters, elapsed time and explicit units.
6. Use typed collections and comparators, narrow exception contracts and
   try-with-resources. Remove unused members and obsolete comments after behaviour
   is protected. Separate cleanup from broad formatting changes.
7. Dependency versions and JAXB tooling are pinned. The deprecated Commons CLI
   formatter, raw preferences dropdown/comparator and obsolete SecurityManager
   branch have been replaced. Production deprecation/unchecked lint is clean.
   Choosing a supported Java baseline and versioned SwingBench artifact remains
   separate work.
8. Evaluate records, Duration and newer concurrency APIs only after choosing the
   minimum supported Java version. Virtual threads are optional; they do not fix
   shared-state races, lifecycle ownership or driver timeout behaviour.

Oracle's executor lifecycle contract:
https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/concurrent/ExecutorService.html

For each approved defect fix, add a focused failing test first. Planned examples:
refresh-rate changes without artificial spikes, reconnect/reset baseline handling,
zero activity yielding finite percentages, background CPU inclusion, failed
queries leaving the last completed snapshot unchanged, independent database
recovery, shutdown during retry, and failed recording writes. Use latches and
bounded waits for concurrency tests rather than sleep-based timing assertions.

Final-review regressions cover stale/disconnected recording suppression and sample timestamps, preservation of monitoring mode when initializing Preferences, single-wait visibility over ten seconds, and event-thread startup with exception propagation.

## Terminal checks

The terminal renderer is tested headlessly against synthetic monitor snapshots at
small, 80x24 and larger sizes. No Oracle connection or ASH access is used. After
compiling the tests, macOS/Linux can also exercise an actual pseudo-terminal:

```sh
python3 test/terminal-smoke.py
python3 test/terminal-smoke.py --ctrl-c
```

These check keyboard switching, resizing, exit, terminal mode flags and editing-key
restoration. GitHub Actions runs both probes on Linux. Interactive checks on Windows
Terminal and against a live Oracle database remain separate manual checks.
