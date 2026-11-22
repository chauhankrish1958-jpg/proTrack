package com.protrack.listener;

import com.protrack.util.DBConnection;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

/**
 * Servlet Context Listener responsible for managing the lifecycle of the
 * database connection pool (HikariCP). Ensures clean release of database connections
 * when the application is undeployed or Tomcat shuts down.
 */
public class DBPoolContextListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        sce.getServletContext().log("[DBPoolContextListener] ProTrack application context initialized.");

        // Configurable session cookie secure attribute from context param, system property, or env var
        String secureParam = sce.getServletContext().getInitParameter("protrack.session.cookie.secure");
        String secureProp = System.getProperty("protrack.session.cookie.secure", System.getenv("PROTRACK_SESSION_COOKIE_SECURE"));
        boolean isSecure = "true".equalsIgnoreCase(secureProp) || "true".equalsIgnoreCase(secureParam);
        try {
            sce.getServletContext().getSessionCookieConfig().setSecure(isSecure);
            sce.getServletContext().log("[DBPoolContextListener] Session cookie secure attribute set to: " + isSecure);
        } catch (IllegalStateException e) {
            sce.getServletContext().log("[DBPoolContextListener] Could not modify session cookie config dynamically: " + e.getMessage());
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        sce.getServletContext().log("[DBPoolContextListener] Closing HikariCP connection pool on application shutdown...");
        DBConnection.closePool();
        sce.getServletContext().log("[DBPoolContextListener] HikariCP connection pool closed.");
    }
}
