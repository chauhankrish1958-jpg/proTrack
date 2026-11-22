package com.protrack.dao;

import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.model.ActivityLog;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.service.ActivityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ActivityDAOScopingTest {

    private Connection mockConn;
    private PreparedStatement mockPs;
    private ResultSet mockRs;
    private ActivityDAOImpl dao;

    @BeforeEach
    public void setUp() throws SQLException {
        mockConn = mock(Connection.class);
        mockPs = mock(PreparedStatement.class);
        mockRs = mock(ResultSet.class);

        when(mockConn.prepareStatement(anyString())).thenReturn(mockPs);
        when(mockPs.executeQuery()).thenReturn(mockRs);
        when(mockRs.next()).thenReturn(false);

        dao = new ActivityDAOImpl() {
            @Override
            protected Connection getConnection() throws SQLException {
                return mockConn;
            }
        };
    }

    @Test
    @DisplayName("Admin sees all events without scope filter and with LIMIT/OFFSET")
    public void testAdminSeesAllEvents() throws SQLException {
        User admin = UserFactory.createUser(1, "Admin", "admin@protrack.com", null, Role.ADMIN, "ACTIVE");

        dao.findScoped(admin, 50, 0);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockConn).prepareStatement(sqlCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertFalse(sql.contains("manager_id"), "Admin query must not restrict by manager_id");
        assertFalse(sql.contains("project_members"), "Admin query must not restrict by project_members");
        assertTrue(sql.contains("LIMIT ? OFFSET ?") || sql.contains("LIMIT ?"), "Query must contain pagination parameters");

        // Verify limit and offset parameters were set
        verify(mockPs).setInt(1, 50);
        verify(mockPs).setInt(2, 0);
    }

    @Test
    @DisplayName("Project Manager query is scoped in SQL to managed projects, tasks, and own events")
    public void testProjectManagerQueryScopedInSql() throws SQLException {
        User pm = UserFactory.createUser(42, "PM", "pm@protrack.com", null, Role.PROJECT_MANAGER, "ACTIVE");

        dao.findScoped(pm, 20, 10);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockConn).prepareStatement(sqlCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("manager_id = ?") || sql.contains("manager_id=?"),
                "PM query must filter projects managed by PM at the SQL level: " + sql);
        assertTrue(sql.contains("l.user_id = ?") || sql.contains("l.user_id=?"),
                "PM query must include events triggered by the PM: " + sql);
        assertTrue(sql.contains("LIMIT ? OFFSET ?"), "PM query must apply LIMIT and OFFSET at the SQL level");

        // PM id 42 passed to the query parameters
        verify(mockPs, atLeastOnce()).setInt(anyInt(), eq(42));
    }

    @Test
    @DisplayName("Team Member query is scoped in SQL to assigned tasks, member projects, and own events")
    public void testTeamMemberQueryScopedInSql() throws SQLException {
        User member = UserFactory.createUser(99, "Member", "member@protrack.com", null, Role.TEAM_MEMBER, "ACTIVE");

        dao.findScoped(member, 20, 0);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockConn).prepareStatement(sqlCaptor.capture());

        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("project_members") || sql.contains("assigned_to"),
                "Member query must filter projects or tasks where user is assigned at the SQL level: " + sql);
        assertTrue(sql.contains("l.user_id = ?") || sql.contains("l.user_id=?"),
                "Member query must include events triggered by the member: " + sql);
        assertTrue(sql.contains("LIMIT ? OFFSET ?"), "Member query must apply LIMIT and OFFSET at the SQL level");

        // Member id 99 passed to the query parameters
        verify(mockPs, atLeastOnce()).setInt(anyInt(), eq(99));
    }
}
