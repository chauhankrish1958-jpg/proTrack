# ProTrack Security Policy & Controls Architecture

## 1. Vulnerability Disclosure Policy

Security is a foundational priority for ProTrack. If you discover a security vulnerability in this project:
- Please report it responsibly by contacting the engineering security team.
- Do not disclose the vulnerability publicly or in public issue trackers until an assessment has been made and a patch has been prepared.
- Provide detailed steps to reproduce, including HTTP requests, payloads, and environment details.

---

## 2. Security Architecture & Implemented Controls

ProTrack is engineered with defense-in-depth across the web tier, application/service layer, and data persistence tier.

### A. Authentication & Credential Security
- **Industry-Standard Password Hashing:** Powered by `at.favre.lib:bcrypt` with Blowfish cost factor 12. Password hashes are generated using cryptographically secure salts.
- **On-Login Legacy Migration:** Any user with legacy or outdated hashes is authenticated through an isolated, deprecated fallback check (`LegacyBrokenBCrypt`) and immediately re-hashed and updated in the database with the compliant BCrypt algorithm.
- **Timing & Account Enumeration Mitigation:** For login attempts with non-existent email addresses, `AuthService` executes a dummy BCrypt cost-12 verification to ensure response times are identical. Account deactivation notices are only returned after password verification succeeds.
- **Memory-Bounded Rate Limiting:** `LoginAttemptTracker` enforces a 15-minute sliding window decay with a 15-minute lockout period after 5 consecutive failed attempts. Failed attempts are tracked independently per email and per client IP (defeating both credential stuffing and IP rotation attacks). The tracking cache is bounded to 5,000 entries with automatic expired entry eviction to prevent memory exhaustion DoS.
- **Session Security & Fixation Defense:** 
  - `request.changeSessionId()` rotates session IDs upon successful authentication to defeat session fixation.
  - Session User objects store cleared/blank password fields, preventing password hash leakage into session serializers or dumps.
  - Session cookies enforce `HttpOnly`, `SameSite=Lax`, and configurable `Secure` flags (`protrack.session.cookie.secure`).

### B. Authorization & Role-Based Access Control (RBAC)
- **Role Enforcement:** Three distinct roles: `ADMIN`, `PROJECT_MANAGER`, and `TEAM_MEMBER`.
- **Defense-in-Depth:** Authorization is checked both at the `AuthenticationFilter` pipeline and within individual servlets (`UserServlet`, `SettingsServlet`, `TaskServlet`, `ProjectServlet`, `ExportServlet`).
- **Public Self-Registration Guard:** Self-registration is strictly restricted to `TEAM_MEMBER`. The `AuthService.registerPublicUser()` API rejects any role parameter. Role assignment is accessible only to authenticated Administrators via `UserService.createUser`.
- **Project Manager Scoping:** Project Managers can only view, edit, delete, log time for, update status for, and export tasks belonging to projects where they are assigned as the manager (`manager_id`). Cross-project moving of tasks into unmanaged projects is strictly forbidden.
- **Team Member Isolation:** Team members can only view assigned projects, view assigned tasks, and log time or update status on tasks assigned directly to their `userId`.
- **Audit Feed Role Scoping:** `ActivityServlet` and `ActivityDAO.findScoped` filter audit logs at the SQL query level:
  - Administrators: Full audit feed across all entities.
  - Project Managers: Events on owned projects and tasks, plus own actions.
  - Team Members: Events on assigned projects and tasks, plus own actions (sensitive login/credential events of other users are hidden).

### C. Injection Defenses & Data Integrity
- **SQL Injection Prevention:** 100% of database interactions employ parameterized JDBC `PreparedStatement` with bound placeholders (`?`).
- **SQL LIKE Wildcard Neutralization:** `ValidationUtil.escapeLikePattern()` escapes `%`, `_`, and `\` before constructing LIKE query wildcards in `TaskDAOImpl`, `ProjectDAOImpl`, and `UserDAOImpl`.
- **CSV / Formula Injection Defense:** `ReportExportService` sanitizes spreadsheet cell values beginning with `=, +, -, @, \t, \r` by prefixing them with a single quote (`'`), neutralizing spreadsheet formula execution in Microsoft Excel and Google Sheets while preserving RFC 4180 quotation and numeric integrity.
- **Cross-Site Scripting (XSS) Neutralization:** All dynamic user data in JSPs is contextually escaped at render time using `<%= ValidationUtil.escapeXml(...) %>`, neutralizing `<script>`, HTML tag injection, attribute breakout, and `javascript:` URIs without database corruption or double-escaping issues.
- **CSRF Defense:** State-changing `POST` requests require a cryptographically random per-session token generated via `SecureRandom` and validated by `AuthenticationFilter`.

