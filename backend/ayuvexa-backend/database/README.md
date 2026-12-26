# Set up the database by hand

**You normally do not need this.** The application creates and updates its tables itself at every start (Flyway).
Use `setup_database.sql` when a database administrator wants to see or run the SQL first.

1. Create an empty PostgreSQL 16 database, and the user the application will sign in with:

   ```sql
   CREATE USER mlm_app WITH PASSWORD 'choose-a-strong-one';
   CREATE DATABASE mlm OWNER mlm_app;
   ```

2. Run the script **as that user**, so that it owns the tables and the application can update them later:

   ```
   psql -v ON_ERROR_STOP=1 -h HOST -U mlm_app -d mlm -f setup_database.sql
   ```

   In pgAdmin or DBeaver, connect as that user, open the file and run all of it as a script.

3. Start the application. It finds the record the script left, runs nothing again, and creates the first administrator
   from `ADMIN_USERNAME` and `ADMIN_PASSWORD`.

The script refuses a database that already has tables, and undoes everything if a statement fails.
**It is only for a new database.** Later migrations are run by the application.

There is no demo data in it. For a **test** server only, `src/main/resources/db/local/R__demo_data.sql` can be run
afterwards. Never run that on production: it creates the administrator `ADMIN` with the password `12345`.

## After adding a migration

Write the file again; a test fails until you do:

```
mvn test -Dtest=SetupScriptTest -Dsetup.write=true
```
