package com.protrack.servlet;

import com.protrack.exception.AppException;
import com.protrack.model.Project;
import com.protrack.model.Role;
import com.protrack.model.Task;
import com.protrack.model.TaskPriority;
import com.protrack.model.TaskStatus;
import com.protrack.model.User;
import com.protrack.service.ProjectService;
import com.protrack.service.TaskService;
import com.protrack.service.UserService;
import com.protrack.util.DateUtil;
import com.protrack.util.ValidationUtil;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.Date;
import java.util.List;

/**
 * Servlet handling task CRUD, assignment, status progression, and filtering.
 */
@WebServlet(name = "TaskServlet", urlPatterns = {
        "/manager/tasks",
        "/member/tasks"
})
public class TaskServlet extends HttpServlet {

    private final Gson gson = new Gson();
    private final TaskService taskService;
    private final ProjectService projectService;
    private final UserService userService;

    public TaskServlet() {
        this.taskService = new TaskService();
        this.projectService = new ProjectService();
        this.userService = new UserService();
    }

    public TaskServlet(TaskService taskService, ProjectService projectService, UserService userService) {
        this.taskService = taskService;
        this.projectService = projectService;
        this.userService = userService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        HttpSession session = request.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("currentUser") : null;
        if (currentUser == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        String uri = request.getRequestURI();

        if (uri.contains("/manager/tasks")) {
            String query = request.getParameter("q");
            int projectId = ValidationUtil.parsePositiveInt(request.getParameter("projectId"), 0);
            int assignedTo = ValidationUtil.parsePositiveInt(request.getParameter("assignedTo"), 0);
            String statusParam = request.getParameter("status");
            String priorityParam = request.getParameter("priority");

            TaskStatus status = (statusParam != null && !statusParam.isEmpty() && !"ALL".equalsIgnoreCase(statusParam))
                    ? TaskStatus.fromString(statusParam) : null;
            TaskPriority priority = (priorityParam != null && !priorityParam.isEmpty() && !"ALL".equalsIgnoreCase(priorityParam))
                    ? TaskPriority.fromString(priorityParam) : null;

            List<Task> tasks;
            if (currentUser.getRole() == Role.PROJECT_MANAGER) {
                if (projectId > 0) {
                    try {
                        Project p = projectService.getProjectById(projectId);
                        if (p.getManagerId() != currentUser.getId()) {
                            tasks = java.util.Collections.emptyList();
                        } else {
                            tasks = taskService.searchTasks(query, projectId, assignedTo > 0 ? assignedTo : null, status, priority, currentUser.getId());
                        }
                    } catch (AppException e) {
                        tasks = java.util.Collections.emptyList();
                    }
                } else {
                    tasks = taskService.searchTasks(query, null, assignedTo > 0 ? assignedTo : null, status, priority, currentUser.getId());
                }
            } else {
                tasks = taskService.searchTasks(query, projectId > 0 ? projectId : null,
                        assignedTo > 0 ? assignedTo : null, status, priority, null);
            }

            List<Project> managedProjects = (currentUser.getRole() == Role.ADMIN)
                    ? projectService.getAllProjects()
                    : projectService.getProjectsByManager(currentUser.getId());

            List<User> teamMembers = userService.getUsersByRole(Role.TEAM_MEMBER);

            request.setAttribute("tasks", tasks);
            request.setAttribute("projects", managedProjects);
            request.setAttribute("teamMembers", teamMembers);
            request.setAttribute("searchQuery", query != null ? query.trim() : "");
            request.setAttribute("selectedProject", projectId);
            request.setAttribute("selectedAssignee", assignedTo);
            request.setAttribute("selectedStatus", statusParam != null ? statusParam : "ALL");
            request.setAttribute("selectedPriority", priorityParam != null ? priorityParam : "ALL");
            request.setAttribute("allStatuses", TaskStatus.values());
            request.setAttribute("allPriorities", TaskPriority.values());

            request.getRequestDispatcher("/WEB-INF/views/manager/tasks.jsp").forward(request, response);
        } else {
            // Member view
            String statusParam = request.getParameter("status");
            String priorityParam = request.getParameter("priority");

            List<Task> tasks = taskService.getTasksByMemberAndFilters(currentUser.getId(), statusParam, priorityParam);

            request.setAttribute("tasks", tasks);
            request.setAttribute("selectedStatus", statusParam != null ? statusParam : "ALL");
            request.setAttribute("selectedPriority", priorityParam != null ? priorityParam : "ALL");
            request.setAttribute("allStatuses", TaskStatus.values());
            request.setAttribute("allPriorities", TaskPriority.values());

            request.getRequestDispatcher("/WEB-INF/views/member/tasks.jsp").forward(request, response);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        HttpSession session = request.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("currentUser") : null;
        if (currentUser == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        Integer actorUserId = currentUser.getId();
        Role userRole = currentUser.getRole();

        boolean isAjax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"))
                || "true".equalsIgnoreCase(request.getParameter("ajax"));

        // Redirect target based on role to prevent unauthorized URL redirect
        String redirectTarget = (userRole == Role.TEAM_MEMBER)
                ? request.getContextPath() + "/member/tasks"
                : request.getContextPath() + "/manager/tasks";

        String action = request.getParameter("action");
        if (action == null) action = "create";

        try {
            switch (action) {
                case "create" -> {
                    // Security: Only Admins and Project Managers can create tasks
                    if (userRole == Role.TEAM_MEMBER) {
                        throw new com.protrack.exception.UnauthorizedAccessException(
                                "Access Denied: Team members are not permitted to create tasks.");
                    }

                    int projectId = ValidationUtil.parsePositiveInt(request.getParameter("projectId"), 0);

                    // If Project Manager, verify project ownership
                    if (userRole == Role.PROJECT_MANAGER) {
                        Project proj = projectService.getProjectById(projectId);
                        if (proj.getManagerId() != currentUser.getId()) {
                            throw new com.protrack.exception.UnauthorizedAccessException(
                                    "Access Denied: You can only create tasks for projects assigned to you.");
                        }
                    }

                    String title = request.getParameter("title");
                    String description = request.getParameter("description");
                    int assignedTo = ValidationUtil.parsePositiveInt(request.getParameter("assignedTo"), 0);
                    String priorityStr = request.getParameter("priority");
                    String statusStr = request.getParameter("status");
                    String startDateParam = request.getParameter("startDate");
                    String dueDateParam = request.getParameter("dueDate");
                    Date startDate = DateUtil.parseSqlDate(startDateParam);
                    Date dueDate = DateUtil.parseSqlDate(dueDateParam);

                    if (startDateParam != null && !startDateParam.trim().isEmpty() && startDate == null) {
                        throw new AppException("Invalid date format (expected yyyy-MM-dd)");
                    }
                    if (dueDateParam != null && !dueDateParam.trim().isEmpty() && dueDate == null) {
                        throw new AppException("Invalid date format (expected yyyy-MM-dd)");
                    }

                    TaskPriority priority = TaskPriority.fromString(priorityStr);
                    TaskStatus status = TaskStatus.fromString(statusStr);

                    Double estimatedHours = null;
                    String estStr = request.getParameter("estimatedHours");
                    if (estStr != null && !estStr.trim().isEmpty()) {
                        try {
                            estimatedHours = Double.parseDouble(estStr.trim());
                        } catch (NumberFormatException e) {
                            throw new AppException("Invalid format for estimated hours (numeric value required).");
                        }
                    }

                    Task created = taskService.createTask(title, description, projectId,
                            assignedTo > 0 ? assignedTo : null, priority, status, startDate, dueDate, estimatedHours, actorUserId);
                    session.setAttribute("flash_success", "Task \"" + created.getTaskTitle() + "\" created successfully.");
                }
                case "update" -> {
                    // Security: Only Admins and Project Managers can modify task definitions
                    if (userRole == Role.TEAM_MEMBER) {
                        throw new com.protrack.exception.UnauthorizedAccessException(
                                "Access Denied: Team members are not permitted to edit task definitions.");
                    }

                    int taskId = ValidationUtil.parsePositiveInt(request.getParameter("taskId"), 0);
                    Task existing = taskService.getTaskById(taskId);
                    int projectId = ValidationUtil.parsePositiveInt(request.getParameter("projectId"), 0);

                    // If Project Manager, verify project ownership of BOTH existing and new project
                    if (userRole == Role.PROJECT_MANAGER) {
                        Project currentProj = projectService.getProjectById(existing.getProjectId());
                        if (currentProj.getManagerId() != currentUser.getId()) {
                            throw new com.protrack.exception.UnauthorizedAccessException(
                                    "Access Denied: You can only edit tasks for projects assigned to you.");
                        }
                        Project targetProj = projectService.getProjectById(projectId);
                        if (targetProj.getManagerId() != currentUser.getId()) {
                            throw new com.protrack.exception.UnauthorizedAccessException(
                                    "Access Denied: You cannot move a task to a project you do not manage.");
                        }
                    }

                    String title = request.getParameter("title");
                    String description = request.getParameter("description");
                    int assignedTo = ValidationUtil.parsePositiveInt(request.getParameter("assignedTo"), 0);
                    String priorityStr = request.getParameter("priority");
                    String statusStr = request.getParameter("status");
                    String startDateParam = request.getParameter("startDate");
                    String dueDateParam = request.getParameter("dueDate");
                    Date startDate = DateUtil.parseSqlDate(startDateParam);
                    Date dueDate = DateUtil.parseSqlDate(dueDateParam);

                    if (startDateParam != null && !startDateParam.trim().isEmpty() && startDate == null) {
                        throw new AppException("Invalid date format (expected yyyy-MM-dd)");
                    }
                    if (dueDateParam != null && !dueDateParam.trim().isEmpty() && dueDate == null) {
                        throw new AppException("Invalid date format (expected yyyy-MM-dd)");
                    }

                    TaskPriority priority = TaskPriority.fromString(priorityStr);
                    TaskStatus status = TaskStatus.fromString(statusStr);

                    Double estimatedHours = null;
                    String estStr = request.getParameter("estimatedHours");
                    if (estStr != null && !estStr.trim().isEmpty()) {
                        try {
                            estimatedHours = Double.parseDouble(estStr.trim());
                        } catch (NumberFormatException e) {
                            throw new AppException("Invalid format for estimated hours (numeric value required).");
                        }
                    }

                    taskService.updateTask(taskId, title, description, projectId,
                            assignedTo > 0 ? assignedTo : null, priority, status, startDate, dueDate, estimatedHours, actorUserId);
                    session.setAttribute("flash_success", "Task details updated successfully.");
                }
                case "logTime" -> {
                    int taskId = ValidationUtil.parsePositiveInt(request.getParameter("taskId"), 0);
                    String hoursStr = request.getParameter("hours");
                    if (hoursStr == null || hoursStr.trim().isEmpty()) {
                        throw new AppException("Hours logged is required.");
                    }
                    double hours;
                    try {
                        hours = Double.parseDouble(hoursStr.trim());
                    } catch (NumberFormatException e) {
                        throw new AppException("Invalid hours format (numeric value required).");
                    }
                    String dateParam = request.getParameter("logDate");
                    Date logDate = DateUtil.parseSqlDate(dateParam);
                    if (dateParam != null && !dateParam.trim().isEmpty() && logDate == null) {
                        throw new AppException("Invalid log date format (expected yyyy-MM-dd).");
                    }
                    String desc = request.getParameter("description");

                    taskService.logTimeWithRoleCheck(taskId, hours, logDate, desc, currentUser);

                    if (isAjax) {
                        response.setContentType("application/json");
                        response.setCharacterEncoding("UTF-8");
                        JsonObject json = new JsonObject();
                        json.addProperty("success", true);
                        json.addProperty("message", "Successfully logged " + String.format("%.2f", hours) + " hours.");
                        json.addProperty("taskId", taskId);
                        response.getWriter().write(gson.toJson(json));
                        return;
                    }

                    session.setAttribute("flash_success", "Successfully logged " + String.format("%.2f", hours) + " hours.");
                }
                case "updateStatus" -> {
                    int taskId = ValidationUtil.parsePositiveInt(request.getParameter("taskId"), 0);
                    String statusStr = request.getParameter("status");
                    TaskStatus newStatus = TaskStatus.fromString(statusStr);

                    // Security: Verifies ownership for TEAM_MEMBER (can only change their own assigned task)
                    taskService.updateTaskStatusWithRoleCheck(taskId, newStatus, currentUser);

                    if (isAjax) {
                        response.setContentType("application/json");
                        response.setCharacterEncoding("UTF-8");
                        JsonObject json = new JsonObject();
                        json.addProperty("success", true);
                        json.addProperty("message", "Task status updated to " + newStatus.getLabel() + ".");
                        json.addProperty("taskId", taskId);
                        json.addProperty("status", newStatus.name());
                        response.getWriter().write(gson.toJson(json));
                        return;
                    }

                    session.setAttribute("flash_success", "Task status updated to " + newStatus.getLabel() + ".");
                }
                case "delete" -> {
                    // Security: Only Admins and Project Managers can delete tasks
                    if (userRole == Role.TEAM_MEMBER) {
                        throw new com.protrack.exception.UnauthorizedAccessException(
                                "Access Denied: Team members are not permitted to delete tasks.");
                    }

                    int taskId = ValidationUtil.parsePositiveInt(request.getParameter("taskId"), 0);
                    Task existing = taskService.getTaskById(taskId);

                    if (userRole == Role.PROJECT_MANAGER) {
                        Project proj = projectService.getProjectById(existing.getProjectId());
                        if (proj.getManagerId() != currentUser.getId()) {
                            throw new com.protrack.exception.UnauthorizedAccessException(
                                     "Access Denied: You can only delete tasks for projects assigned to you.");
                        }
                    }

                    taskService.deleteTask(taskId, actorUserId);
                    session.setAttribute("flash_success", "Task deleted successfully.");
                }
                default -> session.setAttribute("flash_error", "Unknown action: " + action);
            }
        } catch (com.protrack.exception.UnauthorizedAccessException e) {
            if (isAjax) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                JsonObject json = new JsonObject();
                json.addProperty("success", false);
                json.addProperty("error", e.getMessage());
                response.getWriter().write(gson.toJson(json));
                return;
            }
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            request.setAttribute("errorMessage", e.getMessage());
            request.getRequestDispatcher("/WEB-INF/views/error/403.jsp").forward(request, response);
            return;
        } catch (AppException e) {
            if (isAjax) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                JsonObject json = new JsonObject();
                json.addProperty("success", false);
                json.addProperty("error", e.getMessage());
                response.getWriter().write(gson.toJson(json));
                return;
            }
            session.setAttribute("flash_error", e.getMessage());
        } catch (Exception e) {
            getServletContext().log("Unexpected error in TaskServlet", e);
            if (isAjax) {
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                JsonObject json = new JsonObject();
                json.addProperty("success", false);
                json.addProperty("error", "An unexpected system error occurred. Please try again.");
                response.getWriter().write(gson.toJson(json));
                return;
            }
            session.setAttribute("flash_error", "An unexpected system error occurred. Please try again.");
        }

        response.sendRedirect(redirectTarget);
    }
}
