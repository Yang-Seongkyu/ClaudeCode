package db.mysql;

/**
 * The MySQL / TiDB twin of {@link db.migration.V3__Add_missing_user_columns}: the same Java migration,
 * found by Flyway under the mysql profile's location (classpath:db/mysql). It changes nothing on a
 * database built by V1, which already has both columns.
 */
public class V3__Add_missing_user_columns extends db.migration.V3__Add_missing_user_columns {
}
