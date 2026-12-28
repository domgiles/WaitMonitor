# Setting up your databases

## The database account

You can use any account that can read the views below. `SYSTEM` works, but a small account of its own is a better idea.
Ask your DBA to run something like this:

```sql
create user monitor identified by "choose-a-password";
grant create session to monitor;

grant select on sys.v_$system_event   to monitor;
grant select on sys.v_$sys_time_model to monitor;
grant select on sys.v_$osstat         to monitor;
grant select on sys.v_$parameter      to monitor;
```

If you also want the [Sessions view](#the-sessions-view), add these:

```sql
grant select on sys.v_$active_session_history to monitor;
grant select on sys.v_$database               to monitor;
grant select on sys.v_$session                to monitor;
grant select on sys.v_$sql                    to monitor;
```

## Adding a database

Click **Add database…** at the bottom of the list.

![Adding a database](images/add-database.png)

- **Name** is what you'll see in the window and in recordings. Each database needs a different one.
- **Connect string** is usually `//host:1521/service`.
- **Username** and **Password** are for the account above.
- **Wallet ZIP** is for [Oracle Cloud](#oracle-cloud). Leave it empty otherwise.

**Test connection** logs in and checks it can read the two main views, `V$SYSTEM_EVENT` and `V$SYS_TIME_MODEL`. It's
worth a click, as it saves you working out later why a chart is empty.

Click **Add database** and it starts monitoring straight away.

## Changing or removing one

Pick the database in the list, then use **Edit…** or **Remove…** at the top right. You can also right-click it in the
list. When you're editing, leave the password empty to keep the one you had.

Removing a database takes it off the display and out of `databases.xml`. It does nothing to the database itself.

## Passwords

Passwords in `databases.xml` are scrambled so they can't be read over your shoulder. They aren't encrypted in any way
that would stop somebody determined, so look after the file and keep it out of source control.

If you'd rather not store the password, put it in an environment variable and type `env(NAME)` in the password box:

```sh
export ORDERS_PASSWORD='the-password'
./dbtimemonitor
```

On Windows that's `set ORDERS_PASSWORD=the-password`. In both cases the password to enter is `env(ORDERS_PASSWORD)`, and
only that text gets saved. Set the variable in the same terminal you start the monitor from.

## Oracle Cloud

Download the wallet ZIP for your database from the Oracle Cloud console and leave it zipped. Choose it under **Wallet
ZIP**, and for the connect string use one of the names in the wallet's `tnsnames.ora`, such as `mydb_low`.

## The Sessions view

The Sessions view reads Active Session History, which is part of the Oracle Diagnostics Pack. **That's a separately
licensed option**, so it's off until you say otherwise. If your database is licensed for it, tick **Show active sessions
as well** when you add or edit the database.

The monitor can't check your licence, and it won't change any settings in the database. If
`CONTROL_MANAGEMENT_PACK_ACCESS` has the Diagnostics Pack turned off, the Sessions view will say so.

You can also turn it on from the command line. It asks you to confirm, then remembers your answer for that database:

```sh
./dbtimemonitor --enable-ash "Order entry"
```

## Editing the file yourself

Everything above ends up in `bin/databases.xml`, and you can write it by hand if you prefer. There's a
`databases.example.xml` next to it to start from.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<WaitMonitor xmlns="http://www.dominicgiles.com/waitmonitor" Title="Database Time Monitor">
    <MonitoredDatabase>
        <DisplayName>Order entry</DisplayName>
        <Username>monitor</Username>
        <Password>env(ORDERS_PASSWORD)</Password>
        <ConnectString>//db1.example.com:1521/soe</ConnectString>
    </MonitoredDatabase>
    <MonitoredDatabase>
        <DisplayName>Cloud warehouse</DisplayName>
        <Username>monitor</Username>
        <Password>the-password</Password>
        <ConnectString>mydb_low</ConnectString>
        <CredentialsLocation>/home/me/Wallet_mydb.zip</CredentialsLocation>
        <ActiveSessionHistory enabled="true" diagnosticsPackAcknowledged="true"/>
    </MonitoredDatabase>
</WaitMonitor>
```

Two things to know:

- A plain password is replaced with the scrambled version the first time the file is read.
- Adding, editing or removing a database in the window rewrites the file, and any comments in it are lost.

To use a different file, or keep several for different sets of databases:

```sh
./dbtimemonitor -c /path/to/test-databases.xml
```

## Without a file

For a quick look at one database, put the details on the command line:

```sh
./dbtimemonitor -u monitor -p the-password -cs //db1.example.com/soe -d "Order entry"
```

Nothing is saved, and any databases you add while it's running are forgotten when you close it. Other people on the
machine may be able to see the password in the process list, so keep this for test systems.

## Command-line options

| Option | What it does |
|---|---|
| `-c <file>` | Uses this configuration file instead of `databases.xml` |
| `-u`, `-p`, `-cs` | Username, password and connect string for a single database |
| `-d <name>` | The name to show for that database |
| `-cf <file>` | Its Oracle Cloud wallet ZIP |
| `--small [corner]` | Starts as a [small window](using.md#the-small-window) in a corner of the screen |
| `--terminal` | Runs in the [terminal](using.md#in-a-terminal) |
| `--monitor <name>` | The database to show first in the terminal |
| `--ascii` | Draws terminal charts with plain characters |
| `--enable-ash <name>` | Turns on the Sessions view for one database, after asking |
| `-debug` | Prints full error details |
| `-h` | Lists the options |
