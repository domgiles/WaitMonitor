# Database Time Monitor guide

Database Time Monitor shows you what your Oracle databases are spending their time on, a couple of seconds after it
happens. Point it at a database and you get a chart of the sessions that are working or waiting, coloured by what
they're waiting for.

![Three databases in one window](images/all-databases.png)

| Guide | What's in it |
|---|---|
| [Installing it](installation.md) | Java, the download, starting it, and moving to a newer version |
| [Setting up your databases](configuration.md) | The database account, adding databases, passwords, Oracle Cloud wallets and the configuration file |
| [Using it](using.md) | Reading the charts, looking at sessions and SQL, the small window, recording and terminal mode |

If you're in a hurry: install Java 17, unzip the download, run `dbtimemonitor` from its `bin` directory and click
**Add database…**.

The databases in the screenshots are made up, so don't read too much into the numbers.
