package com.protrack.servlet;

import com.protrack.model.User;
import com.protrack.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Authenticated endpoint serving user profile avatars with security headers.
 * Protects against MIME-sniffing, inlining large base64 payloads into sessions, and unauthorized access.
 */
@WebServlet(name = "ProfileAvatarServlet", urlPatterns = {"/profile/avatar"})
public class ProfileAvatarServlet extends HttpServlet {

    private static final Pattern DATA_URI_PATTERN = Pattern.compile(
            "^data:image/(png|jpeg|webp);base64,(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );

    private final UserService userService;

    public ProfileAvatarServlet() {
        this.userService = new UserService();
    }

    public ProfileAvatarServlet(UserService userService) {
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

        int targetUserId = currentUser.getId();
        String idParam = request.getParameter("id");
        if (idParam != null && !idParam.trim().isEmpty()) {
            try {
                targetUserId = Integer.parseInt(idParam.trim());
            } catch (NumberFormatException ignored) {}
        }

        Optional<String> avatarOpt = userService.getProfilePicture(targetUserId);
        if (avatarOpt.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Avatar not found.");
            return;
        }

        String avatar = avatarOpt.get().trim();
        if (avatar.startsWith("https://")) {
            response.sendRedirect(avatar);
            return;
        }

        Matcher matcher = DATA_URI_PATTERN.matcher(avatar);
        if (!matcher.matches()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Invalid avatar data.");
            return;
        }

        String mimeSubtype = matcher.group(1).toLowerCase();
        String base64Data = matcher.group(2).trim();

        byte[] imageBytes;
        try {
            imageBytes = Base64.getDecoder().decode(base64Data);
        } catch (IllegalArgumentException e) {
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to decode avatar.");
            return;
        }

        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Cache-Control", "private, max-age=86400");
        response.setContentType("image/" + mimeSubtype);
        response.setContentLength(imageBytes.length);

        response.getOutputStream().write(imageBytes);
        response.getOutputStream().flush();
    }
}
