# Database Time Monitor

See what your Oracle databases are spending their time on, a couple of seconds after it happens. Each database gets a
chart of the sessions that are working or waiting, coloured by what they're waiting for.

![Three databases in one window](docs/guide/images/all-databases.png)

## Start it

You need Java 17 or later. Run `java -version` to see what you have. You don't need an Oracle client.

On macOS or Linux:

```sh
cd bin
./dbtimemonitor
```

If you get "permission denied", run `chmod +x dbtimemonitor` first.

On Windows:

```bat
cd bin
dbtimemonitor.bat
```

Click **Add database…**, fill in the details and use **Test connection** to check them. The account needs to be able to
read a few `V$` views, and [the guide has the grants](docs/guide/configuration.md#the-database-account).

## Other ways to run it

| Command | What it does |
|---|---|
| `./dbtimemonitor --small` | Starts as a small window in the corner of the screen |
| `./dbtimemonitor --terminal` | Runs in a terminal, for servers with no desktop. Needs a database in `databases.xml` first |
| `./dbtimemonitor -c <file>` | Uses a different configuration file |
| `./dbtimemonitor -h` | Lists all the options |

On Windows, use `dbtimemonitor.bat` with the same options.

## What's in here

| Where | What it is |
|---|---|
| `bin` | The start scripts. Your `databases.xml` and any recordings end up here too |
| `bin/databases.example.xml` | A starting point if you'd rather write the configuration file yourself |
| `lib/waitmonitor.jar` | The monitor and the libraries it needs |
| `lib`, everything else | The Oracle JARs. You can [swap in a different driver](docs/guide/installation.md#trying-a-different-oracle-driver) |
| `docs/guide` | The guide |

Keep `bin` and `lib` together. Passwords in `databases.xml` are only lightly scrambled, so look after that file and
don't include it if you pass a copy of this directory on.

## Sessions and SQL

The **Sessions** tab shows the busiest sessions and the SQL they're running. It reads Active Session History, which is
part of the Oracle Diagnostics Pack, **a separately licensed option**. It's off until you turn it on, so only do that if
your database is licensed for it.

## If a database stops

The monitor tries three times, five seconds apart, then shows the database as **Stopped**. Sort out the problem and
click **Try again**. If the username, password or connect string is wrong, use **Edit…** instead. For more detail,
start the monitor with `-debug`.

## More help

- [Installing it](docs/guide/installation.md), including moving to a newer version
- [Setting up your databases](docs/guide/configuration.md), including Oracle Cloud wallets and passwords
- [Using it](docs/guide/using.md), including how to read the charts, recording and the terminal keys

New versions are on the [releases page](https://github.com/domgiles/WaitMonitor/releases/latest).
