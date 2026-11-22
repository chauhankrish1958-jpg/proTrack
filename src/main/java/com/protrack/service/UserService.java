package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.UserDAO;
import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.dao.impl.UserDAOImpl;
import com.protrack.exception.AppException;
import com.protrack.exception.UserNotFoundException;
import com.protrack.model.Role;
import com.protrack.model.User;
import com.protrack.model.UserFactory;
import com.protrack.util.PasswordHasher;
import com.protrack.util.ValidationUtil;

import java.util.List;
import java.util.Optional;

/**
 * Service managing user CRUD operations and profile updates.
 */
public class UserService {

    private final UserDAO userDAO;
    private final ActivityDAO activityDAO;

    public UserService() {
        this.userDAO = new UserDAOImpl();
        this.activityDAO = new ActivityDAOImpl();
    }

    public UserService(UserDAO userDAO, ActivityDAO activityDAO) {
        this.userDAO = userDAO;
        this.activityDAO = activityDAO;
    }

    public List<User> getAllUsers() {
        return userDAO.findAll();
    }

    public User getUserById(int id) throws UserNotFoundException {
        return userDAO.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with ID: " + id));
    }

    public List<User> getUsersByRole(Role role) {
        return userDAO.findByRole(role);
    }

    public List<User> searchUsers(String query, Role role) {
        return userDAO.searchUsers(query, role);
    }

    public User createUser(String fullName, String email, String password, Role role, String status, Integer actorUserId) throws AppException {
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
            throw new AppException("A user with this email address already exists.");
        }

        Role assignedRole = role != null ? role : Role.TEAM_MEMBER;
        String userStatus = ValidationUtil.isNotEmpty(status) ? status.toUpperCase() : "ACTIVE";
        String hashedPassword = PasswordHasher.hash(password);

        User user = UserFactory.createUser(0, trimmedName, email.trim().toLowerCase(), hashedPassword, assignedRole, userStatus);
        User saved = userDAO.save(user);

