package com.protrack.util;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DEVELOPMENT AND SEED UTILITY ONLY:
 * Automatically runs database.sql to initialize or reset the database schema.
 * WARNING: This script drops and recreates schema tables. NEVER run against production databases.
 */
public class DatabaseInitializer {

    private DatabaseInitializer() {
        // Utility tool - prevent instantiation
    }

    /**
     * Splits SQL script stream into individual executable statements, robustly ignoring
     * semicolons within single quotes, double quotes, and comments.
     */
    public static List<String> splitSqlStatements(Reader reader) throws IOException {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBlockComment = false;

        BufferedReader br = (reader instanceof BufferedReader) ? (BufferedReader) reader : new BufferedReader(reader);
        String line;

        while ((line = br.readLine()) != null) {
            String trimmed = line.trim();

            // Skip comment-only lines when not inside quotes or block comments
            if (!inSingleQuote && !inDoubleQuote && !inBlockComment) {
                if (trimmed.startsWith("--") || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                    continue;
                }
            }

            int len = line.length();
            for (int i = 0; i < len; i++) {
                char c = line.charAt(i);
                char next = (i + 1 < len) ? line.charAt(i + 1) : '\0';

                if (inBlockComment) {
                    if (c == '*' && next == '/') {
                        inBlockComment = false;
                        i++;
                    }
                    continue;
                }

                if (inSingleQuote) {
                    current.append(c);
                    if (c == '\'') {
                        if (next == '\'') {
                            current.append(next);
                            i++;
                        } else if (i > 0 && line.charAt(i - 1) == '\\') {
                            // escaped quote
                        } else {
                            inSingleQuote = false;
                        }
                    }
                    continue;
                }

                if (inDoubleQuote) {
                    current.append(c);
                    if (c == '"') {
                        if (next == '"') {
                            current.append(next);
                            i++;
                        } else if (i > 0 && line.charAt(i - 1) == '\\') {
                            // escaped quote
                        } else {
                            inDoubleQuote = false;
                        }
                    }
                    continue;
                }

                // Check for comment starts outside quotes
                if (c == '-' && next == '-') {
                    break; // rest of line is comment
                }
                if (c == '#') {
                    break;
                }
                if (c == '/' && next == '*') {
                    inBlockComment = true;
                    i++;
                    continue;
                }

                if (c == '\'') {
                    inSingleQuote = true;
                    current.append(c);
                    continue;
                }
                if (c == '"') {
                    inDoubleQuote = true;
                    current.append(c);
                    continue;
                }

                if (c == ';') {
                    String stmt = current.toString().trim();
                    if (!stmt.isEmpty()) {
                        statements.add(stmt);
                    }
                    current.setLength(0);
                    continue;
                }

                current.append(c);
            }
            current.append('\n');
        }

        String remaining = current.toString().trim();
        if (!remaining.isEmpty()) {
            statements.add(remaining);
        }

        return statements;
    }

    /**
     * Executes the SQL script from the given input stream using the provided database connection.
     * Returns true only if all statements execute successfully without errors.
     */
    public static boolean initializeDatabase(Connection conn, InputStream in) {
        if (conn == null || in == null) {
            System.err.println("[DatabaseInitializer] ERROR: Connection or InputStream is null.");
            return false;
        }

        int executedStatements = 0;
        int failedStatements = 0;

        try (Statement stmt = conn.createStatement();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {

            List<String> statements = splitSqlStatements(reader);

            for (String sql : statements) {
                if (sql.isBlank()) {
                    continue;
                }
                try {
                    stmt.execute(sql);
                    executedStatements++;
                } catch (SQLException e) {
                    failedStatements++;
                    System.err.println("[DatabaseInitializer] ERROR executing statement: " + e.getMessage());
                    System.err.println("[DatabaseInitializer] Failing SQL statement:\n" + sql);
                }
            }

            if (failedStatements > 0) {
                System.err.println("[DatabaseInitializer] FAILED: " + failedStatements +
                        " statement(s) failed out of " + (executedStatements + failedStatements) + ".");
                return false;
            }

            System.out.println("[DatabaseInitializer] SUCCESS: Executed " + executedStatements + " SQL statements.");
            return true;
        } catch (Exception e) {
            System.err.println("[DatabaseInitializer] Fatal initialization failure: " + e.getMessage());
            return false;
        }
    }

    /**
     * Executes database.sql using the provided connection.
     */
    public static boolean initializeDatabase(Connection conn) {
        InputStream in = DatabaseInitializer.class.getClassLoader().getResourceAsStream("database.sql");
        if (in == null) {
            File sqlFile = new File("src/main/resources/database.sql");
            if (sqlFile.exists()) {
                try {
                    in = new FileInputStream(sqlFile);
                } catch (Exception e) {
                    System.err.println("[DatabaseInitializer] Error opening src/main/resources/database.sql: " + e.getMessage());
                }
            }
        }

        if (in == null) {
            System.err.println("[DatabaseInitializer] ERROR: database.sql not found on classpath or filesystem.");
            return false;
        }

        return initializeDatabase(conn, in);
    }

    /**
     * Main setup execution connecting via DBConnection.
     */
    public static boolean initializeDatabase() {
        System.out.println("=================================================");
        System.out.println(" ProTrack - Automated Database Schema Setup");
        System.out.println(" WARNING: For development / seed setup only.");
        System.out.println("=================================================");

        if (!DBConnection.testConnection()) {
            System.err.println("[DatabaseInitializer] ERROR: Could not connect to MySQL server.");
            return false;
        }

        try (Connection conn = DBConnection.getConnection()) {
            return initializeDatabase(conn);
        } catch (Exception e) {
            System.err.println("[DatabaseInitializer] Connection failure: " + e.getMessage());
            return false;
        }
    }

    public static void main(String[] args) {
        boolean ok = initializeDatabase();
        if (!ok) {
            System.err.println("[DatabaseInitializer] Database initialization completed with errors. Exiting non-zero.");
            System.exit(1);
        }
        System.out.println("[DatabaseInitializer] Database initialization completed successfully.");
        System.exit(0);
    }
}
