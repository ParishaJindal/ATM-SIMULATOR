package com.atm.labs.jdbc;

import com.atm.labs.collections.Student;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LAB 43-46: ResultSetMetaData and DatabaseMetaData.
 * Inspects column count/names/types via ResultSetMetaData and database engine,
 * driver details, and catalog tables via DatabaseMetaData.
 */
public class MetadataDemo {

    public static class MetadataSnapshot {
        public final String dbProductName;
        public final String dbProductVersion;
        public final String driverName;
        public final String driverVersion;
        public final List<String> tables;
        public final int columnCount;
        public final Map<String, String> columnsWithTypes;

        public MetadataSnapshot(String dbProductName, String dbProductVersion, String driverName,
                                String driverVersion, List<String> tables, int columnCount,
                                Map<String, String> columnsWithTypes) {
            this.dbProductName = dbProductName;
            this.dbProductVersion = dbProductVersion;
            this.driverName = driverName;
            this.driverVersion = driverVersion;
            this.tables = tables;
            this.columnCount = columnCount;
            this.columnsWithTypes = columnsWithTypes;
        }
    }

    public static MetadataSnapshot inspectMetadata(Connection conn) throws SQLException {
        LabDatabaseHelper.ensureLabStudentsTable(conn);

        DatabaseMetaData dbMeta = conn.getMetaData();
        String product = dbMeta.getDatabaseProductName();
        String productVersion = dbMeta.getDatabaseProductVersion();
        String driver = dbMeta.getDriverName();
        String driverVersion = dbMeta.getDriverVersion();

        List<String> tables = new ArrayList<>();
        try (ResultSet rsTables = dbMeta.getTables(conn.getCatalog(), null, "%", new String[]{"TABLE"})) {
            while (rsTables.next()) {
                tables.add(rsTables.getString("TABLE_NAME"));
            }
        }

        Map<String, String> columns = new LinkedHashMap<>();
        int colCount = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT student_id, name, course, marks FROM lab_students");
             ResultSet rs = ps.executeQuery()) {
            ResultSetMetaData rsMeta = rs.getMetaData();
            colCount = rsMeta.getColumnCount();
            for (int i = 1; i <= colCount; i++) {
                columns.put(rsMeta.getColumnName(i), rsMeta.getColumnTypeName(i));
            }
        }

        return new MetadataSnapshot(product, productVersion, driver, driverVersion, tables, colCount, columns);
    }

    public static void main(String[] args) throws SQLException {
        System.out.println("=== LAB 43-46: ResultSetMetaData & DatabaseMetaData ===");
        try (Connection conn = LabDatabaseHelper.getConnection()) {
            LabDatabaseHelper.clearLabStudentsTable(conn);
            PreparedStatementDemo.insertPrepared(conn, new Student(501, "Riya Gupta", 90.0, "Java 21"));

            MetadataSnapshot snap = inspectMetadata(conn);
            System.out.println("Database Product : " + snap.dbProductName + " " + snap.dbProductVersion);
            System.out.println("JDBC Driver      : " + snap.driverName + " " + snap.driverVersion);
            System.out.println("Discovered Tables: " + snap.tables);
            System.out.println("ResultSet Columns (" + snap.columnCount + "):");
            snap.columnsWithTypes.forEach((col, type) -> System.out.println("  - " + col + " : " + type));
        }
    }
}
