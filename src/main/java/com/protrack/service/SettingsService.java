package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.SettingsDAO;
import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.dao.impl.SettingsDAOImpl;
import com.protrack.exception.AppException;
import com.protrack.model.SystemSetting;

import java.util.List;
import java.util.Map;

/**
 * Service managing global system preferences and application branding.
 */
public class SettingsService {

    private final SettingsDAO settingsDAO;
    private final ActivityDAO activityDAO;

    public SettingsService() {
        this.settingsDAO = new SettingsDAOImpl();
        this.activityDAO = new ActivityDAOImpl();
    }

    public SettingsService(SettingsDAO settingsDAO, ActivityDAO activityDAO) {
        this.settingsDAO = settingsDAO;
        this.activityDAO = activityDAO;
    }

    public String getSetting(String key, String defaultValue) {
        return settingsDAO.getSetting(key, defaultValue);
    }

    public Map<String, String> getAllSettings() {
        return settingsDAO.getAllSettings();
    }

    public List<SystemSetting> getSettingsList() {
        return settingsDAO.findAll();
    }

    public void updateSetting(String key, String value, String description, Integer actorUserId) throws AppException {
        if (key == null || key.trim().isEmpty()) {
            throw new AppException("Setting key is required.");
        }
        String trimmedVal = (value != null) ? value.trim() : "";
        if ("app_name".equals(key)) {
            if (trimmedVal.length() < 1 || trimmedVal.length() > 100) {
                throw new AppException("Application name must be between 1 and 100 characters.");
            }
        } else if ("company_name".equals(key)) {
            if (trimmedVal.length() < 1 || trimmedVal.length() > 100) {
                throw new AppException("Company name must be between 1 and 100 characters.");
            }
        } else if ("task_default_due_days".equals(key)) {
            try {
                int days = Integer.parseInt(trimmedVal);
                if (days < 1 || days > 365) {
                    throw new AppException("Default task due days must be an integer between 1 and 365.");
                }
            } catch (NumberFormatException e) {
                throw new AppException("Default task due days must be a valid integer between 1 and 365.");
            }
        } else if ("notification_banner".equals(key)) {
            if (trimmedVal.length() > 500) {
                throw new AppException("Notification banner cannot exceed 500 characters.");
            }
        }

        boolean updated = settingsDAO.setSetting(key, trimmedVal, description);
        if (!updated) {
            throw new AppException("Failed to update system setting: " + key);
        }
        activityDAO.log(actorUserId, "SETTINGS_UPDATE", "Updated system setting [" + key + "] to: " + trimmedVal, "SETTINGS", null);
    }
}
