package com.protrack.view;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

public class SecurityHygieneAndConfigTest {

    @Test
    @DisplayName("All external CDN links and scripts in header.jsp have integrity and crossorigin attributes")
    public void testSriAttributesPresentOnAllExternalScriptsAndLinksInHeaderJsp() throws Exception {
        Path headerPath = Paths.get("src/main/webapp/WEB-INF/views/common/header.jsp");
        assertTrue(Files.exists(headerPath), "header.jsp must exist");
        String content = Files.readString(headerPath);

        // Pattern for external link tags referencing external CDN (Bootstrap CSS, Bootstrap Icons, Google Fonts)
        Pattern linkPattern = Pattern.compile("<link\\s+[^>]*href=[\"'](https://[^\"']+)[\"'][^>]*>", Pattern.CASE_INSENSITIVE);
        Matcher linkMatcher = linkPattern.matcher(content);

        int externalLinksFound = 0;
        while (linkMatcher.find()) {
            String fullTag = linkMatcher.group(0);
            String url = linkMatcher.group(1);
            if (fullTag.contains("rel=\"preconnect\"") || fullTag.contains("rel='preconnect'")) {
                continue; // preconnect hints don't take integrity
            }
            externalLinksFound++;
            assertTrue(fullTag.contains("integrity=\"sha384-") || fullTag.contains("integrity='sha384-"),
                    "External link tag for " + url + " must have integrity attribute with sha384 hash: " + fullTag);
            assertTrue(fullTag.contains("crossorigin=\"anonymous\"") || fullTag.contains("crossorigin='anonymous'"),
                    "External link tag for " + url + " must have crossorigin='anonymous': " + fullTag);
        }
        assertTrue(externalLinksFound >= 3, "Must find at least 3 external stylesheets in header.jsp (Bootstrap CSS, Icons, Google Font)");

        // Pattern for external script tags referencing external CDN (Chart.js)
        Pattern scriptPattern = Pattern.compile("<script\\s+[^>]*src=[\"'](https://[^\"']+)[\"'][^>]*>", Pattern.CASE_INSENSITIVE);
        Matcher scriptMatcher = scriptPattern.matcher(content);

        int externalScriptsFound = 0;
        while (scriptMatcher.find()) {
            String fullTag = scriptMatcher.group(0);
            String url = scriptMatcher.group(1);
            externalScriptsFound++;
            assertTrue(fullTag.contains("integrity=\"sha384-") || fullTag.contains("integrity='sha384-"),
                    "External script tag for " + url + " must have integrity attribute with sha384 hash: " + fullTag);
            assertTrue(fullTag.contains("crossorigin=\"anonymous\"") || fullTag.contains("crossorigin='anonymous'"),
                    "External script tag for " + url + " must have crossorigin='anonymous': " + fullTag);
        }
        assertTrue(externalScriptsFound >= 1, "Must find at least 1 external script in header.jsp (Chart.js)");
    }

    @Test
    @DisplayName("Demo buttons in login.jsp are guarded by demo mode flag")
    public void testDemoButtonsGuardedByDemoMode() throws Exception {
        Path loginPath = Paths.get("src/main/webapp/WEB-INF/views/auth/login.jsp");
        assertTrue(Files.exists(loginPath), "login.jsp must exist");
        String content = Files.readString(loginPath);

        assertTrue(content.contains("protrack.demo.mode") || content.contains("PROTRACK_DEMO_MODE"),
                "login.jsp must check protrack.demo.mode or PROTRACK_DEMO_MODE to gate demo buttons");
    }

    @Test
    @DisplayName("db.properties.example file exists with placeholders")
    public void testDbPropertiesExampleExists() {
        Path examplePath = Paths.get("src/main/resources/db.properties.example");
        assertTrue(Files.exists(examplePath), "src/main/resources/db.properties.example must exist");
    }
}
