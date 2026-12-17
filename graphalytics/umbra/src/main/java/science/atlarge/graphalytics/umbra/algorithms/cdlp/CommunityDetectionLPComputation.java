package science.atlarge.graphalytics.umbra.algorithms.cdlp;

import science.atlarge.graphalytics.domain.algorithms.CommunityDetectionLPParameters;
import science.atlarge.graphalytics.umbra.UmbraComputation;

import java.sql.SQLException;
import java.sql.Statement;

public class CommunityDetectionLPComputation extends UmbraComputation {

    protected int numIterations;
    private final String outputPath;

    public CommunityDetectionLPComputation(Statement statement, int numIterations, String outputPath) {
        super(statement);
        this.numIterations = numIterations;
        this.outputPath = outputPath;
    }

    @Override
    public void cleanup() throws SQLException {
        statement.executeUpdate("DROP TABLE IF EXISTS cdlp");
    }

    @Override
    public void compute() throws SQLException {
        LOG.info(String.format("Processing starts at: %d", System.currentTimeMillis()));

        statement.executeUpdate(
            "CREATE TABLE cdlp AS\n" +
            "SELECT id AS id, id AS label\n" +
            "FROM v");

        // We select the minimum mode value (the smallest one from the most frequent labels).
        // We use the cdlp table to compute cdlp_new, then throw away the cdlp table.
        for (int i = 0; i < numIterations; i++) {
            statement.executeUpdate(
                "CREATE TABLE cdlp_new AS\n" +
                "SELECT id, label\n" +
                "FROM (\n" +
                "    SELECT\n" +
                "        u.source AS id,\n" +
                "        cdlp.label AS label,\n" +
                "        ROW_NUMBER() OVER (PARTITION BY u.source ORDER BY count(*) DESC, cdlp.label ASC) AS seqnum\n" +
                "    FROM u\n" +
                "    LEFT JOIN cdlp ON (cdlp.id = u.target)\n" +
                "    GROUP BY u.source, cdlp.label\n" +
                ")\n" +
                "WHERE seqnum = 1\n" +
                "ORDER BY id\n");
            statement.executeUpdate("DROP TABLE cdlp");
            statement.executeUpdate("ALTER TABLE cdlp_new RENAME TO cdlp");
        }

        LOG.info(String.format("Processing ends at: %d", System.currentTimeMillis()));

        // export results
        statement.executeUpdate(String.format("COPY (SELECT * FROM cdlp ORDER BY id ASC) TO '%s' (DELIMITER ' ')", outputPath));
    }

}
