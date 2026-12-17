package science.atlarge.graphalytics.umbra.algorithms.wcc;

import org.apache.commons.lang.NotImplementedException;
import science.atlarge.graphalytics.umbra.UmbraComputation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class WeaklyConnectedComponentsComputation extends UmbraComputation {
    private final boolean usingKey;
    private final String outputPath;

    public WeaklyConnectedComponentsComputation(Statement statement, boolean usingKey, String outputPath) {
        super(statement);
        this.usingKey = usingKey;
        this.outputPath = outputPath;
    }

    @Override
    public void cleanup() throws SQLException {
        statement.executeUpdate("DROP TABLE IF EXISTS wcc");
        statement.executeUpdate("DROP TABLE IF EXISTS wcc_next");
    }

    public void computeTrad() throws SQLException {
        LOG.info(String.format("Processing starts at: %d", System.currentTimeMillis()));

        statement.executeUpdate("CREATE TABLE wcc(id BIGINT, prev BIGINT, curr BIGINT)");
        statement.executeUpdate("INSERT INTO wcc SELECT id AS id, id AS prev, id AS curr FROM v");
        while (true) {
            statement.executeUpdate("CREATE TABLE wcc_next(id BIGINT, prev BIGINT, curr BIGINT)");
            statement.executeUpdate("INSERT INTO wcc_next " +
                    "SELECT" +
                    "    self.id,\n" +
                    "    any_value(self.curr) AS prev,\n" +
                    "    COALESCE(MIN(neighbour.curr), any_value(self.curr)) AS curr\n" +
                    "FROM wcc self\n" +
                    "LEFT JOIN u ON (self.id = u.source)\n" +
                    "LEFT JOIN wcc neighbour ON (u.target = neighbour.id AND neighbour.curr < self.curr)\n" +
                    "GROUP BY self.id");
            statement.executeUpdate("DROP TABLE wcc");
            statement.executeUpdate("ALTER TABLE wcc_next RENAME TO wcc");
            ResultSet res = statement.executeQuery("SELECT COUNT(*) FROM wcc WHERE curr != prev");
            res.next();
            long count = res.getLong(1);
            res.close();
            if (count == 0) {
                break;
            }
        }

        LOG.info(String.format("Processing ends at: %d", System.currentTimeMillis()));

        // export results
        statement.executeUpdate(String.format("COPY (SELECT id, curr FROM wcc ORDER BY id ASC) TO '%s' (DELIMITER ' ')", outputPath));
    }

    public void computeUsingKey() throws SQLException {
        LOG.info(String.format("Processing starts at: %d", System.currentTimeMillis()));

        statement.executeUpdate(
            "CREATE TABLE wcc AS\n" +
            "WITH RECURSIVE wcc(id, comp) USING KEY (id) AS (\n" +
            "    SELECT init.id, init.id AS comp FROM v AS init\n" +
            "    UNION ALL RECURRING\n" +
            "    SELECT\n" +
            "        neighbour.id,\n" +
            "        MIN(self.comp) AS comp\n" +
            "    FROM wcc self -- note: only the nodes that got an update in the previous iteration\n" +
            "    JOIN u ON (self.id = u.source)\n" +
            "    JOIN recurring neighbour ON (u.target = neighbour.id\n" +
            "                                 AND self.comp < neighbour.comp)\n" +
            "    GROUP BY neighbour.id\n" +
            ")\n" +
            "TABLE wcc");

        LOG.info(String.format("Processing ends at: %d", System.currentTimeMillis()));

        // export results
        statement.executeUpdate(String.format("COPY (SELECT id, comp FROM wcc ORDER BY id ASC) TO '%s' (DELIMITER ' ')", outputPath));
    }

    @Override
    public void compute() throws SQLException {
        if (usingKey) {
            computeUsingKey();
        } else {
            computeTrad();
        }
    }

}
