package com.protrack.servlet;

import com.protrack.model.ActivityLog;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.service.ActivityService;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ActivityServletScopingTest {

    private ActivityServlet servlet;
    private ActivityService mockActivityService;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private HttpSession session;
    private RequestDispatcher dispatcher;

    @BeforeEach
    public void setUp() {
        mockActivityService = mock(ActivityService.class);
        servlet = new ActivityServlet(mockActivityService);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        dispatcher = mock(RequestDispatcher.class);

        when(request.getContextPath()).thenReturn("/protrack");
        when(request.getRequestDispatcher(anyString())).thenReturn(dispatcher);
    }

    @Test
    @DisplayName("Unauthenticated request to /activity redirects to /login")
    public void testUnauthenticatedRedirectsToLogin() throws Exception {
        when(request.getSession(false)).thenReturn(null);

        servlet.doGet(request, response);

        verify(response).sendRedirect("/protrack/login");
        verify(mockActivityService, never()).getRecentActivities(any(User.class), anyInt(), anyInt());
    }

    @Test
    @DisplayName("Admin user passes Admin User object to scoped ActivityService")
    public void testAdminRequestsScopedActivities() throws Exception {
        User admin = UserFactory.createUser(1, "Admin User", "admin@protrack.com", null, Role.ADMIN, "ACTIVE");
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("currentUser")).thenReturn(admin);
        when(mockActivityService.getRecentActivities(eq(admin), eq(50), anyInt())).thenReturn(Collections.emptyList());

        servlet.doGet(request, response);

        verify(mockActivityService).getRecentActivities(eq(admin), eq(50), anyInt());
        verify(dispatcher).forward(request, response);
    }

    @Test
    @DisplayName("Project Manager passes PM User object to scoped ActivityService")
    public void testPmRequestsScopedActivities() throws Exception {
        User pm = UserFactory.createUser(2, "PM User", "pm@protrack.com", null, Role.PROJECT_MANAGER, "ACTIVE");
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("currentUser")).thenReturn(pm);
        when(mockActivityService.getRecentActivities(eq(pm), eq(50), anyInt())).thenReturn(Collections.emptyList());

        servlet.doGet(request, response);

        verify(mockActivityService).getRecentActivities(eq(pm), eq(50), anyInt());
        verify(dispatcher).forward(request, response);
    }

    @Test
    @DisplayName("Team Member passes Member User object to scoped ActivityService")
    public void testMemberRequestsScopedActivities() throws Exception {
        User member = UserFactory.createUser(3, "Member User", "member@protrack.com", null, Role.TEAM_MEMBER, "ACTIVE");
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("currentUser")).thenReturn(member);
        when(mockActivityService.getRecentActivities(eq(member), eq(50), anyInt())).thenReturn(Collections.emptyList());

        servlet.doGet(request, response);

        verify(mockActivityService).getRecentActivities(eq(member), eq(50), anyInt());
        verify(dispatcher).forward(request, response);
    }
}
