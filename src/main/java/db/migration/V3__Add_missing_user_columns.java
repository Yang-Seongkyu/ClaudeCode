package db.migration;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Adds users.grade and users.job_title when they are missing.
 *
 * <p>A database made before Flyway is baselined at V1 without running V1, on the assumption
 * that it already has V1's tables. That holds only if the app ran after PR 9 (직급·직책), when
 * Hibernate added these two columns. An older database lacks them, so the app would then
 * stop with "missing column [grade]". This migration fills that gap and does nothing on a
 * database that already has the columns (every database made by V1, for one).
 *
 * <p>Written in Java, not SQL, because "ADD COLUMN IF NOT EXISTS" is not portable (MySQL lacks it).
 */
public class V3__Add_missing_user_columns extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        Set<String> columns = columnsOf(connection, "users");
        try (Statement statement = connection.createStatement()) {
            if (!columns.contains("grade")) {
                statement.execute("ALTER TABLE users ADD COLUMN grade VARCHAR(30)");
            }
            if (!columns.contains("job_title")) {
                statement.execute("ALTER TABLE users ADD COLUMN job_title VARCHAR(50)");
            }
        }
    }

    /** Lower-case column names of a table, read from an empty query so any database can answer. */
    private static Set<String> columnsOf(Connection connection, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        try (Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT * FROM " + table + " WHERE 1 = 0")) {
            ResultSetMetaData meta = rows.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                names.add(meta.getColumnName(i).toLowerCase(Locale.ROOT));
            }
        }
        return names;
    }
}
