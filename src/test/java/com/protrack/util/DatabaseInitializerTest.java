package com.protrack.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DatabaseInitializerTest {

    @Test
    @DisplayName("Should report failure (return false) when any SQL statement fails execution")
    void testInitializerReportsFailureOnStatementError() throws Exception {
        Connection mockConn = mock(Connection.class);
        Statement mockStmt = mock(Statement.class);
        when(mockConn.createStatement()).thenReturn(mockStmt);

        // Statement 1 succeeds, Statement 2 fails with SQLException
        when(mockStmt.execute("CREATE TABLE test_table (id INT PRIMARY KEY)")).thenReturn(false);
        when(mockStmt.execute("INSERT INTO test_table VALUES (1)")).thenThrow(new SQLException("Syntax error or constraint failure"));

        String sqlScript = "CREATE TABLE test_table (id INT PRIMARY KEY);\n" +
                "INSERT INTO test_table VALUES (1);";
        InputStream in = new ByteArrayInputStream(sqlScript.getBytes(StandardCharsets.UTF_8));

        boolean result = DatabaseInitializer.initializeDatabase(mockConn, in);
        assertFalse(result, "DatabaseInitializer must return false when at least one SQL statement fails");
    }

    @Test
    @DisplayName("Should report success when all SQL statements succeed")
    void testInitializerReportsSuccessWhenAllStatementsSucceed() throws Exception {
        Connection mockConn = mock(Connection.class);
        Statement mockStmt = mock(Statement.class);
        when(mockConn.createStatement()).thenReturn(mockStmt);

        String sqlScript = "CREATE TABLE ok_table (id INT);\nINSERT INTO ok_table VALUES (1);";
        InputStream in = new ByteArrayInputStream(sqlScript.getBytes(StandardCharsets.UTF_8));

        boolean result = DatabaseInitializer.initializeDatabase(mockConn, in);
        assertTrue(result, "DatabaseInitializer must return true when all SQL statements succeed");
        verify(mockStmt, times(2)).execute(anyString());
    }

    @Test
    @DisplayName("Should robustly handle semicolons inside string literals without splitting")
    void testHandlesSemicolonInsideStringLiterals() throws Exception {
        String sql = "INSERT INTO settings (key, value) VALUES ('banner', 'Welcome; Please check out; Thank you!');\n" +
                "SELECT * FROM settings WHERE note = 'abc;def' AND x = 1;";

        List<String> statements = DatabaseInitializer.splitSqlStatements(new StringReader(sql));

        assertEquals(2, statements.size(), "Should have exactly 2 statements despite semicolons in string literals");
        assertTrue(statements.get(0).contains("Welcome; Please check out; Thank you!"));
        assertTrue(statements.get(1).contains("abc;def"));
    }
}
