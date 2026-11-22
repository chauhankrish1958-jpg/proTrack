package com.protrack.servlet;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.SettingsDAO;
import com.protrack.dao.UserDAO;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.service.AuthService;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class RegisterServletTest {

    private UserDAO mockUserDAO;
    private ActivityDAO mockActivityDAO;
    private SettingsDAO mockSettingsDAO;
    private AuthService authService;
    private RegisterServlet registerServlet;

    private HttpServletRequest request;
    private HttpServletResponse response;
    private HttpSession session;
    private RequestDispatcher dispatcher;

    @BeforeEach
    public void setup() {
        mockUserDAO = mock(UserDAO.class);
        mockActivityDAO = mock(ActivityDAO.class);
        mockSettingsDAO = mock(SettingsDAO.class);
        when(mockSettingsDAO.getSetting(eq("allow_user_registration"), anyString())).thenReturn("true");

        authService = new AuthService(mockUserDAO, mockActivityDAO, mockSettingsDAO);
        registerServlet = new RegisterServlet(authService);

        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        dispatcher = mock(RequestDispatcher.class);

        when(request.getSession(true)).thenReturn(session);
        when(request.getContextPath()).thenReturn("/protrack");
        when(request.getRequestDispatcher(anyString())).thenReturn(dispatcher);
    }

    @Test
    @DisplayName("Servlet-level test: posting role=ADMIN must be ignored and always save user as TEAM_MEMBER")
    public void testPostRoleAdminAlwaysYieldsTeamMember() throws Exception {
        when(request.getParameter("fullName")).thenReturn("Attacker");
        when(request.getParameter("email")).thenReturn("attacker@test.com");
        when(request.getParameter("password")).thenReturn("Password123#");
        when(request.getParameter("confirmPassword")).thenReturn("Password123#");
        when(request.getParameter("role")).thenReturn("ADMIN");

        when(mockUserDAO.emailExists("attacker@test.com", null)).thenReturn(false);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        when(mockUserDAO.save(userCaptor.capture())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(101);
            return u;
        });

        registerServlet.doPost(request, response);

        verify(mockUserDAO).save(any(User.class));
        assertEquals(Role.TEAM_MEMBER, userCaptor.getValue().getRole(),
                "Public self-registration must ALWAYS assign Role.TEAM_MEMBER even if role=ADMIN was sent in request");
    }

    @Test
    @DisplayName("Servlet-level test: posting role=PROJECT_MANAGER must be ignored and always save user as TEAM_MEMBER")
    public void testPostRoleProjectManagerAlwaysYieldsTeamMember() throws Exception {
        when(request.getParameter("fullName")).thenReturn("PM Wannabe");
        when(request.getParameter("email")).thenReturn("pm@test.com");
        when(request.getParameter("password")).thenReturn("Password123#");
        when(request.getParameter("confirmPassword")).thenReturn("Password123#");
        when(request.getParameter("role")).thenReturn("PROJECT_MANAGER");

        when(mockUserDAO.emailExists("pm@test.com", null)).thenReturn(false);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        when(mockUserDAO.save(userCaptor.capture())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(102);
            return u;
        });

        registerServlet.doPost(request, response);

        verify(mockUserDAO).save(any(User.class));
        assertEquals(Role.TEAM_MEMBER, userCaptor.getValue().getRole(),
                "Public self-registration must ALWAYS assign Role.TEAM_MEMBER even if role=PROJECT_MANAGER was sent");
    }
}
