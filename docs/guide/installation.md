# Installing it

There's no installer. You unzip it and run it.

## What you need

- **Java 17 or later.** Run `java -version` to see what you have.
- A machine that can reach the databases you want to watch.
- A database account that can read a few `V$` views. [Setting up your databases](configuration.md#the-database-account)
  has the grants.

You don't need an Oracle client. The JDBC driver is in the download.

## Download and start it

Get the latest ZIP from the [releases page](https://github.com/domgiles/WaitMonitor/releases/latest) and unzip it
wherever you keep your tools. Keep the `bin` and `lib` directories together, because the launcher looks for one next to
the other.

On macOS or Linux:

```sh
cd dbtimemonitor/bin
./dbtimemonitor
```

If you get "permission denied", your unzip tool dropped the executable flag. `chmod +x dbtimemonitor` puts it back.

On Windows:

```bat
cd dbtimemonitor\bin
dbtimemonitor.bat
```

The first time, there's nothing to monitor yet:

![The window before you've added a database](images/first-run.png)

Click **Add database…** and carry on with [Setting up your databases](configuration.md).

## Where it keeps things

| File | What it's for |
|---|---|
| `bin/databases.xml` | Your databases. It's created when you add the first one |
| `bin/waits….csv` | Recordings, if you make any |
| `~/.waitmonitor/preferences.properties` | Your choice of white or black |
| `~/.waitmonitor/ash-consents.properties` | Databases you've allowed with `--enable-ash` |

## Moving to a newer version

Unzip the new version somewhere fresh and copy `bin/databases.xml` across from the old one. Bring any recordings you want
to keep as well. Once you're happy, delete the old directory.

## Building it yourself

You'll need Java 17 and Ant. From the top of the source tree:

```sh
ant deploy
```

That puts a working copy in the `dbtimemonitor` directory. The [README](../../README.md#build-from-source) has the rest,
including how to run the tests.
