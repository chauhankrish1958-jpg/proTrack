package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.SettingsDAO;
import com.protrack.dao.UserDAO;
import com.protrack.exception.AppException;
import com.protrack.exception.InvalidCredentialsException;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.util.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class AuthServiceLoginSecurityTest {

    private UserDAO mockUserDAO;
    private ActivityDAO mockActivityDAO;
    private SettingsDAO mockSettingsDAO;
    private AuthService authService;

    private static final String CORRECT_PASSWORD = "correctPassword123";
    private static final String WRONG_PASSWORD = "wrongPassword123";
    private String correctPasswordHash;

    @BeforeEach
    public void setUp() {
        mockUserDAO = mock(UserDAO.class);
        mockActivityDAO = mock(ActivityDAO.class);
        mockSettingsDAO = mock(SettingsDAO.class);
        authService = new AuthService(mockUserDAO, mockActivityDAO, mockSettingsDAO);

        correctPasswordHash = PasswordHasher.hash(CORRECT_PASSWORD);
    }

    @Test
    @DisplayName("Deactivated user with wrong password returns generic Invalid email or password error")
    public void testDeactivatedUserWithWrongPasswordReturnsGenericError() {
        User deactivatedUser = UserFactory.createUser(1, "Deactivated User", "deactivated@protrack.com", correctPasswordHash, Role.TEAM_MEMBER, "INACTIVE");
        when(mockUserDAO.findByEmail("deactivated@protrack.com")).thenReturn(Optional.of(deactivatedUser));

        InvalidCredentialsException ex = assertThrows(InvalidCredentialsException.class, () ->
                authService.authenticate("deactivated@protrack.com", WRONG_PASSWORD)
        );
        assertEquals("Invalid email or password.", ex.getMessage(),
                "Deactivated account with wrong password must not leak deactivation status");
    }

    @Test
    @DisplayName("Deactivated user with correct password returns account deactivated message")
    public void testDeactivatedUserWithCorrectPasswordReturnsDeactivatedError() {
        User deactivatedUser = UserFactory.createUser(1, "Deactivated User", "deactivated@protrack.com", correctPasswordHash, Role.TEAM_MEMBER, "INACTIVE");
        when(mockUserDAO.findByEmail("deactivated@protrack.com")).thenReturn(Optional.of(deactivatedUser));

        AppException ex = assertThrows(AppException.class, () ->
                authService.authenticate("deactivated@protrack.com", CORRECT_PASSWORD)
        );
        assertTrue(ex.getMessage().contains("deactivated"),
                "Deactivated account with correct password should inform user of deactivation");
    }

    @Test
    @DisplayName("Authentication timing for missing email matches existing user within reasonable threshold")
    public void testTimingOnMissingEmailMatchesExistingUser() throws Exception {
        User activeUser = UserFactory.createUser(2, "Active User", "active@protrack.com", correctPasswordHash, Role.TEAM_MEMBER, "ACTIVE");
        when(mockUserDAO.findByEmail("active@protrack.com")).thenReturn(Optional.of(activeUser));
        when(mockUserDAO.findByEmail("missing@protrack.com")).thenReturn(Optional.empty());

        // Warm up JIT compiler
        try { authService.authenticate("active@protrack.com", WRONG_PASSWORD); } catch (Exception ignored) {}
        try { authService.authenticate("missing@protrack.com", WRONG_PASSWORD); } catch (Exception ignored) {}

        long startExisting = System.nanoTime();
        try {
            authService.authenticate("active@protrack.com", WRONG_PASSWORD);
        } catch (InvalidCredentialsException ignored) {}
        long elapsedExistingMs = (System.nanoTime() - startExisting) / 1_000_000;

        long startMissing = System.nanoTime();
        try {
            authService.authenticate("missing@protrack.com", WRONG_PASSWORD);
        } catch (InvalidCredentialsException ignored) {}
        long elapsedMissingMs = (System.nanoTime() - startMissing) / 1_000_000;

        // Both attempts must execute a BCrypt computation (~100-400ms).
        // A missing user check without dummy hashing would take < 2ms, creating a huge discrepancy.
        assertTrue(elapsedMissingMs >= 30,
                "Missing email verification should perform dummy hashing and take at least 30ms, took: " + elapsedMissingMs + "ms");

        long diff = Math.abs(elapsedExistingMs - elapsedMissingMs);
        assertTrue(diff < 300,
                "Timing difference between existing and missing email (" + diff + "ms) must be within 300ms. existing=" + elapsedExistingMs + "ms, missing=" + elapsedMissingMs + "ms");
    }
}
