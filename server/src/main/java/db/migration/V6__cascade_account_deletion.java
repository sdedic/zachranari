package db.migration;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Flyway migration that makes account-owned rows cascade on account deletion in H2 and PostgreSQL.
 * Existing foreign-key names are discovered before constraints are replaced.
 */
public class V6__cascade_account_deletion extends BaseJavaMigration {
    /**
     * Replaces the four account-ownership foreign keys using database metadata.
     * @param context Flyway connection context
     * @throws SQLException if an expected account foreign key is missing/ambiguous or constraint replacement fails
     */
    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        var metadata = connection.getMetaData();
        String schema = connection.getSchema();
        var foreignKeys = new ArrayList<ForeignKey>();
        for (String name : List.of("persistent_logins", "account_tokens", "email_confirmations_outbox", "account_profiles")) {
            String table = metadata.storesUpperCaseIdentifiers() ? name.toUpperCase(Locale.ROOT) : name;
            var matches = new ArrayList<ForeignKey>();
            try (var keys = metadata.getImportedKeys(connection.getCatalog(), schema, table)) {
                while (keys.next()) {
                    if ("accounts".equalsIgnoreCase(keys.getString("PKTABLE_NAME"))
                            && "username".equalsIgnoreCase(keys.getString("PKCOLUMN_NAME"))
                            && "username".equalsIgnoreCase(keys.getString("FKCOLUMN_NAME"))) {
                        matches.add(new ForeignKey(table, keys.getString("FK_NAME"),
                            keys.getString("FKCOLUMN_NAME"), keys.getString("PKTABLE_SCHEM"),
                            keys.getString("PKTABLE_NAME"), keys.getString("PKCOLUMN_NAME")));
                    }
                }
            }
            if (matches.size() != 1) {
                throw new SQLException("Expected one username foreign key to accounts in " + table + ", found " + matches.size());
            }
            foreignKeys.add(matches.getFirst());
        }

        // Discover names before changing anything: H2 and PostgreSQL generate different names.
        try (var sql = connection.createStatement()) {
            for (var key : foreignKeys) {
                String table = qualified(schema, key.table());
                sql.executeUpdate("ALTER TABLE " + table + " DROP CONSTRAINT " + quote(key.name()));
                sql.executeUpdate("ALTER TABLE " + table + " ADD CONSTRAINT "
                    + quote(key.table().toLowerCase(Locale.ROOT) + "_username_fkey")
                    + " FOREIGN KEY (" + quote(key.column()) + ") REFERENCES "
                    + qualified(key.parentSchema(), key.parentTable()) + " (" + quote(key.parentColumn())
                    + ") ON DELETE CASCADE");
            }
        }
    }

    private static String qualified(String schema, String table) {
        return schema == null ? quote(table) : quote(schema) + "." + quote(table);
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private record ForeignKey(String table, String name, String column,
                              String parentSchema, String parentTable, String parentColumn) {}
}
