# AnyDB

A small Java Swing utility app for converting CSV and SQL between PostgreSQL and other formats.

## Requirements

- JDK 11 or newer
- A graphical desktop session for Swing (GUI only)
- Maven is optional

## Build and run without Maven

AnyDB has no external runtime dependencies, so you can compile and launch it directly with the JDK. From this directory:

```sh
mkdir -p build/classes
javac --release 11 -d build/classes $(find src/main/java -name '*.java')
java -cp build/classes anydb.Main
```

To run the smoke checks the same way:

```sh
javac --release 11 -cp build/classes -d build/classes src/test/java/anydb/SmokeTest.java
java -cp build/classes anydb.SmokeTest
```

## CLI

Run AnyDB with one conversion option. Input and output default to stdin/stdout; use `-i` and `-o` for files. `--help` lists all options.

```sh
java -cp build/classes anydb.Main --csv-to-postgres -i people.csv --table public.people -o people.sql
java -cp build/classes anydb.Main --postgres-to-csv -i insert-script.sql -o people.csv
java -cp build/classes anydb.Main --mysql-to-postgres -i mysql.sql -o postgres.sql
java -cp build/classes anydb.Main --postgres-to-mysql -i postgres.sql -o mysql.sql
```

## Optional Maven workflow

Maven is still available for its build lifecycle and packaged executable JAR:

```sh
mvn clean package
java -jar target/anydb-1.0.0.jar --help
mvn exec:java
```

Running `mvn exec:java` without arguments opens the GUI; with arguments it runs the CLI.

## Included utilities

- **CSV ↔ PostgreSQL SQL**: convert CSV to a PostgreSQL `CREATE TABLE` and `INSERT` script, or extract CSV rows from PostgreSQL `INSERT` statements. Reverse conversion expects explicit column lists and simple `VALUES` expressions. `NULL` is represented as an empty CSV field.
- **MySQL ↔ PostgreSQL SQL**: switch direction with the direction button. Conversions are best-effort text conversions, not full SQL parsing or guaranteed schema/data migrations; review warnings and output before use.
- **Utilities**: quote a PostgreSQL identifier.
- **Vim-style navigation**: starts in NORMAL mode. `j`/`k` move focus, `h`/`l` switch tabs, `i` or `Enter` starts editing/activates a control, `Esc` returns to NORMAL mode, and `?` opens the key help. In INSERT mode, normal typing is passed through to the focused component.

## License

This project is licensed under the GNU General Public License, version 3 or (at your option) any later version. See [LICENSE](LICENSE) for the full text.

## Important limitations

- AnyDB no longer connects to databases or stores database credentials. Conversions operate on local files or SQL text.
- CSV values are imported as text in generated PostgreSQL SQL. Adjust column types and constraints when needed.
- PostgreSQL-to-CSV conversion reads explicit `INSERT INTO ... (columns) VALUES (...)` statements; it does not execute SQL or query a database. Unsupported SQL expressions should be reviewed and may not translate into CSV as expected.
- Both SQL conversion directions are best-effort. Review generated SQL and test against a backup or staging database before using it.
# AnyDB
# AnyDB
