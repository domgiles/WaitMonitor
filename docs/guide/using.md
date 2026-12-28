# Using it

## All your databases

The window opens on **All databases**, with a card for each one. The list on the left shows the same databases with their
status, and clicking one opens it on its own.

![All databases, in the black look](images/all-databases-black.png)

## Reading the chart

The chart shows **active sessions**: how many sessions, on average, were doing something at that moment. Each colour is
something they were doing. Green is running on the CPU, blue is waiting for data to be read from disk, orange is waiting
for a commit, and the legend has the others.

A height of 3 means three sessions were busy on average. That could be three sessions working flat out, or thirty that
were each busy a tenth of the time.

The dashed line is the number of CPU cores. It gives you something to measure against:

- If the **green** gets close to the line, the database is short of CPU.
- If the total is over the line but most of it isn't green, sessions are queuing for something else. Look at which colour
  is taking the room.

In the picture above, *Warehouse* is over its 4 cores, but most of that is blue. More CPU wouldn't help it much. Its reads
are the place to look.

On a machine with far more cores than the load needs, the line would be way off the top, so you'll see a label such as
*↑ 128 cores* instead.

## One database

Click a database in the list for a closer look.

![One database, with the pointer over the chart](images/one-database.png)

Move the pointer over the chart to see the figures at that moment. The chart holds the last 120 readings, which is four
minutes at the normal rate.

The row above it is the latest reading: active sessions, how the time splits between CPU and waiting, and the wait class
taking the most.

Underneath are the wait events behind the colours, busiest first:

| Column | Meaning |
|---|---|
| **Share of time** | How much of the time in this table went on this event |
| **Time waited** | Hundredths of a second waited, per second. 100 is the same as one session waiting all the time |
| **Waits** | How many times it was waited for since the last refresh |

A long event name may be cut short. Hold the pointer over it to see it in full.

## Sessions and their SQL

If you've [turned it on](configuration.md#the-sessions-view), the **Sessions** tab lists the 20 busiest sessions of the
last minute, and updates every five seconds.

![The Sessions tab](images/sessions.png)

Each bar shows how a session's activity was split up. All the bars are the same length, so use **Samples** to see which
sessions were busiest. Hold the pointer over a bar for the numbers. On RAC, you're seeing the instance you're connected to
and not the whole cluster.

Double-click a session, or click its SQL ID, to see what it was running:

![A session's details and SQL](images/session-details.png)

**Sampled** is the SQL it was running when it was caught being busy. **Current** is what it's running now. Sessions come
and go quickly, so sometimes the session has already finished or its SQL has aged out of memory. You'll get a message if
that happens.

## The small window

Click **Small window** and the monitor shrinks into a corner of your screen, so you can leave it running while you get on
with something else. The button with the arrow brings the full window back.

![The small window](images/small-window.png)

It has room for about three databases, and you can scroll to the rest. Make it narrower and the wait events drop out,
leaving just the charts.

You can start it that way too. It goes to the bottom right unless you say otherwise:

```sh
./dbtimemonitor --small
./dbtimemonitor --small top-left
```

The other corners are `top-right` and `bottom-left`.

## Preferences

![Preferences](images/preferences.png)

- **Appearance** is white, black, or whatever your system uses. The button in the header switches between the two as well.
  This is the one setting that's remembered next time.
- **Sessions to monitor** starts as foreground only, meaning your users and applications. Include background sessions if
  you want to see the log writer, database writer and friends.
- **Refresh every** goes from 1 to 10 seconds.
- **Scale charts automatically** fits each chart to what's on it. Turn it off and a chart keeps the height of its biggest
  spike, which makes it easier to compare now with earlier.

## Recording

**Record** writes every reading to a CSV file, for all your databases, until you click **Stop recording**. The bottom of
the window shows the file name and how long it's been going. The file is in the `bin` directory, with a name like
`waits27Dec2026143000-1234567890.csv`.

There's a row for each database at each reading, with a column for CPU and one for each wait class:

```csv
Name,Time,CPU Time,Scheduler,User I/O,System I/O,Concurrency,Application,Commit,Configuration,Administrative,Network,Queuing,Other
Order entry,14:30:02,183,0,79,0,5,0,60,0,0,9,0,0
```

The values are hundredths of a second per second, so divide by 100 to get active sessions. If a database drops out there
are no rows for it until it's back.

## In a terminal

If you're logged on to a server with no desktop, run it in the terminal:

```sh
./dbtimemonitor --terminal
```

![The terminal version](../images/terminal-overview.png)

It shows one database at a time and needs at least one in `databases.xml`, or the details on the command line. Press `?`
for the keys. These are the ones you'll use most:

| Key | What it does |
|---|---|
| `[` and `]` | Previous and next database |
| Tab | Switches between the overview and sessions |
| Up, Down, Enter | Picks a session and opens it |
| `r` | Starts and stops recording |
| `t` | Tries again with a database that has stopped |
| `+` and `-` | Changes the refresh interval |
| Space | Pauses the display |
| `q` | Quits |

A bigger terminal gets you a better chart. At 120 columns by 35 rows, the wait events fit beside it. If the chart looks
like gibberish, add `--ascii`.

## When something's wrong

**No answer** means the monitor can't reach the database at the moment. It makes three tries, waiting five seconds between
them, and the list on the left shows which try is next. If the database comes back in that time, the chart carries on with
a gap where it was away.

**Stopped** means it's given up, and it won't bother the database again until you ask it to. Have a look at the message,
sort out the problem and click **Try again** for another three tries. You'll find the button on the database's card, on
its own page and in the small window, or you can right-click the database in the list.

If the username, password or connect string needs changing, use **Edit…** instead. It connects again when you save.

A wrong password, a locked account or a missing grant stops it on the first try. Trying a bad password over and over is
a good way to get an account locked.

**The chart is empty but it says Connected.** The database may just be idle. The first reading also needs a second one to
compare with, so give it a few seconds.

**The Sessions tab says it's turned off.** See [the Sessions view](configuration.md#the-sessions-view).

**You need more detail.** Start it with `-debug` and the full error is printed in the terminal.