        activityDAO.log(actorUserId, "USER_CREATE", "Created user " + saved.getFullName() + " (" + saved.getEmail() + ") with role " + assignedRole.name(), "USER", saved.getId());
        return saved;
    }

    public void updateUser(int userId, String fullName, String email, Role role, String status, Integer actorUserId) throws AppException {
        User existing = getUserById(userId);

        // Prevent admin from changing their own role away from ADMIN or deactivating themselves
        if (actorUserId != null && actorUserId == userId) {
            if (existing.getRole() == Role.ADMIN && role != null && role != Role.ADMIN) {
                throw new AppException("Admins cannot change their own role away from Administrator.");
            }
            if ("ACTIVE".equalsIgnoreCase(existing.getStatus()) && status != null && !"ACTIVE".equalsIgnoreCase(status.trim())) {
                throw new AppException("Admins cannot deactivate their own account.");
            }
        }

        // Protection for last remaining active administrator
        if (existing.getRole() == Role.ADMIN && "ACTIVE".equalsIgnoreCase(existing.getStatus())) {
            boolean demoting = (role != null && role != Role.ADMIN);
            boolean deactivating = (status != null && !"ACTIVE".equalsIgnoreCase(status.trim()));
            if (demoting || deactivating) {
                if (userDAO.countActiveByRole(Role.ADMIN) <= 1) {
                    throw new AppException("Cannot demote or deactivate the last remaining active administrator.");
                }
            }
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
        if (userDAO.emailExists(email.trim().toLowerCase(), userId)) {
            throw new AppException("Another user is already registered with this email address.");
        }

        existing.setFullName(trimmedName);
        existing.setEmail(email.trim().toLowerCase());
        if (role != null) {
            existing.setRole(role);
        }
        if (ValidationUtil.isNotEmpty(status)) {
            existing.setStatus(status.toUpperCase());
        }

        boolean updated = userDAO.update(existing);
        if (!updated) {
            throw new AppException("Failed to update user.");
        }

        activityDAO.log(actorUserId, "USER_UPDATE", "Updated user details for: " + existing.getFullName(), "USER", userId);
    }

    /**
     * Changes or assigns a user role.
     * Enforces protection preventing self-demotion from ADMIN and protecting the last active administrator.
     */
    public void changeUserRole(int userId, Role newRole, Integer actorUserId) throws AppException {
        if (newRole == null) {
            throw new AppException("Please specify a valid user role.");
        }
        User existing = getUserById(userId);

        // Prevent admin from changing their own role away from ADMIN
        if (actorUserId != null && actorUserId == userId) {
            if (existing.getRole() == Role.ADMIN && newRole != Role.ADMIN) {
                throw new AppException("Admins cannot change their own role away from Administrator.");
            }
        }

        // Protection for last remaining active administrator
        if (existing.getRole() == Role.ADMIN && "ACTIVE".equalsIgnoreCase(existing.getStatus()) && newRole != Role.ADMIN) {
            if (userDAO.countActiveByRole(Role.ADMIN) <= 1) {
                throw new AppException("Cannot demote the last remaining active administrator.");
            }
        }

        Role oldRole = existing.getRole();
        if (oldRole == newRole) {
            return;
        }

        existing.setRole(newRole);
        boolean updated = userDAO.update(existing);
        if (!updated) {
            throw new AppException("Failed to update user role.");
        }

        activityDAO.log(actorUserId, "USER_ROLE_CHANGE",
                "Changed role of " + existing.getFullName() + " (" + existing.getEmail() + ") from " + oldRole.name() + " to " + newRole.name(),
                "USER", userId);
    }

    public void updateProfile(int userId, String fullName, String email) throws AppException {
        User existing = getUserById(userId);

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
        if (userDAO.emailExists(email.trim().toLowerCase(), userId)) {
            throw new AppException("Another user is already registered with this email address.");
        }

        existing.setFullName(trimmedName);
        existing.setEmail(email.trim().toLowerCase());

        boolean updated = userDAO.update(existing);
        if (!updated) {
            throw new AppException("Failed to update profile.");
        }

        activityDAO.log(userId, "PROFILE_UPDATE", existing.getFullName() + " updated their personal profile.", "USER", userId);
    }

    public void validateProfilePicture(String profilePicture) throws AppException {
        if (profilePicture == null || profilePicture.trim().isEmpty()) {
            return;
        }
        String trimmed = profilePicture.trim();
        String lower = trimmed.toLowerCase();

        // Reject dangerous/unsupported protocols and formats
        if (lower.startsWith("javascript:") || lower.startsWith("http:") || lower.startsWith("data:text/html")
                || lower.contains("image/svg") || lower.endsWith(".svg") || lower.contains(".svg?")) {
            throw new AppException("Invalid profile picture format. Disallowed format or protocol.");
        }

        // Case (b): https:// URL <= 500 chars
        if (trimmed.startsWith("https://")) {
            if (trimmed.length() > 500) {
                throw new AppException("Profile picture URL exceeds maximum length of 500 characters.");
            }
            try {
                java.net.URI uri = java.net.URI.create(trimmed);
                if (!"https".equalsIgnoreCase(uri.getScheme())) {
                    throw new AppException("Only HTTPS URLs are allowed for profile pictures.");
                }
            } catch (Exception e) {
                throw new AppException("Invalid HTTPS URL for profile picture.");
            }
            return;
        }

        // Case (a): data:image/png|jpeg|webp;base64,...
        java.util.regex.Pattern dataUriPattern = java.util.regex.Pattern.compile(
                "^data:image/(png|jpeg|webp);base64,(.+)$",
                java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL
        );
        java.util.regex.Matcher matcher = dataUriPattern.matcher(trimmed);
        if (!matcher.matches()) {
            throw new AppException("Invalid profile picture format. Only PNG, JPEG, WEBP data URIs (<= 200 KB) or HTTPS URLs (<= 500 chars) are accepted.");
        }

        String mimeSubtype = matcher.group(1).toLowerCase();
        String base64Data = matcher.group(2).trim();

        byte[] decodedBytes;
        try {
            decodedBytes = java.util.Base64.getDecoder().decode(base64Data);
        } catch (IllegalArgumentException e) {
            throw new AppException("Profile picture contains invalid Base64 data.");
        }

        if (decodedBytes.length == 0 || decodedBytes.length > 200 * 1024) {
            throw new AppException("Profile picture decoded size must be non-empty and not exceed 200 KB.");
        }

        // Magic bytes verification
        boolean magicMatch = false;
        if ("png".equals(mimeSubtype)) {
            // PNG signature: 89 50 4E 47 0D 0A 1A 0A
            if (decodedBytes.length >= 8
                    && (decodedBytes[0] & 0xFF) == 0x89
                    && decodedBytes[1] == 0x50
                    && decodedBytes[2] == 0x4E
                    && decodedBytes[3] == 0x47
                    && decodedBytes[4] == 0x0D
                    && decodedBytes[5] == 0x0A
                    && decodedBytes[6] == 0x1A
                    && decodedBytes[7] == 0x0A) {
                magicMatch = true;
            }
        } else if ("jpeg".equals(mimeSubtype)) {
            // JPEG signature: FF D8 FF
            if (decodedBytes.length >= 3
                    && (decodedBytes[0] & 0xFF) == 0xFF
                    && (decodedBytes[1] & 0xFF) == 0xD8
                    && (decodedBytes[2] & 0xFF) == 0xFF) {
                magicMatch = true;
            }
        } else if ("webp".equals(mimeSubtype)) {
            // WEBP signature: RIFF....WEBP
            if (decodedBytes.length >= 12
                    && decodedBytes[0] == 'R'
                    && decodedBytes[1] == 'I'
                    && decodedBytes[2] == 'F'
                    && decodedBytes[3] == 'F'
                    && decodedBytes[8] == 'W'
                    && decodedBytes[9] == 'E'
                    && decodedBytes[10] == 'B'
                    && decodedBytes[11] == 'P') {
                magicMatch = true;
            }
        }

        if (!magicMatch) {
            throw new AppException("Profile picture content does not match declared image type (" + mimeSubtype + ").");
        }
    }

    public void updateProfilePicture(int userId, String profilePicture) throws AppException {
        validateProfilePicture(profilePicture);
        String cleaned = (profilePicture != null && !profilePicture.trim().isEmpty()) ? profilePicture.trim() : null;
        boolean updated = userDAO.updateProfilePicture(userId, cleaned);
        if (!updated) {
            throw new AppException("Failed to update profile picture.");
        }
        User existing = getUserById(userId);
        existing.setProfilePicture(null);
        existing.setHasProfilePicture(cleaned != null);
        activityDAO.log(userId, "PROFILE_PICTURE_UPDATE", existing.getFullName() + (cleaned != null ? " updated their profile picture." : " removed their profile picture."), "USER", userId);
    }

    public Optional<String> getProfilePicture(int userId) {
        return userDAO.findProfilePictureByUserId(userId);
    }

    public void deleteUser(int userId, Integer actorUserId) throws AppException {
        User existing = getUserById(userId);

        // Prevent self deletion
        if (actorUserId != null && actorUserId == userId) {
            throw new AppException("You cannot delete your own account.");
        }

        // Protection for last remaining active administrator
        if (existing.getRole() == Role.ADMIN && "ACTIVE".equalsIgnoreCase(existing.getStatus())) {
            if (userDAO.countActiveByRole(Role.ADMIN) <= 1) {
                throw new AppException("Cannot delete the last remaining active administrator.");
            }
        }

        boolean deleted = userDAO.deleteById(userId);
        if (!deleted) {
            throw new AppException("Could not delete user. The user may be linked to active projects or tasks.");
        }

        activityDAO.log(actorUserId, "USER_DELETE", "Deleted user: " + existing.getFullName() + " (" + existing.getEmail() + ")", "USER", userId);
    }
}
