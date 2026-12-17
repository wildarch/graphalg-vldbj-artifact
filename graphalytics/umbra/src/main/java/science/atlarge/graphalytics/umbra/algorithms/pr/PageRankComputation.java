package science.atlarge.graphalytics.umbra.algorithms.pr;

import science.atlarge.graphalytics.umbra.UmbraComputation;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

public class PageRankComputation extends UmbraComputation {

    protected int maxIterations;
    protected double dampingFactor;
    private final String outputPath;

    public PageRankComputation(Statement statement, int maxIterations, double dampingFactor, String outputPath) {
        super(statement);
        this.maxIterations = maxIterations;
        this.dampingFactor = dampingFactor;
        this.outputPath = outputPath;
    }

    @Override
    public void cleanup() throws SQLException {
        statement.executeUpdate("DROP TABLE IF EXISTS dangling");
        statement.executeUpdate("DROP TABLE IF EXISTS out_degree");
        statement.executeUpdate("DROP TABLE IF EXISTS pr");
        statement.executeUpdate("DROP TABLE IF EXISTS pr_next");
    }

    @Override
    public void compute() throws SQLException {
        LOG.info(String.format("Processing starts at: %d", System.currentTimeMillis()));

        ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM v");
        resultSet.next();
        long prN = resultSet.getLong(1);
        double prTeleport = (1 - dampingFactor)/ prN;
        double redistributionFactor = dampingFactor / prN;

        statement.executeUpdate(
                "CREATE TABLE dangling AS\n" +
                "SELECT id\n" +
                "FROM v\n" +
                "WHERE NOT EXISTS (SELECT 1 FROM e WHERE source = id)");

        statement.executeUpdate(
                "CREATE TABLE out_degree AS\n" +
                "SELECT source AS  id, COUNT(*) AS degree\n" +
                "FROM e\n" +
                "GROUP BY source");

        PreparedStatement prInit = statement.getConnection().prepareStatement(
                "CREATE TABLE pr AS\n" +
                "SELECT id, CAST(1.0/? AS DOUBLE PRECISION) AS value\n" +
                "FROM v\n");
        prInit.setLong(1, prN);
        prInit.executeUpdate();

        for (int i = 0; i < maxIterations; i++) {
            PreparedStatement redistStmt = statement.getConnection().prepareStatement(
                "SELECT coalesce(? * SUM(pr.value), 0)\n" +
                "FROM dangling\n" +
                "JOIN pr USING (id)\n");
            redistStmt.setDouble(1, redistributionFactor);
            ResultSet res = redistStmt.executeQuery();
            res.next();
            double redist = res.getDouble(1);

            PreparedStatement nextStmt = statement.getConnection().prepareStatement(
                "CREATE TABLE pr_next AS\n" +
                "SELECT\n" +
                "    v.id AS id,\n" +
                "      (? + (? * SUM(coalesce(pr.value / out_degree.degree, 0))) + ?) AS value\n" +
                "FROM v\n" +
                "LEFT OUTER JOIN e ON (e.target = v.id)\n" +
                "LEFT OUTER JOIN pr ON (pr.id = e.source)\n" +
                "LEFT OUTER JOIN out_degree ON (pr.id = out_degree.id)\n" +
                "GROUP BY v.id\n");
            nextStmt.setDouble(1, prTeleport);
            nextStmt.setDouble(2, dampingFactor);
            nextStmt.setDouble(3, redist);
            nextStmt.executeUpdate();

            statement.executeUpdate("DROP TABLE pr");
            statement.executeUpdate("ALTER TABLE pr_next RENAME TO pr");
        }

        LOG.info(String.format("Processing ends at: %d", System.currentTimeMillis()));

        // export results
        statement.executeUpdate(String.format("COPY (SELECT * FROM pr ORDER BY id ASC) TO '%s' (DELIMITER ' ')", outputPath));
    }
}
