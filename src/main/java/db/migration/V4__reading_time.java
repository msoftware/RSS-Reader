package db.migration;

import de.example.reader.process.ReadingTime;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Berechnet die Lesezeit (FA-E.7.1) für Artikel, die vor Meilenstein E2 gespeichert wurden. */
public class V4__reading_time extends BaseJavaMigration {

    private static final int BATCH = 500;

    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        long after = 0;
        while (true) {
            int rows = 0;
            try (PreparedStatement select = connection.prepareStatement(
                    "select id, content from article where id > ? order by id fetch first " + BATCH + " rows only");
                 PreparedStatement update = connection.prepareStatement(
                         "update article set reading_time_minutes = ? where id = ?")) {
                select.setLong(1, after);
                try (ResultSet rs = select.executeQuery()) {
                    while (rs.next()) {
                        rows++;
                        after = rs.getLong(1);
                        Integer minutes = ReadingTime.ofHtml(rs.getString(2));
                        if (minutes != null) {
                            update.setInt(1, minutes);
                            update.setLong(2, after);
                            update.addBatch();
                        }
                    }
                }
                update.executeBatch();
            }
            if (rows < BATCH) {
                return;
            }
        }
    }
}
