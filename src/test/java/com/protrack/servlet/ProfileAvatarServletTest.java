package com.protrack.servlet;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.UserDAO;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.service.UserService;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class ProfileAvatarServletTest {

    private ProfileAvatarServlet servlet;
    private UserService mockUserService;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private HttpSession session;

    private static final String VALID_PNG_BASE64 =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    @BeforeEach
    public void setUp() {
        mockUserService = mock(UserService.class);
        servlet = new ProfileAvatarServlet(mockUserService);
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);

        when(request.getContextPath()).thenReturn("/protrack");
    }

    @Test
    @DisplayName("GET /profile/avatar without authentication requires login")
    public void testUnauthenticatedRequestRequiresLogin() throws Exception {
        when(request.getSession(false)).thenReturn(null);

        servlet.doGet(request, response);

        verify(response).sendRedirect("/protrack/login");
        verify(mockUserService, never()).getProfilePicture(anyInt());
    }

    @Test
    @DisplayName("GET /profile/avatar for authenticated user serves avatar bytes with security headers")
    public void testAuthenticatedUserServesAvatarBytes() throws Exception {
        User user = UserFactory.createUser(42, "Avatar User", "avatar@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("currentUser")).thenReturn(user);
        when(mockUserService.getProfilePicture(42)).thenReturn(Optional.of(VALID_PNG_BASE64));

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ServletOutputStream servletOutputStream = new ServletOutputStream() {
            @Override
            public boolean isReady() { return true; }
            @Override
            public void setWriteListener(WriteListener writeListener) {}
            @Override
            public void write(int b) { baos.write(b); }
            @Override
            public void write(byte[] b, int off, int len) { baos.write(b, off, len); }
        };
        when(response.getOutputStream()).thenReturn(servletOutputStream);

        servlet.doGet(request, response);

        verify(response).setHeader("X-Content-Type-Options", "nosniff");
        verify(response).setHeader(eq("Cache-Control"), contains("private"));
        verify(response).setContentType("image/png");

        byte[] rawExpected = Base64.getDecoder().decode(VALID_PNG_BASE64.substring("data:image/png;base64,".length()));
        assertArrayEquals(rawExpected, baos.toByteArray());
    }

    @Test
    @DisplayName("GET /profile/avatar when user has no avatar returns 404")
    public void testUserWithNoAvatarReturns404() throws Exception {
        User user = UserFactory.createUser(42, "No Avatar User", "noavatar@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(request.getSession(false)).thenReturn(session);
        when(session.getAttribute("currentUser")).thenReturn(user);
        when(mockUserService.getProfilePicture(42)).thenReturn(Optional.empty());

        servlet.doGet(request, response);

        verify(response).sendError(eq(HttpServletResponse.SC_NOT_FOUND), anyString());
    }
}
