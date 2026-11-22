package com.protrack.model;

/**
 * Enumeration of system roles.
 */
public enum Role {
    ADMIN("Administrator", "/admin/dashboard"),
    PROJECT_MANAGER("Project Manager", "/manager/dashboard"),
    TEAM_MEMBER("Team Member", "/member/dashboard");

    private final String displayName;
    private final String dashboardUrl;

    Role(String displayName, String dashboardUrl) {
        this.displayName = displayName;
        this.dashboardUrl = dashboardUrl;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDashboardUrl() {
        return dashboardUrl;
    }

    public static Role fromString(String roleStr) {
        if (roleStr == null) return TEAM_MEMBER;
        try {
            return Role.valueOf(roleStr.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return TEAM_MEMBER;
        }
    }

    /**
     * Strict role parsing variant that throws IllegalArgumentException on invalid or empty input.
     * Use in admin forms to prevent silent demotion of user roles.
     */
    public static Role fromStringStrict(String roleStr) throws IllegalArgumentException {
        if (roleStr == null || roleStr.trim().isEmpty()) {
            throw new IllegalArgumentException("Role cannot be null or empty.");
        }
        return Role.valueOf(roleStr.trim().toUpperCase());
    }

    /**
     * Strict optional role parsing variant that returns Optional.empty() on invalid input.
     */
    public static java.util.Optional<Role> parseRole(String roleStr) {
        if (roleStr == null || roleStr.trim().isEmpty()) {
            return java.util.Optional.empty();
        }
        try {
            return java.util.Optional.of(Role.valueOf(roleStr.trim().toUpperCase()));
        } catch (IllegalArgumentException e) {
            return java.util.Optional.empty();
        }
    }
}
