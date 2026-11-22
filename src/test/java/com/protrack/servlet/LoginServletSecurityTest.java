package com.protrack.servlet;

import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.service.AuthService;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class LoginServletSecurityTest {

    private LoginServlet servlet;
    private AuthService mockAuthService;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private HttpSession session;
    private RequestDispatcher dispatcher;

    @BeforeEach
    public void setUp() {
        mockAuthService = mock(AuthService.class);
        servlet = new LoginServlet(mockAuthService);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        dispatcher = mock(RequestDispatcher.class);

        when(request.getContextPath()).thenReturn("/protrack");
        when(request.getRequestDispatcher(anyString())).thenReturn(dispatcher);
        when(request.getSession(true)).thenReturn(session);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
    }

    @Test
    @DisplayName("Successful login stores User copy in session with null password")
    public void testSessionUserHasNullPassword() throws Exception {
        String email = "test@protrack.com";
        String password = "password123";
        String hash = "$2a$12$someSecureModernBcryptHashValueExampleHere1234567890";

        User authenticatedUser = UserFactory.createUser(10, "Test User", email, hash, Role.TEAM_MEMBER, "ACTIVE");
        when(request.getParameter("email")).thenReturn(email);
        when(request.getParameter("password")).thenReturn(password);
        when(mockAuthService.authenticate(email, password)).thenReturn(authenticatedUser);

        servlet.doPost(request, response);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(session).setAttribute(eq("currentUser"), userCaptor.capture());

        User sessionUser = userCaptor.getValue();
        assertNotNull(sessionUser, "Session user must not be null");
        assertNull(sessionUser.getPassword(), "Session user must NOT have a password hash stored");
        assertEquals(email, sessionUser.getEmail());
    }
}
