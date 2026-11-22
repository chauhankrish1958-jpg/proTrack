package com.protrack.service;

import com.protrack.dao.ActivityDAO;
import com.protrack.dao.AttachmentDAO;
import com.protrack.dao.ProjectDAO;
import com.protrack.dao.TaskDAO;
import com.protrack.dao.impl.ActivityDAOImpl;
import com.protrack.dao.impl.AttachmentDAOImpl;
import com.protrack.dao.impl.ProjectDAOImpl;
import com.protrack.dao.impl.TaskDAOImpl;
import com.protrack.exception.AppException;
import com.protrack.exception.UnauthorizedAccessException;
import com.protrack.model.Role;
import com.protrack.model.Task;
import com.protrack.model.TaskAttachment;
import com.protrack.model.User;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Service managing task file attachments, security validation, and role authorization.
 */
public class AttachmentService {

    public static final long MAX_FILE_SIZE = 10 * 1024 * 1024L; // 10 MB

    private static final Set<String> ALLOWED_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".pdf", ".png", ".jpg", ".jpeg", ".gif",
            ".txt", ".csv", ".sql", ".json", ".xml",
            ".doc", ".docx", ".xls", ".xlsx",
            ".zip", ".tar", ".gz"
    ));

    private static final Set<String> DANGEROUS_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".jsp", ".jspx", ".sh", ".bat", ".cmd", ".exe", ".war", ".class", ".jar", ".py", ".rb", ".php", ".svg"
    ));

    /**
     * Resolves the secure base upload directory outside the web root.
     * Controlled by PROTRACK_UPLOAD_DIR env var or protrack.upload.dir system property,
     * defaulting to ${user.home}/protrack-uploads.
     * Fails fast if the directory cannot be initialized or is not writable.
     */
    public static Path getBaseUploadDir() {
        String env = System.getenv("PROTRACK_UPLOAD_DIR");
        String prop = System.getProperty("protrack.upload.dir");
        String pathStr = (env != null && !env.trim().isEmpty()) ? env.trim() :
                         ((prop != null && !prop.trim().isEmpty()) ? prop.trim() :
                          System.getProperty("user.home") + File.separator + "protrack-uploads");
        Path baseDir = Paths.get(pathStr).toAbsolutePath().normalize();
        try {
            if (!Files.exists(baseDir)) {
                Files.createDirectories(baseDir);
            }
            if (!Files.isWritable(baseDir)) {
                throw new IllegalStateException("ProTrack upload directory is not writable: " + baseDir);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to initialize ProTrack upload directory: " + baseDir, e);
        }
        return baseDir;
    }

    /**
     * Resolves and validates a stored file path against path traversal.
     * Guaranteed to resolve within the base upload directory.
     * Handles legacy database records that stored absolute paths transparently.
     */
    public static Path resolveStoredFile(Path baseDir, String storedFileName) throws AppException {
        if (storedFileName == null || storedFileName.trim().isEmpty()) {
            throw new AppException("Invalid attachment file path.");
        }
        Path normalizedBase = baseDir.toAbsolutePath().normalize();
        String normalizedSeparators = storedFileName.replace('\\', '/');
        Path rawPath = Paths.get(normalizedSeparators);

        Path resolved = rawPath.isAbsolute() ? rawPath.normalize() : normalizedBase.resolve(rawPath).normalize();
        if (!resolved.startsWith(normalizedBase)) {
            throw new AppException("Path traversal detected in attachment path: " + storedFileName);
        }
        return resolved;
    }

    /**
     * Validates magic bytes for binary file types (PNG, JPG, GIF, PDF, ZIP, DOCX, XLSX).
     */
    public static void validateMagicBytes(String fileName, byte[] headerBytes) throws AppException {
        if (fileName == null || headerBytes == null) {
            throw new AppException("Invalid file data for content verification.");
        }
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".png")) {
            if (headerBytes.length < 8 ||
                (headerBytes[0] & 0xFF) != 0x89 ||
                (headerBytes[1] & 0xFF) != 0x50 ||
                (headerBytes[2] & 0xFF) != 0x4E ||
                (headerBytes[3] & 0xFF) != 0x47 ||
                (headerBytes[4] & 0xFF) != 0x0D ||
                (headerBytes[5] & 0xFF) != 0x0A ||
                (headerBytes[6] & 0xFF) != 0x1A ||
                (headerBytes[7] & 0xFF) != 0x0A) {
                throw new AppException("File content does not match .png signature.");
            }
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            if (headerBytes.length < 3 ||
                (headerBytes[0] & 0xFF) != 0xFF ||
                (headerBytes[1] & 0xFF) != 0xD8 ||
                (headerBytes[2] & 0xFF) != 0xFF) {
                throw new AppException("File content does not match .jpg/.jpeg signature.");
            }
        } else if (lower.endsWith(".gif")) {
            if (headerBytes.length < 6) {
                throw new AppException("File content does not match .gif signature.");
            }
            String sig = new String(headerBytes, 0, 6, StandardCharsets.US_ASCII);
            if (!"GIF87a".equals(sig) && !"GIF89a".equals(sig)) {
                throw new AppException("File content does not match .gif signature.");
            }
        } else if (lower.endsWith(".pdf")) {
            if (headerBytes.length < 4 ||
                (headerBytes[0] & 0xFF) != 0x25 ||
                (headerBytes[1] & 0xFF) != 0x50 ||
                (headerBytes[2] & 0xFF) != 0x44 ||
                (headerBytes[3] & 0xFF) != 0x46) {
                throw new AppException("File content does not match .pdf signature.");
            }
        } else if (lower.endsWith(".zip") || lower.endsWith(".docx") || lower.endsWith(".xlsx")) {
            if (headerBytes.length < 4 ||
                (headerBytes[0] & 0xFF) != 0x50 ||
                (headerBytes[1] & 0xFF) != 0x4B ||
                !((headerBytes[2] & 0xFF) == 0x03 && (headerBytes[3] & 0xFF) == 0x04 ||
                  (headerBytes[2] & 0xFF) == 0x05 && (headerBytes[3] & 0xFF) == 0x06 ||
                  (headerBytes[2] & 0xFF) == 0x07 && (headerBytes[3] & 0xFF) == 0x08)) {
                throw new AppException("File content does not match archive / document signature.");
            }
        }
    }

    /**
     * Derives safe content-type strictly from server-side extension allowlist.
     */
    public static String getSafeContentType(String fileName) {
        if (fileName == null) return "application/octet-stream";
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".txt")) return "text/plain; charset=UTF-8";
        if (lower.endsWith(".csv")) return "text/csv; charset=UTF-8";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".xml")) return "application/xml";
        if (lower.endsWith(".sql")) return "text/plain; charset=UTF-8";
        if (lower.endsWith(".doc")) return "application/msword";
        if (lower.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (lower.endsWith(".xls")) return "application/vnd.ms-excel";
        if (lower.endsWith(".xlsx")) return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        if (lower.endsWith(".zip")) return "application/zip";
        if (lower.endsWith(".tar")) return "application/x-tar";
        if (lower.endsWith(".gz")) return "application/gzip";
        return "application/octet-stream";
    }

    private final AttachmentDAO attachmentDAO;
    private final TaskDAO taskDAO;
    private final ProjectDAO projectDAO;
    private final ActivityDAO activityDAO;

    public AttachmentService() {
        this.attachmentDAO = new AttachmentDAOImpl();
        this.taskDAO = new TaskDAOImpl();
        this.projectDAO = new ProjectDAOImpl();
        this.activityDAO = new ActivityDAOImpl();
    }

    public AttachmentService(AttachmentDAO attachmentDAO, TaskDAO taskDAO, ProjectDAO projectDAO, ActivityDAO activityDAO) {
        this.attachmentDAO = attachmentDAO;
        this.taskDAO = taskDAO;
        this.projectDAO = projectDAO;
        this.activityDAO = activityDAO;
    }

    /**
     * Sanitizes raw file name against path traversal and dangerous characters.
     */
    public static String sanitizeFileName(String rawFileName) {
        if (rawFileName == null || rawFileName.trim().isEmpty()) {
            return "unnamed_file";
        }
        // Normalize backslashes to forward slashes for cross-platform path safety
        String normalized = rawFileName.replace('\\', '/');
        // Extract base filename if path was provided
        String clean = Paths.get(normalized).getFileName().toString();
        // Remove null bytes and control chars
        clean = clean.replaceAll("[\\r\\n\\x00]", "");
        // Remove leading dots or slashes
        clean = clean.replaceAll("^[./\\\\]+", "");
        return clean.trim().isEmpty() ? "unnamed_file" : clean.trim();
    }

    /**
     * Validates whether file extension is allowed.
     */
    public static boolean isAllowedExtension(String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        for (String dangerous : DANGEROUS_EXTENSIONS) {
            if (lower.endsWith(dangerous)) {
                return false;
            }
        }
        for (String allowed : ALLOWED_EXTENSIONS) {
            if (lower.endsWith(allowed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Verifies user has permission to access or view attachments for a given task.
     */
    public void verifyTaskAccess(Task task, User user) throws AppException {
        if (user == null) {
            throw new UnauthorizedAccessException("Authentication required.");
        }
        if (user.getRole() == Role.ADMIN) {
            return;
        }
        if (user.getRole() == Role.PROJECT_MANAGER) {
            boolean ownsProject = projectDAO.findById(task.getProjectId())
                    .map(p -> p.getManagerId() == user.getId())
                    .orElse(false);
            if (!ownsProject) {
                throw new UnauthorizedAccessException("You can only manage attachments on your own projects.");
            }
            return;
        }
        // TEAM_MEMBER
        boolean isMember = projectDAO.isMemberAssigned(task.getProjectId(), user.getId());
        boolean isAssignee = task.getAssignedTo() != null && task.getAssignedTo().equals(user.getId());
        if (!isMember && !isAssignee) {
            throw new UnauthorizedAccessException("You do not have permission to access attachments for this task.");
        }
    }

    /**
     * Retrieves all attachments for a task after verifying user authorization.
     */
    public List<TaskAttachment> getAttachmentsByTask(int taskId, User user) throws AppException {
        Optional<Task> taskOpt = taskDAO.findById(taskId);
        if (taskOpt.isEmpty()) {
            throw new AppException("Task not found with ID: " + taskId);
        }
        verifyTaskAccess(taskOpt.get(), user);
        return attachmentDAO.findByTaskId(taskId);
    }

    /**
     * Retrieves a single attachment by ID after verifying access.
     */
    public TaskAttachment getAttachmentById(int attachmentId, User user) throws AppException {
        Optional<TaskAttachment> attOpt = attachmentDAO.findById(attachmentId);
        if (attOpt.isEmpty()) {
            throw new AppException("Attachment not found with ID: " + attachmentId);
        }
        TaskAttachment att = attOpt.get();
        Optional<Task> taskOpt = taskDAO.findById(att.getTaskId());
        if (taskOpt.isEmpty()) {
            throw new AppException("Task not found for attachment: " + attachmentId);
        }
        verifyTaskAccess(taskOpt.get(), user);
        return att;
    }

    /**
     * Uploads and saves a new task attachment.
     */
    public TaskAttachment uploadAttachment(int taskId, User user, String rawFileName, String contentType,
                                           long fileSize, InputStream inputStream, String storageDir) throws AppException {
        if (user == null) {
            throw new UnauthorizedAccessException("Authentication required.");
        }
        if (fileSize <= 0) {
            throw new AppException("Cannot upload an empty file.");
        }
        if (fileSize > MAX_FILE_SIZE) {
            throw new AppException("File size exceeds the 10 MB limit.");
        }

        String sanitizedName = sanitizeFileName(rawFileName);
        if (!isAllowedExtension(sanitizedName)) {
            throw new AppException("File type not allowed. Supported formats: PDF, PNG, JPG, DOCX, XLSX, TXT, CSV, SQL, ZIP.");
        }

        Optional<Task> taskOpt = taskDAO.findById(taskId);
        if (taskOpt.isEmpty()) {
            throw new AppException("Task not found with ID: " + taskId);
        }
        Task task = taskOpt.get();
        verifyTaskAccess(task, user);

        // Ensure storage directory exists
        File dir = new File(storageDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        // Unique storage file name to prevent collision and overwrite
        String storageFileName = "task-" + taskId + "-" + System.currentTimeMillis() + "-" +
                                UUID.randomUUID().toString().substring(0, 8) + "-" + sanitizedName;
        File targetFile = new File(dir, storageFileName);

        try {
            java.io.BufferedInputStream bis = new java.io.BufferedInputStream(inputStream);
            bis.mark(512);
            byte[] header = new byte[512];
            int read = bis.read(header);
            validateMagicBytes(sanitizedName, read > 0 ? java.util.Arrays.copyOf(header, read) : new byte[0]);
            bis.reset();

            try (OutputStream os = new FileOutputStream(targetFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = bis.read(buffer)) != -1) {
                    os.write(buffer, 0, bytesRead);
                }
            }
        } catch (AppException e) {
            throw e;
        } catch (IOException e) {
            try {
                Files.deleteIfExists(targetFile.toPath());
            } catch (IOException ignored) {}
            throw new AppException("Failed to store file on disk.");
        }

        TaskAttachment attachment = new TaskAttachment();
        attachment.setTaskId(taskId);
        attachment.setUserId(user.getId());
        attachment.setFileName(sanitizedName);
        // Store only the generated file name in the DB, not an absolute path
        attachment.setFilePath(storageFileName);
        attachment.setFileSize(fileSize);
        attachment.setContentType(getSafeContentType(sanitizedName));

        TaskAttachment saved;
        try {
            saved = attachmentDAO.save(attachment);
            if (saved == null) {
                throw new AppException("Failed to save attachment metadata to database.");
            }
        } catch (Exception e) {
            // On DB-save failure after writing the file, delete the orphan file
            try {
                Files.deleteIfExists(targetFile.toPath());
            } catch (IOException ignored) {}
            throw new AppException("Failed to save attachment metadata: " + e.getMessage());
        }
        saved.setUploaderName(user.getFullName());

        activityDAO.log(user.getId(), "TASK_ATTACHMENT_UPLOAD",
                user.getFullName() + " attached \"" + sanitizedName + "\" (" + saved.getFormattedFileSize() + ") to task #" + taskId + ".",
                "TASK", taskId);

        return saved;
    }

    /**
     * Deletes an attachment without requiring explicit storageDir.
     */
    public boolean deleteAttachment(int attachmentId, User user) throws AppException {
        return deleteAttachment(attachmentId, user, null);
    }

    /**
     * Deletes an attachment after verifying deletion permissions.
     */
    public boolean deleteAttachment(int attachmentId, User user, String storageDir) throws AppException {
        if (user == null) {
            throw new UnauthorizedAccessException("Authentication required.");
        }
        Optional<TaskAttachment> attOpt = attachmentDAO.findById(attachmentId);
        if (attOpt.isEmpty()) {
            throw new AppException("Attachment not found with ID: " + attachmentId);
        }
        TaskAttachment att = attOpt.get();

        Optional<Task> taskOpt = taskDAO.findById(att.getTaskId());
        if (taskOpt.isEmpty()) {
            throw new AppException("Task not found for attachment: " + attachmentId);
        }
        Task task = taskOpt.get();

        // Deletion permissions: Admin, Project Manager of project, or the user who uploaded it
        boolean canDelete = false;
        if (user.getRole() == Role.ADMIN) {
            canDelete = true;
        } else if (user.getRole() == Role.PROJECT_MANAGER) {
            canDelete = projectDAO.findById(task.getProjectId())
                    .map(p -> p.getManagerId() == user.getId())
                    .orElse(false);
        } else if (att.getUserId() == user.getId()) {
            canDelete = true;
        }

        if (!canDelete) {
            throw new UnauthorizedAccessException("You do not have permission to delete this attachment.");
        }

        boolean deleted = attachmentDAO.deleteById(attachmentId);
        if (!deleted) {
            throw new AppException("Failed to delete attachment from database.");
        }

        // Clean up file on disk if exists
        try {
            if (att.getFilePath() != null) {
                Path raw = Paths.get(att.getFilePath());
                if (raw.isAbsolute()) {
                    Files.deleteIfExists(raw);
                } else {
                    Path base = (storageDir != null && !storageDir.trim().isEmpty()) ? Paths.get(storageDir) : getBaseUploadDir();
                    Path fileToDelete = resolveStoredFile(base, att.getFilePath());
                    Files.deleteIfExists(fileToDelete);
                }
            }
        } catch (Exception ignored) {
            // Ignored; DB deletion is already committed
        }

        activityDAO.log(user.getId(), "TASK_ATTACHMENT_DELETE",
                user.getFullName() + " removed attachment \"" + att.getFileName() + "\" from task #" + task.getId() + ".",
                "TASK", task.getId());
        return true;
    }
}
