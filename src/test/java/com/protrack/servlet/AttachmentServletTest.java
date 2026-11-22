package com.protrack.servlet;

import com.protrack.exception.AppException;
import com.protrack.model.Role;
import com.protrack.model.TaskAttachment;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.service.AttachmentService;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class AttachmentServletTest {

    private AttachmentService mockAttachmentService;
    private AttachmentServlet servlet;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private HttpSession session;

    @TempDir
    Path tempDir;

    @BeforeEach
    public void setUp() {
        System.setProperty("protrack.upload.dir", tempDir.toString());
        mockAttachmentService = mock(AttachmentService.class);
        servlet = new AttachmentServlet(mockAttachmentService);

        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);

        when(request.getSession(false)).thenReturn(session);
    }

    @Test
    @DisplayName("Verify attachment download sets X-Content-Type-Options nosniff, RFC 6266 Content-Disposition and derived MIME type")
    public void testDownloadResponseSecurityHeaders() throws ServletException, IOException, AppException {
        User user = UserFactory.createUser(1, "Admin", "admin@protrack.com", "hash", Role.ADMIN, "ACTIVE");
        when(session.getAttribute("currentUser")).thenReturn(user);
        when(request.getServletPath()).thenReturn("/attachment/download");
        when(request.getParameter("id")).thenReturn("5");

        // Create dummy file inside upload dir
        Path uploadFile = tempDir.resolve("task-10-contract.pdf");
        Files.writeString(uploadFile, "%PDF-1.4 test file content");

        TaskAttachment att = new TaskAttachment(5, 10, 1, "My Contract.pdf", "task-10-contract.pdf", Files.size(uploadFile), "application/octet-stream", null);
        when(mockAttachmentService.getAttachmentById(eq(5), eq(user))).thenReturn(att);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ServletOutputStream sos = new ServletOutputStream() {
            @Override
            public boolean isReady() { return true; }
            @Override
            public void setWriteListener(WriteListener writeListener) {}
            @Override
            public void write(int b) { baos.write(b); }
        };
        when(response.getOutputStream()).thenReturn(sos);

        servlet.doGet(request, response);

        verify(response).setHeader("X-Content-Type-Options", "nosniff");
        // Must derive safe content-type from file extension, not trusting the DB's client-supplied octet-stream
        verify(response).setContentType("application/pdf");
        verify(response).setHeader(eq("Content-Disposition"), contains("attachment; filename*=UTF-8''My%20Contract.pdf"));
        verify(response).setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
    }

    @Test
    @DisplayName("Verify path traversal stored in DB fails download with 403 Forbidden")
    public void testDownloadRejectsPathTraversalFromDatabase() throws ServletException, IOException, AppException {
        User user = UserFactory.createUser(1, "Admin", "admin@protrack.com", "hash", Role.ADMIN, "ACTIVE");
        when(session.getAttribute("currentUser")).thenReturn(user);
        when(request.getServletPath()).thenReturn("/attachment/download");
        when(request.getParameter("id")).thenReturn("6");

        TaskAttachment att = new TaskAttachment(6, 10, 1, "passwd", "../../etc/passwd", 100L, "text/plain", null);
        when(mockAttachmentService.getAttachmentById(eq(6), eq(user))).thenReturn(att);

        servlet.doGet(request, response);

        verify(response).sendError(eq(HttpServletResponse.SC_FORBIDDEN), contains("Path traversal detected"));
        verify(response, never()).getOutputStream();
    }
}
