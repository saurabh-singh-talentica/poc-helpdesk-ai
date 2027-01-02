package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.zip.CRC32;

/**
 * Runs the dated SQL file after V5. Maven packages it under db/ so Flyway
 * does not also discover it as a separate migration before V2.
 */
public class V6__add_ticket_history_remarks extends BaseJavaMigration {
    private final String sql;

    public V6__add_ticket_history_remarks() throws IOException {
        sql = new ClassPathResource("db/V1_02012027_1136__add_ticket_history_remarks.sql")
                .getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    @Override
    public Integer getChecksum() {
        CRC32 checksum = new CRC32();
        checksum.update(sql.getBytes(StandardCharsets.UTF_8));
        return (int) checksum.getValue();
    }

    @Override
    public void migrate(Context context) throws SQLException {
        try (var statement = context.getConnection().createStatement()) {
            statement.execute(sql);
        }
    }
}
