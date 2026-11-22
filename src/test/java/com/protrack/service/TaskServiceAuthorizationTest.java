package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.ProjectDAO;
import com.protrack.dao.TaskDAO;
import com.protrack.dao.UserDAO;
import com.protrack.exception.AppException;
import com.protrack.exception.UnauthorizedAccessException;
import com.protrack.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class TaskServiceAuthorizationTest {

    private TaskDAO taskDAO;
    private ProjectDAO projectDAO;
    private UserDAO userDAO;
    private ActivityDAO activityDAO;
    private TaskService taskService;

    private User ownerPM;
    private User nonOwnerPM;
    private User admin;
    private User member;
    private Task testTask;
    private Project ownedProject;

    @BeforeEach
    public void setUp() {
        taskDAO = mock(TaskDAO.class);
        projectDAO = mock(ProjectDAO.class);
        userDAO = mock(UserDAO.class);
        activityDAO = mock(ActivityDAO.class);
        taskService = new TaskService(taskDAO, activityDAO, userDAO, projectDAO);

        ownerPM = UserFactory.createUser(2, "Owner PM", "owner@protrack.com", "hash", Role.PROJECT_MANAGER, "ACTIVE");
        nonOwnerPM = UserFactory.createUser(3, "Non-Owner PM", "rogue@protrack.com", "hash", Role.PROJECT_MANAGER, "ACTIVE");
        admin = UserFactory.createUser(1, "System Admin", "admin@protrack.com", "hash", Role.ADMIN, "ACTIVE");
        member = UserFactory.createUser(4, "Dev Alex", "alex@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");

        ownedProject = new Project(10, "Target Project", "Desc", Date.valueOf("2026-01-01"), Date.valueOf("2026-12-31"), 2, "IN_PROGRESS");
        testTask = new Task(100, "Fix Bug", "Desc", 10, 4, TaskPriority.HIGH, TaskStatus.TODO, Date.valueOf("2026-01-01"), Date.valueOf("2026-02-01"), 2, 10.0, 0.0);

        when(taskDAO.findById(100)).thenReturn(Optional.of(testTask));
        when(projectDAO.findById(10)).thenReturn(Optional.of(ownedProject));
    }

    @Test
    @DisplayName("Non-owner PM is rejected with UnauthorizedAccessException when updating task status")
    public void testNonOwnerPMRejectedOnStatusUpdate() {
        assertThrows(UnauthorizedAccessException.class, () -> {
            taskService.updateTaskStatusWithRoleCheck(100, TaskStatus.IN_PROGRESS, nonOwnerPM);
        });

        verify(taskDAO, never()).updateStatus(anyInt(), any(TaskStatus.class));
    }

    @Test
    @DisplayName("Owner PM is allowed to update task status in their managed project")
    public void testOwnerPMAllowedOnStatusUpdate() throws AppException {
        when(taskDAO.updateStatus(100, TaskStatus.IN_PROGRESS)).thenReturn(true);

        assertDoesNotThrow(() -> {
            taskService.updateTaskStatusWithRoleCheck(100, TaskStatus.IN_PROGRESS, ownerPM);
        });

        verify(taskDAO).updateStatus(100, TaskStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("Admin is allowed to update task status on any project")
    public void testAdminAllowedOnStatusUpdate() throws AppException {
        when(taskDAO.updateStatus(100, TaskStatus.COMPLETED)).thenReturn(true);

        assertDoesNotThrow(() -> {
            taskService.updateTaskStatusWithRoleCheck(100, TaskStatus.COMPLETED, admin);
        });

        verify(taskDAO).updateStatus(100, TaskStatus.COMPLETED);
    }

    @Test
    @DisplayName("Non-owner PM is rejected with UnauthorizedAccessException when deleting task in service layer")
    public void testNonOwnerPMRejectedOnDeleteTask() {
        assertThrows(UnauthorizedAccessException.class, () -> {
            taskService.deleteTask(100, nonOwnerPM);
        });

        verify(taskDAO, never()).deleteById(anyInt());
    }

    @Test
    @DisplayName("Non-owner PM is rejected with UnauthorizedAccessException when updating task in service layer")
    public void testNonOwnerPMRejectedOnUpdateTask() {
        assertThrows(UnauthorizedAccessException.class, () -> {
            taskService.updateTask(100, "Updated Title", "Desc", 10, 4, TaskPriority.HIGH, TaskStatus.IN_PROGRESS,
                    Date.valueOf("2026-01-01"), Date.valueOf("2026-02-01"), 10.0, nonOwnerPM);
        });

        verify(taskDAO, never()).update(any(Task.class));
    }
}
