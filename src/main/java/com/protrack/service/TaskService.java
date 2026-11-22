package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.ProjectDAO;
import com.protrack.dao.TaskDAO;
import com.protrack.dao.UserDAO;
import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.dao.impl.ProjectDAOImpl;
import com.protrack.dao.impl.TaskDAOImpl;
import com.protrack.dao.impl.UserDAOImpl;
import com.protrack.exception.AppException;
import com.protrack.exception.TaskAssignmentException;
import com.protrack.exception.UnauthorizedAccessException;
import com.protrack.model.Project;
import com.protrack.model.Role;
import com.protrack.model.Task;
import com.protrack.model.TaskPriority;
import com.protrack.model.TaskStatus;
import com.protrack.model.TaskTimeLog;
import com.protrack.model.User;
import com.protrack.util.ValidationUtil;

import java.sql.Date;
import java.util.List;

/**
 * Service managing task creation, assignment, updates and deadline tracking.
 */
public class TaskService {

    private final TaskDAO taskDAO;
    private final ActivityDAO activityDAO;
    private final UserDAO userDAO;
    private final ProjectDAO projectDAO;

    public TaskService() {
        this.taskDAO = new TaskDAOImpl();
        this.activityDAO = new ActivityDAOImpl();
        this.userDAO = new UserDAOImpl();
        this.projectDAO = new ProjectDAOImpl();
    }

    public TaskService(TaskDAO taskDAO, ActivityDAO activityDAO) {
        this(taskDAO, activityDAO, new UserDAOImpl(), new ProjectDAOImpl());
    }

    public TaskService(TaskDAO taskDAO, ActivityDAO activityDAO, UserDAO userDAO, ProjectDAO projectDAO) {
        this.taskDAO = taskDAO;
        this.activityDAO = activityDAO;
        this.userDAO = userDAO;
        this.projectDAO = projectDAO;
    }

    public List<Task> getAllTasks() {
        return taskDAO.findAll();
    }

    public Task getTaskById(int id) throws AppException {
        return taskDAO.findById(id)
                .orElseThrow(() -> new AppException("Task not found with ID: " + id));
    }

    public List<Task> getTasksByProject(int projectId) {
        return taskDAO.findByProjectId(projectId);
    }

    public List<Task> getTasksByMember(int userId) {
        return taskDAO.findByAssignedTo(userId);
    }

    public List<Task> getTasksByMemberAndFilters(int userId, String status, String priority) {
        return taskDAO.findByAssignedToAndFilters(userId, status, priority);
    }

    public List<Task> searchTasks(String query, Integer projectId, Integer assignedTo, TaskStatus status, TaskPriority priority) {
        return taskDAO.searchTasks(query, projectId, assignedTo, status, priority);
    }

    public List<Task> searchTasks(String query, Integer projectId, Integer assignedTo, TaskStatus status, TaskPriority priority, Integer managerId) {
        return taskDAO.searchTasks(query, projectId, assignedTo, status, priority, managerId);
    }

    public List<Task> getOverdueTasksByManager(int managerId) {
        return taskDAO.findOverdueTasksByManager(managerId);
    }

    private void validateAssignee(Integer assignedTo, int projectId) throws AppException {
        if (assignedTo != null && assignedTo > 0) {
            User assignee = userDAO.findById(assignedTo)
                    .orElseThrow(() -> new AppException("Assigned user does not exist."));
            if (!"ACTIVE".equalsIgnoreCase(assignee.getStatus())) {
                throw new AppException("Cannot assign task to an inactive user.");
            }
            if (assignee.getRole() != Role.TEAM_MEMBER) {
                throw new AppException("Tasks can only be assigned to users with the Team Member role.");
            }
            if (!projectDAO.isMemberAssigned(projectId, assignedTo)) {
                throw new AppException("Cannot assign task to a user who is not a member of this project.");
            }
        }
    }

    public Task createTask(String title, String description, int projectId, Integer assignedTo,
                           TaskPriority priority, TaskStatus status, Date startDate, Date dueDate, Integer creatorUserId) throws AppException {
        return createTask(title, description, projectId, assignedTo, priority, status, startDate, dueDate, 0.0, creatorUserId);
    }

