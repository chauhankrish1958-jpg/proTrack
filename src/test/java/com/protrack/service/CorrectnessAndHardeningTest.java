package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.ProjectDAO;
import com.protrack.dao.SettingsDAO;
import com.protrack.dao.TaskDAO;
import com.protrack.dao.UserDAO;
import com.protrack.exception.AppException;
import com.protrack.model.Role;
import com.protrack.model.Task;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.util.ValidationUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class CorrectnessAndHardeningTest {

    private TaskDAO mockTaskDAO;
    private ActivityDAO mockActivityDAO;
    private UserDAO mockUserDAO;
    private ProjectDAO mockProjectDAO;
    private TaskService taskService;
    private SettingsDAO mockSettingsDAO;
    private SettingsService settingsService;

    @BeforeEach
    public void setup() {
        mockTaskDAO = mock(TaskDAO.class);
        mockActivityDAO = mock(ActivityDAO.class);
        mockUserDAO = mock(UserDAO.class);
        mockProjectDAO = mock(ProjectDAO.class);
        taskService = new TaskService(mockTaskDAO, mockActivityDAO, mockUserDAO, mockProjectDAO);

        mockSettingsDAO = mock(SettingsDAO.class);
        settingsService = new SettingsService(mockSettingsDAO, mockActivityDAO);
    }

    @Test
    @DisplayName("TaskService.logTimeWithRoleCheck rejects NaN, Infinity, and hours < 0.25")
    void testLogTimeRejectsNonFiniteAndOutOfRangeHours() {
        User admin = UserFactory.createUser(1, "Admin", "admin@protrack.com", "hash", Role.ADMIN, "ACTIVE");

        AppException exNaN = assertThrows(AppException.class, () ->
                taskService.logTimeWithRoleCheck(1, Double.NaN, new Date(System.currentTimeMillis()), "NaN hours", admin));
        assertTrue(exNaN.getMessage().contains("0.25 and 24 hours"));

        AppException exInf = assertThrows(AppException.class, () ->
                taskService.logTimeWithRoleCheck(1, Double.POSITIVE_INFINITY, new Date(System.currentTimeMillis()), "Inf hours", admin));
        assertTrue(exInf.getMessage().contains("0.25 and 24 hours"));

        AppException exTooSmall = assertThrows(AppException.class, () ->
                taskService.logTimeWithRoleCheck(1, 0.1, new Date(System.currentTimeMillis()), "0.1 hours", admin));
        assertTrue(exTooSmall.getMessage().contains("0.25 and 24 hours"));
    }

    @Test
    @DisplayName("TaskService updateTask rejects NaN and Infinity for estimatedHours")
    void testUpdateTaskRejectsNonFiniteEstimatedHours() {
        Task task = new Task();
        task.setId(10);
        when(mockTaskDAO.findById(10)).thenReturn(Optional.of(task));

        assertThrows(AppException.class, () ->
                taskService.updateTask(10, "Valid Title", "Desc", 1, null, null, null, null, Date.valueOf("2026-12-31"), Double.NaN, 1));

        assertThrows(AppException.class, () ->
                taskService.updateTask(10, "Valid Title", "Desc", 1, null, null, null, null, Date.valueOf("2026-12-31"), Double.POSITIVE_INFINITY, 1));
    }

    @Test
    @DisplayName("SettingsService validates app_name, company_name, task_default_due_days, notification_banner")
    void testSettingsServiceValidation() {
        when(mockSettingsDAO.setSetting(anyString(), anyString(), any())).thenReturn(true);

        // app_name validation
        assertThrows(AppException.class, () -> settingsService.updateSetting("app_name", "", "desc", 1));
        assertThrows(AppException.class, () -> settingsService.updateSetting("app_name", "a".repeat(101), "desc", 1));
        assertDoesNotThrow(() -> settingsService.updateSetting("app_name", "Valid App Name", "desc", 1));

        // company_name validation
        assertThrows(AppException.class, () -> settingsService.updateSetting("company_name", "", "desc", 1));
        assertThrows(AppException.class, () -> settingsService.updateSetting("company_name", "c".repeat(101), "desc", 1));
        assertDoesNotThrow(() -> settingsService.updateSetting("company_name", "Acme Corp", "desc", 1));

        // task_default_due_days validation
        assertThrows(AppException.class, () -> settingsService.updateSetting("task_default_due_days", "0", "desc", 1));
        assertThrows(AppException.class, () -> settingsService.updateSetting("task_default_due_days", "366", "desc", 1));
        assertThrows(AppException.class, () -> settingsService.updateSetting("task_default_due_days", "not_a_number", "desc", 1));
        assertDoesNotThrow(() -> settingsService.updateSetting("task_default_due_days", "14", "desc", 1));

        // notification_banner validation
        assertThrows(AppException.class, () -> settingsService.updateSetting("notification_banner", "x".repeat(501), "desc", 1));
        assertDoesNotThrow(() -> settingsService.updateSetting("notification_banner", "Valid banner text", "desc", 1));
    }

    @Test
    @DisplayName("Role.fromStringStrict strictly parses valid roles and rejects invalid input")
    void testRoleFromStringStrict() {
        assertEquals(Role.ADMIN, Role.fromStringStrict("ADMIN"));
        assertEquals(Role.PROJECT_MANAGER, Role.fromStringStrict("project_manager"));
        assertEquals(Role.TEAM_MEMBER, Role.fromStringStrict("TEAM_MEMBER"));

        assertThrows(IllegalArgumentException.class, () -> Role.fromStringStrict("INVALID_ROLE"));
        assertThrows(IllegalArgumentException.class, () -> Role.fromStringStrict(""));
        assertThrows(IllegalArgumentException.class, () -> Role.fromStringStrict(null));
    }

    @Test
    @DisplayName("ValidationUtil.escapeLikePattern escapes %, _, and \\")
    void testLikeWildcardEscaping() {
        assertEquals("test\\%one", ValidationUtil.escapeLikePattern("test%one"));
        assertEquals("test\\_two", ValidationUtil.escapeLikePattern("test_two"));
        assertEquals("test\\\\three", ValidationUtil.escapeLikePattern("test\\three"));
        assertEquals("100\\%\\_done\\\\ok", ValidationUtil.escapeLikePattern("100%_done\\ok"));
        assertEquals("normal text", ValidationUtil.escapeLikePattern("normal text"));
    }
}