### D. File Upload & Attachment Security
- **External Storage Base Directory:** Uploads are stored outside the web root (`PROTRACK_UPLOAD_DIR` or `${user.home}/protrack-uploads`). Base path writability is verified on startup.
- **Path Traversal Defense:** Stored file names are normalized and strictly validated with `base.resolve(storedFileName).normalize()` ensuring resolved paths remain children of the base directory. Database records store only generated file names.
- **Magic Byte & Extension Validation:** Uploaded files must match their declared extension via magic-byte inspection (PNG, JPEG, GIF, PDF, ZIP, DOCX, XLSX). SVG files are disallowed to prevent stored SVG-based XSS.
- **Safe Attachment Download Headers:** Responses enforce `X-Content-Type-Options: nosniff`, RFC 6266 `Content-Disposition: attachment; filename*="UTF-8''..."`, and MIME types derived strictly from an internal server-side allowlist.
- **Orphan File Cleanup:** In the event of a database failure after file writing, the written file is automatically removed from disk.

### E. Profile Picture Handling
- **Server-Side Validation:** Uploaded profile images are validated in `UserService` to accept only `data:image/(png|jpeg|webp);base64,...` format with valid magic bytes and decoded size &le; 200 KB, or an HTTPS URL &le; 500 characters. SVG, JavaScript, HTML, and HTTP schemes are rejected.
- **Dedicated Avatar Endpoint:** Images are served through an authenticated endpoint `GET /profile/avatar` returning raw image bytes with `nosniff` and `Cache-Control: private`. Large image strings are excluded from session User objects.
- **Client-Side Downscaling:** Client-side HTML5 canvas downscales user images to a maximum of 256x256 prior to base64 encoding and submission.

### F. HTTP Security Headers & Subresource Integrity
- **`SecurityHeadersFilter`:** Registered as the first filter in `web.xml`, applying:
  - `X-Content-Type-Options: nosniff`
  - `X-Frame-Options: DENY`
  - `Referrer-Policy: strict-origin-when-cross-origin`
  - `Permissions-Policy: camera=(), microphone=(), geolocation=()`
  - `Strict-Transport-Security: max-age=31536000; includeSubDomains` (when request is secure)
  - `Content-Security-Policy: default-src 'self'; script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; ...`
- **Subresource Integrity (SRI):** All external CDN resources (Bootstrap 5, Bootstrap Icons, Chart.js, Google Fonts) specify SHA-384 cryptographic integrity hashes and `crossorigin="anonymous"`.

---

## 3. Configuration & Deployment Hygiene

- **Database Credentials:** Default plain-text credentials (`root/root`) are removed from production configuration. Environment variables `DB_URL`, `DB_USER`, and `DB_PASSWORD` take precedence. A template configuration is provided in `db.properties.example`.
- **Demo Mode Isolation:** Quick-login demo buttons and test credentials on the login screen are disabled by default in production and only displayed when `PROTRACK_DEMO_MODE=true` or `-Dprotrack.demo.mode=true` is enabled.
- **Clean Dependencies:** Committed vendor JARs under `src/main/webapp/WEB-INF/lib` and unused H2 database packages have been eliminated. Build dependencies are strictly managed through Maven `pom.xml`.

---

## 4. Known Limitations & Future Roadmap

1. **Content Security Policy Inline Scripts:** The JSP views currently rely on script snippets for Chart.js rendering and modals, accommodated via `'unsafe-inline'` in the CSP. Future releases will migrate remaining inline script blocks into bundled external assets with cryptographic per-request nonces.
2. **Clustering & Distributed State:** In-memory rate limiting (`LoginAttemptTracker`) and the overdue task scanner (`OverdueTaskScanner`) operate within the local JVM. For multi-node clustered deployments, a distributed store (e.g. Redis) is recommended for session state and rate limiting.