    public Task createTask(String title, String description, int projectId, Integer assignedTo,
                           TaskPriority priority, TaskStatus status, Date startDate, Date dueDate,
                           Double estimatedHours, Integer creatorUserId) throws AppException {
        if (!ValidationUtil.isNotEmpty(title)) {
            throw new AppException("Task title is required.");
        }
        String trimmedTitle = title.trim();
        if (trimmedTitle.length() < 2 || trimmedTitle.length() > 150) {
            throw new AppException("Task title must be between 2 and 150 characters.");
        }
        String trimmedDesc = description != null ? description.trim() : "";

        if (projectId <= 0) {
            throw new AppException("A valid project must be selected.");
        }
        if (dueDate == null) {
            throw new AppException("Task due date is required.");
        }
        if (startDate != null && dueDate.before(startDate)) {
            throw new AppException("Due date cannot be before start date.");
        }

        validateAssignee(assignedTo, projectId);

        if (estimatedHours != null) {
            if (!Double.isFinite(estimatedHours) || estimatedHours < 0 || estimatedHours > 9999.0) {
                throw new AppException("Estimated hours must be between 0 and 9999.");
            }
        }
        double est = (estimatedHours != null && estimatedHours > 0) ? estimatedHours : 0.0;

        Task task = new Task(0, trimmedTitle, trimmedDesc, projectId, assignedTo,
                priority != null ? priority : TaskPriority.MEDIUM,
                status != null ? status : TaskStatus.TODO,
                startDate, dueDate, creatorUserId, est, 0.0);

        Task saved = taskDAO.save(task);

        activityDAO.log(creatorUserId, "TASK_CREATE", "Created task: \"" + saved.getTaskTitle() + "\"", "TASK", saved.getId());
        return saved;
    }

    public void updateTask(int taskId, String title, String description, int projectId, Integer assignedTo,
                           TaskPriority priority, TaskStatus status, Date startDate, Date dueDate, Integer actorUserId) throws AppException {
        updateTask(taskId, title, description, projectId, assignedTo, priority, status, startDate, dueDate, null, actorUserId);
    }

    public void updateTask(int taskId, String title, String description, int projectId, Integer assignedTo,
                           TaskPriority priority, TaskStatus status, Date startDate, Date dueDate,
                           Double estimatedHours, User actor) throws AppException {
        if (actor == null) {
            throw new com.protrack.exception.UnauthorizedAccessException("Authentication required.");
        }
        Task existing = getTaskById(taskId);
        if (actor.getRole() == com.protrack.model.Role.TEAM_MEMBER) {
            throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: Team members are not permitted to edit task definitions.");
        } else if (actor.getRole() == com.protrack.model.Role.PROJECT_MANAGER) {
            com.protrack.model.Project currentProj = projectDAO.findById(existing.getProjectId())
                    .orElseThrow(() -> new AppException("Associated project not found."));
            if (currentProj.getManagerId() != actor.getId()) {
                throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: You can only edit tasks for projects assigned to you.");
            }
            com.protrack.model.Project targetProj = projectDAO.findById(projectId)
                    .orElseThrow(() -> new AppException("Target project not found."));
            if (targetProj.getManagerId() != actor.getId()) {
                throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: You cannot move a task to a project you do not manage.");
            }
        } else if (actor.getRole() != com.protrack.model.Role.ADMIN) {
            throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: Unauthorized role.");
        }
        updateTask(taskId, title, description, projectId, assignedTo, priority, status, startDate, dueDate, estimatedHours, actor.getId());
    }

    public void updateTask(int taskId, String title, String description, int projectId, Integer assignedTo,
                           TaskPriority priority, TaskStatus status, Date startDate, Date dueDate,
                           Double estimatedHours, Integer actorUserId) throws AppException {
        Task existing = getTaskById(taskId);

        if (!ValidationUtil.isNotEmpty(title)) {
            throw new AppException("Task title is required.");
        }
        String trimmedTitle = title.trim();
        if (trimmedTitle.length() < 2 || trimmedTitle.length() > 150) {
            throw new AppException("Task title must be between 2 and 150 characters.");
        }
        String trimmedDesc = description != null ? description.trim() : "";

        if (dueDate == null) {
            throw new AppException("Task due date is required.");
        }
        if (startDate != null && dueDate.before(startDate)) {
            throw new AppException("Due date cannot be before start date.");
        }

        validateAssignee(assignedTo, projectId);

        existing.setTaskTitle(trimmedTitle);
        existing.setDescription(trimmedDesc);
        existing.setProjectId(projectId);
        existing.setAssignedTo(assignedTo);
        if (priority != null) existing.setPriority(priority);
        if (status != null) existing.setStatus(status);
        existing.setStartDate(startDate);
        existing.setDueDate(dueDate);
        if (estimatedHours != null) {
            if (!Double.isFinite(estimatedHours) || estimatedHours < 0 || estimatedHours > 9999.0) {
                throw new AppException("Estimated hours must be between 0 and 9999.");
            }
            existing.setEstimatedHours(estimatedHours);
        }

        boolean updated = taskDAO.update(existing);
        if (!updated) {
            throw new AppException("Failed to update task.");
        }

        activityDAO.log(actorUserId, "TASK_UPDATE", "Updated task details for: \"" + existing.getTaskTitle() + "\"", "TASK", taskId);
    }

