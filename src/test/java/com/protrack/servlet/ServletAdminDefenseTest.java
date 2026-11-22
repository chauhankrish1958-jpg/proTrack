package com.protrack.servlet;

import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

public class ServletAdminDefenseTest {

    @Test
    @DisplayName("UserServlet enforces ADMIN role check in servlet layer as defense in depth")
    void testUserServletAdminDefenseInDepth() throws Exception {
        UserServlet servlet = new UserServlet();
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);

        when(request.getSession(false)).thenReturn(session);
        // Non-admin user (e.g. PROJECT_MANAGER)
        User pm = UserFactory.createUser(2, "PM", "pm@test.com", "hash", Role.PROJECT_MANAGER, "ACTIVE");
        when(session.getAttribute("currentUser")).thenReturn(pm);

        servlet.doGet(request, response);
        verify(response).sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied: Administrator role required.");

        reset(response);
        servlet.doPost(request, response);
        verify(response).sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied: Administrator role required.");
    }

    @Test
    @DisplayName("SettingsServlet enforces ADMIN role check in servlet layer as defense in depth")
    void testSettingsServletAdminDefenseInDepth() throws Exception {
        SettingsServlet servlet = new SettingsServlet();
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        HttpSession session = mock(HttpSession.class);

        when(request.getSession(false)).thenReturn(session);
        // Non-admin user (e.g. TEAM_MEMBER)
        User member = UserFactory.createUser(3, "Member", "m@test.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(session.getAttribute("currentUser")).thenReturn(member);

        servlet.doGet(request, response);
        verify(response).sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied: Administrator role required.");

        reset(response);
        servlet.doPost(request, response);
        verify(response).sendError(HttpServletResponse.SC_FORBIDDEN, "Access Denied: Administrator role required.");
    }
}
