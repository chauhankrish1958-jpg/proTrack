package com.protrack.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class SecurityHeadersFilterTest {

    private SecurityHeadersFilter filter;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    public void setUp() {
        filter = new SecurityHeadersFilter();
        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        chain = mock(FilterChain.class);
    }

    @Test
    @DisplayName("Filter applies all required security headers to responses")
    public void testAppliesAllSecurityHeaders() throws Exception {
        when(request.isSecure()).thenReturn(false);

        filter.doFilter(request, response, chain);

        verify(response).setHeader("X-Content-Type-Options", "nosniff");
        verify(response).setHeader("X-Frame-Options", "DENY");
        verify(response).setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        verify(response).setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");

        String expectedCsp = "default-src 'self'; script-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net; style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://fonts.googleapis.com; font-src 'self' https://cdn.jsdelivr.net https://fonts.gstatic.com; img-src 'self' data: https:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'";
        verify(response).setHeader("Content-Security-Policy", expectedCsp);

        verify(chain).doFilter(request, response);
    }

    @Test
    @DisplayName("Strict-Transport-Security (HSTS) is absent on plain HTTP")
    public void testHstsAbsentOnHttp() throws Exception {
        when(request.isSecure()).thenReturn(false);
        when(request.getHeader("X-Forwarded-Proto")).thenReturn("http");

        filter.doFilter(request, response, chain);

        verify(response, never()).setHeader(eq("Strict-Transport-Security"), anyString());
    }

    @Test
    @DisplayName("Strict-Transport-Security (HSTS) is present on HTTPS")
    public void testHstsPresentOnHttps() throws Exception {
        when(request.isSecure()).thenReturn(true);

        filter.doFilter(request, response, chain);

        verify(response).setHeader(eq("Strict-Transport-Security"), contains("max-age=31536000"));
    }
}