    public void updateTaskStatusWithRoleCheck(int taskId, TaskStatus newStatus, com.protrack.model.User actor) throws AppException {
        if (actor == null) {
            throw new com.protrack.exception.UnauthorizedAccessException("Authentication required.");
        }
        Task existing = getTaskById(taskId);
        if (actor.getRole() == com.protrack.model.Role.TEAM_MEMBER) {
            if (existing.getAssignedTo() == null || !existing.getAssignedTo().equals(actor.getId())) {
                throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: You can only update the status of tasks assigned directly to you.");
            }
        } else if (actor.getRole() == com.protrack.model.Role.PROJECT_MANAGER) {
            com.protrack.model.Project proj = projectDAO.findById(existing.getProjectId())
                    .orElseThrow(() -> new AppException("Associated project not found."));
            if (proj.getManagerId() != actor.getId()) {
                throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: You can only update the status of tasks in projects you manage.");
            }
        } else if (actor.getRole() != com.protrack.model.Role.ADMIN) {
            throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: Unauthorized role.");
        }
        updateTaskStatus(taskId, newStatus, actor.getId());
    }

    public void updateTaskStatus(int taskId, TaskStatus newStatus, Integer actorUserId) throws AppException {
        Task existing = getTaskById(taskId);

        if (newStatus == null) {
            throw new AppException("Invalid task status.");
        }

        boolean updated = taskDAO.updateStatus(taskId, newStatus);
        if (!updated) {
            throw new AppException("Failed to update task status.");
        }

        activityDAO.log(actorUserId, "TASK_STATUS_UPDATE",
                "Changed status of task \"" + existing.getTaskTitle() + "\" to " + newStatus.getLabel(), "TASK", taskId);
    }

    public void deleteTask(int taskId, User actor) throws AppException {
        if (actor == null) {
            throw new com.protrack.exception.UnauthorizedAccessException("Authentication required.");
        }
        Task existing = getTaskById(taskId);
        if (actor.getRole() == com.protrack.model.Role.TEAM_MEMBER) {
            throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: Team members are not permitted to delete tasks.");
        } else if (actor.getRole() == com.protrack.model.Role.PROJECT_MANAGER) {
            com.protrack.model.Project proj = projectDAO.findById(existing.getProjectId())
                    .orElseThrow(() -> new AppException("Associated project not found."));
            if (proj.getManagerId() != actor.getId()) {
                throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: You can only delete tasks for projects assigned to you.");
            }
        } else if (actor.getRole() != com.protrack.model.Role.ADMIN) {
            throw new com.protrack.exception.UnauthorizedAccessException("Access Denied: Unauthorized role.");
        }
        deleteTask(taskId, actor.getId());
    }

    public void deleteTask(int taskId, Integer actorUserId) throws AppException {
        Task existing = getTaskById(taskId);

        boolean deleted = taskDAO.deleteById(taskId);
        if (!deleted) {
            throw new AppException("Failed to delete task.");
        }

        activityDAO.log(actorUserId, "TASK_DELETE", "Deleted task: \"" + existing.getTaskTitle() + "\"", "TASK", taskId);
    }

    public List<Task> getOverdueTasks(Integer userId) {
        return taskDAO.findOverdueTasks(userId);
    }

    public List<Task> getTasksDueToday(Integer userId) {
        return taskDAO.findTasksDueToday(userId);
    }

    public void logTimeWithRoleCheck(int taskId, double hours, Date logDate, String description, User actor) throws AppException {
        if (actor == null) {
            throw new UnauthorizedAccessException("Authentication required.");
        }
        if (taskId <= 0) {
            throw new AppException("Invalid task identifier.");
        }
        if (!Double.isFinite(hours) || hours < 0.25 || hours > 24.0) {
            throw new AppException("Logged hours must be between 0.25 and 24 hours per entry.");
        }
        Date effectiveDate = (logDate != null) ? logDate : new Date(System.currentTimeMillis());

        Task task = getTaskById(taskId);

        // RBAC validation
        if (actor.getRole() == Role.TEAM_MEMBER) {
            if (task.getAssignedTo() == null || !task.getAssignedTo().equals(actor.getId())) {
                throw new UnauthorizedAccessException("Access Denied: Team members can only log time on tasks assigned directly to them.");
            }
        } else if (actor.getRole() == Role.PROJECT_MANAGER) {
            Project proj = projectDAO.findById(task.getProjectId())
                    .orElseThrow(() -> new AppException("Associated project not found."));
            if (proj.getManagerId() != actor.getId()) {
                throw new UnauthorizedAccessException("Access Denied: You can only log time for tasks in projects you manage.");
            }
        }

        String trimmedDesc = description != null ? description.trim() : "";
        if (trimmedDesc.length() > 255) {
            trimmedDesc = trimmedDesc.substring(0, 255);
        }

        boolean success = taskDAO.logTime(taskId, actor.getId(), hours, effectiveDate, trimmedDesc);
        if (!success) {
            throw new AppException("Failed to record time log entry.");
        }

        activityDAO.log(actor.getId(), "TASK_TIME_LOG",
                "Logged " + String.format("%.2f", hours) + " hrs on task: \"" + task.getTaskTitle() + "\"", "TASK", taskId);
    }

    public List<TaskTimeLog> getTimeLogsForTask(int taskId) {
        return taskDAO.findTimeLogsByTaskId(taskId);
    }

    public List<TaskTimeLog> getTimeLogsForProject(int projectId) {
        return taskDAO.findTimeLogsByProjectId(projectId);
    }
}
