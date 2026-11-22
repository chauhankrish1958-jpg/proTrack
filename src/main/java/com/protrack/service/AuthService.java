package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.SettingsDAO;
import com.protrack.dao.UserDAO;
import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.dao.impl.SettingsDAOImpl;
import com.protrack.dao.impl.UserDAOImpl;
import com.protrack.exception.AppException;
import com.protrack.exception.InvalidCredentialsException;
import com.protrack.exception.UserNotFoundException;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.util.PasswordHasher;
import com.protrack.util.ValidationUtil;

import java.util.Optional;

/**
 * Authentication and authorization service managing logins, registration and credentials.
 */
public class AuthService {

    private final UserDAO userDAO;
    private final ActivityDAO activityDAO;
    private final SettingsDAO settingsDAO;

    public AuthService() {
        this.userDAO = new UserDAOImpl();
        this.activityDAO = new ActivityDAOImpl();
        this.settingsDAO = new SettingsDAOImpl();
    }

    public AuthService(UserDAO userDAO, ActivityDAO activityDAO, SettingsDAO settingsDAO) {
        this.userDAO = userDAO;
        this.activityDAO = activityDAO;
        this.settingsDAO = settingsDAO;
    }

    /**
     * Authenticates user with email and plaintext password.
     * Performs automatic hash migration from legacy custom BCrypt to standard BCrypt (cost 12).
     */
    // Dummy cost-12 BCrypt hash used for timing mitigation on unknown accounts
    private static final String DUMMY_HASH = "$2a$12$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

    public User authenticate(String email, String password) throws AppException {
        if (!ValidationUtil.isNotEmpty(email) || !ValidationUtil.isNotEmpty(password)) {
            throw new InvalidCredentialsException("Email and password are required.");
        }

        Optional<User> userOpt = userDAO.findByEmail(email.trim().toLowerCase());
        if (userOpt.isEmpty()) {
            // Mitigate user enumeration via timing by executing real BCrypt verification
            PasswordHasher.verify(password, DUMMY_HASH);
            throw new InvalidCredentialsException("Invalid email or password.");
        }

        User user = userOpt.get();

        // Verify password using standard PasswordHasher first
        boolean matches = PasswordHasher.verify(password, user.getPassword());
        boolean isLegacy = false;
        if (!matches) {
            // Transparent migration fallback: verify against legacy custom Blowfish/BCrypt
            if (PasswordHasher.checkLegacy(password, user.getPassword())) {
                matches = true;
                isLegacy = true;
            }
        }

        if (!matches) {
            throw new InvalidCredentialsException("Invalid email or password.");
        }

        // Check account activation ONLY AFTER password verification to prevent account enumeration
        if (!user.isActive()) {
            throw new AppException("Your account has been deactivated. Please contact an administrator.");
        }

        // Upgrade legacy hash or outdated cost factor to modern standard BCrypt cost 12
        if (isLegacy || PasswordHasher.needsRehash(user.getPassword())) {
            String upgradedHash = PasswordHasher.hash(password);
            userDAO.updatePassword(user.getId(), upgradedHash);
            user.setPassword(upgradedHash);
        }

        // Record successful login
        activityDAO.log(user.getId(), "LOGIN", user.getFullName() + " logged in successfully.", "AUTH", user.getId());
        return user;
    }

    /**
     * Registers a new public user. Always assigns Role.TEAM_MEMBER.
     * Role escalation is strictly prohibited in public self-registration.
     */
    public User registerPublicUser(String fullName, String email, String password) throws AppException {
        String allowReg = settingsDAO.getSetting("allow_user_registration", "true");
        if (!"true".equalsIgnoreCase(allowReg)) {
            throw new AppException("Public registration is currently disabled by administrator.");
        }

        if (!ValidationUtil.isNotEmpty(fullName)) {
            throw new AppException("Full name is required.");
        }
        String trimmedName = fullName.trim();
        if (trimmedName.length() < 2 || trimmedName.length() > 100) {
            throw new AppException("Full name must be between 2 and 100 characters.");
        }

        if (!ValidationUtil.isValidEmail(email)) {
            throw new AppException("Please provide a valid email address.");
        }

        PasswordHasher.validatePassword(password);

        if (userDAO.emailExists(email.trim().toLowerCase(), null)) {
            throw new AppException("An account with this email address already exists.");
        }

        Role assignedRole = Role.TEAM_MEMBER;
        String hashedPassword = PasswordHasher.hash(password);

        User user = UserFactory.createUser(0, trimmedName, email.trim().toLowerCase(), hashedPassword, assignedRole, "ACTIVE");
        User savedUser = userDAO.save(user);

        activityDAO.log(savedUser.getId(), "USER_REGISTER", "New user registered: " + savedUser.getFullName() + " (" + assignedRole.getDisplayName() + ")", "USER", savedUser.getId());
        return savedUser;
    }

    /**
     * Changes user password verifying the current password first.
     */
    public void changePassword(int userId, String currentPassword, String newPassword) throws AppException {
        if (!ValidationUtil.isNotEmpty(currentPassword) || !ValidationUtil.isNotEmpty(newPassword)) {
            throw new AppException("Current and new passwords cannot be empty.");
        }

        PasswordHasher.validatePassword(newPassword);

        Optional<User> userOpt = userDAO.findById(userId);
        if (userOpt.isEmpty()) {
            throw new UserNotFoundException("User not found with ID: " + userId);
        }

        User user = userOpt.get();
        boolean matches = PasswordHasher.verify(currentPassword, user.getPassword());
        if (!matches && PasswordHasher.checkLegacy(currentPassword, user.getPassword())) {
            matches = true;
        }
        if (!matches) {
            throw new InvalidCredentialsException("Current password does not match.");
        }

        String hashedNewPassword = PasswordHasher.hash(newPassword);
        boolean success = userDAO.updatePassword(userId, hashedNewPassword);
        if (!success) {
            throw new AppException("Failed to update password.");
        }

        activityDAO.log(userId, "PASSWORD_CHANGE", user.getFullName() + " updated their account password.", "USER", userId);
    }
}
