package com.nitnk.FeFlagAndReConfig.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.utils.FlagFlowEmailTemplates;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Transactional email service backed by the Resend HTTPS API (https://api.resend.com/emails).
 * Fails open with a warning log if RESEND_API_KEY is unconfigured or delivery encounters an error,
 * and never logs API keys, reset codes, or invitation tokens.
 */
@Service
@Slf4j
public class ResendEmailService {

    private static final String DEFAULT_RESEND_URL = "https://api.resend.com/emails";

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String fromEmail;
    private final String frontendBaseUrl;
    private final String resendEndpointUrl;

    @Autowired
    public ResendEmailService(
            ObjectMapper objectMapper,
            @Value("${resend.api-key:}") String apiKey,
            @Value("${resend.from-email:FlagFlow <onboarding@resend.dev>}") String fromEmail,
            @Value("${app.frontend-url:http://localhost:3000}") String frontendBaseUrl) {
        this(
                objectMapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                apiKey,
                fromEmail,
                frontendBaseUrl,
                DEFAULT_RESEND_URL
        );
    }

    public ResendEmailService(
            ObjectMapper objectMapper,
            HttpClient httpClient,
            String apiKey,
            String fromEmail,
            String frontendBaseUrl,
            String resendEndpointUrl) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.fromEmail = (fromEmail != null && !fromEmail.isBlank()) ? fromEmail.trim() : "FlagFlow <onboarding@resend.dev>";
        this.frontendBaseUrl = stripTrailingSlash(frontendBaseUrl != null && !frontendBaseUrl.isBlank()
                ? frontendBaseUrl.trim()
                : "http://localhost:3000");
        this.resendEndpointUrl = (resendEndpointUrl != null && !resendEndpointUrl.isBlank())
                ? resendEndpointUrl.trim()
                : DEFAULT_RESEND_URL;
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public boolean sendSignupOtpEmail(String toEmail, String recipientName, String otpCode) {
        if (toEmail == null || toEmail.isBlank() || !toEmail.contains("@")) {
            return false;
        }
        FlagFlowEmailTemplates.EmailContent content =
                FlagFlowEmailTemplates.buildSignupOtpEmail(recipientName, otpCode);
        return sendEmail(toEmail.trim(), content);
    }

    public boolean sendPasswordResetEmail(String toEmail, String recipientName, String rawResetToken) {
        if (toEmail == null || toEmail.isBlank() || !toEmail.contains("@")) {
            log.debug("Skipping password reset email: no valid email address on account");
            return false;
        }
        String resetUrl = frontendBaseUrl + "/forgot-password?token="
                + URLEncoder.encode(rawResetToken, StandardCharsets.UTF_8);
        FlagFlowEmailTemplates.EmailContent content =
                FlagFlowEmailTemplates.buildPasswordResetEmail(recipientName, rawResetToken, resetUrl);
        return sendEmail(toEmail.trim(), content);
    }

    public boolean sendTeamInvitationEmail(
            String toEmail,
            String orgName,
            String inviterName,
            String role,
            String rawInviteToken) {
        if (toEmail == null || toEmail.isBlank() || !toEmail.contains("@")) {
            log.debug("Skipping team invitation email: invalid recipient email");
            return false;
        }
        String acceptUrl = frontendBaseUrl + "/accept-invite?token="
                + URLEncoder.encode(rawInviteToken, StandardCharsets.UTF_8);
        FlagFlowEmailTemplates.EmailContent content =
                FlagFlowEmailTemplates.buildTeamInviteEmail(orgName, inviterName, role, rawInviteToken, acceptUrl);
        return sendEmail(toEmail.trim(), content);
    }

    public boolean sendEmail(String toEmail, FlagFlowEmailTemplates.EmailContent content) {
        if (!isConfigured()) {
            log.info("Resend email delivery skipped (RESEND_API_KEY not configured)");
            return false;
        }
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("from", fromEmail);
            payload.put("to", List.of(toEmail));
            payload.put("subject", content.subject());
            payload.put("html", content.html());
            payload.put("text", content.text());

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(resendEndpointUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Email '{}' dispatched via Resend (HTTP {})", content.subject(), response.statusCode());
                return true;
            }
            log.warn("Resend rejected email '{}' with HTTP {}: {}", content.subject(), response.statusCode(), response.body());
            return false;
        } catch (Exception e) {
            log.warn("Failed to send email '{}' via Resend: {}", content.subject(), e.getMessage());
            return false;
        }
    }

    private static String stripTrailingSlash(String url) {
        String result = url;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
