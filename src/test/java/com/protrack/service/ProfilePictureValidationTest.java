package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.UserDAO;
import com.protrack.exception.AppException;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class ProfilePictureValidationTest {

    private UserDAO mockUserDAO;
    private ActivityDAO mockActivityDAO;
    private UserService userService;

    // Minimal valid 1x1 PNG
    private static final String VALID_PNG_BASE64 =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    // Minimal valid 1x1 JPEG
    // FF D8 FF E0 00 10 4A 46 49 46 00 01 01 01 00 48 00 48 00 00 FF DB 00 43 ... FF D9
    private static final String VALID_JPEG_BASE64 =
            "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=";

    @BeforeEach
    public void setUp() {
        mockUserDAO = mock(UserDAO.class);
        mockActivityDAO = mock(ActivityDAO.class);
        when(mockUserDAO.updateProfilePicture(anyInt(), any())).thenReturn(true);
        userService = new UserService(mockUserDAO, mockActivityDAO);
    }

    @Test
    @DisplayName("Reject SVG data URI")
    public void testRejectSvgDataUri() {
        String svgData = "data:image/svg+xml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciPjwvc3ZnPg==";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, svgData));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject SVG HTTPS URL")
    public void testRejectSvgHttpsUrl() {
        String svgUrl = "https://example.com/avatar.svg";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, svgUrl));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject javascript pseudo-protocol")
    public void testRejectJavascript() {
        String js = "javascript:alert('xss')";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, js));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject insecure HTTP URL")
    public void testRejectHttpUrl() {
        String httpUrl = "http://example.com/avatar.png";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, httpUrl));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject data:text/html")
    public void testRejectDataTextHtml() {
        String htmlData = "data:text/html;base64,PGgxPkhlbGxvPC9oMT4=";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, htmlData));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject base64 image exceeding 200 KB decoded size")
    public void testRejectOversizedBase64() {
        // Create > 200 KB bytes with PNG magic header
        byte[] largeBytes = new byte[205 * 1024];
        // PNG magic bytes
        largeBytes[0] = (byte) 0x89;
        largeBytes[1] = 0x50;
        largeBytes[2] = 0x4E;
        largeBytes[3] = 0x47;
        largeBytes[4] = 0x0D;
        largeBytes[5] = 0x0A;
        largeBytes[6] = 0x1A;
        largeBytes[7] = 0x0A;

        String largeDataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(largeBytes);
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, largeDataUri));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Reject mismatched magic bytes (declared PNG but content is not PNG)")
    public void testRejectMismatchedMagicBytes() {
        byte[] fakePng = "This is definitely not a PNG file!".getBytes();
        String fakePngUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(fakePng);
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, fakePngUri));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Accept valid small PNG data URI")
    public void testAcceptValidSmallPng() throws AppException {
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));
        when(mockUserDAO.updateProfilePicture(eq(1), anyString())).thenReturn(true);

        assertDoesNotThrow(() -> userService.updateProfilePicture(1, VALID_PNG_BASE64));
        verify(mockUserDAO).updateProfilePicture(eq(1), eq(VALID_PNG_BASE64));
    }

    @Test
    @DisplayName("Accept valid small JPEG data URI")
    public void testAcceptValidSmallJpeg() throws AppException {
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));
        when(mockUserDAO.updateProfilePicture(eq(1), anyString())).thenReturn(true);

        assertDoesNotThrow(() -> userService.updateProfilePicture(1, VALID_JPEG_BASE64));
        verify(mockUserDAO).updateProfilePicture(eq(1), eq(VALID_JPEG_BASE64));
    }

    @Test
    @DisplayName("Accept valid HTTPS URL <= 500 chars")
    public void testAcceptValidHttpsUrl() throws AppException {
        String validUrl = "https://cdn.example.com/avatars/user123.jpg";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));
        when(mockUserDAO.updateProfilePicture(eq(1), anyString())).thenReturn(true);

        assertDoesNotThrow(() -> userService.updateProfilePicture(1, validUrl));
        verify(mockUserDAO).updateProfilePicture(eq(1), eq(validUrl));
    }

    @Test
    @DisplayName("Reject HTTPS URL > 500 characters")
    public void testRejectOverlyLongHttpsUrl() {
        String longUrl = "https://example.com/avatar/" + "a".repeat(500) + ".png";
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));

        AppException ex = assertThrows(AppException.class, () -> userService.updateProfilePicture(1, longUrl));
        assertNotNull(ex.getMessage());
    }

    @Test
    @DisplayName("Session user object has no picture payload after retrieval or update")
    public void testSessionUserHasNoPicturePayload() throws AppException {
        User user = UserFactory.createUser(1, "Test User", "test@protrack.com", "hash", Role.TEAM_MEMBER, "ACTIVE");
        // userDAO findById does not set profilePicture
        when(mockUserDAO.findById(1)).thenReturn(Optional.of(user));
        when(mockUserDAO.updateProfilePicture(eq(1), anyString())).thenReturn(true);

        userService.updateProfilePicture(1, VALID_PNG_BASE64);
        User sessionCandidate = userService.getUserById(1);

        assertNull(sessionCandidate.getProfilePicture(), "Session user must not keep the base64 picture payload in memory");
    }
}
