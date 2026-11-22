package com.protrack.servlet;

import com.protrack.model.ActivityLog;
import com.protrack.service.ActivityService;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

/**
 * Audit trail and system activity feed viewer.
 */
@WebServlet(name = "ActivityServlet", urlPatterns = {"/activity"})
public class ActivityServlet extends HttpServlet {

    private final ActivityService activityService;

    public ActivityServlet() {
        this(new ActivityService());
    }

    public ActivityServlet(ActivityService activityService) {
        this.activityService = activityService;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        jakarta.servlet.http.HttpSession session = request.getSession(false);
        com.protrack.model.User currentUser = (session != null) ? (com.protrack.model.User) session.getAttribute("currentUser") : null;
        if (currentUser == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        int limit = 50;
        int offset = 0;
        String offsetParam = request.getParameter("offset");
        if (offsetParam != null && !offsetParam.trim().isEmpty()) {
            try {
                offset = Math.max(0, Integer.parseInt(offsetParam.trim()));
            } catch (NumberFormatException ignored) {}
        }

        List<ActivityLog> activities = activityService.getRecentActivities(currentUser, limit, offset);
        request.setAttribute("activities", activities);

        request.getRequestDispatcher("/WEB-INF/views/activity.jsp").forward(request, response);
    }
}
