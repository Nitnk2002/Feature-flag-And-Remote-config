package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.dto.request.UserSignupRequest;
import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.entity.ProjectEntity;
import com.nitnk.FeFlagAndReConfig.entity.TeamInvitationEntity;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.repository.OrganizationRepository;
import com.nitnk.FeFlagAndReConfig.repository.TeamInvitationRepository;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import com.nitnk.FeFlagAndReConfig.services.OrganizationService;
import com.nitnk.FeFlagAndReConfig.services.ProjectService;
import com.nitnk.FeFlagAndReConfig.services.RedisService;
import com.nitnk.FeFlagAndReConfig.services.ResendEmailService;
import com.nitnk.FeFlagAndReConfig.services.TeamService;
import com.nitnk.FeFlagAndReConfig.services.UserService;
import com.nitnk.FeFlagAndReConfig.utils.FlagFlowEmailTemplates;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResendEmailTests {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private OrganizationService organizationService;
    @Mock private ProjectService projectService;
    @Mock private RedisService redisService;
    @Mock private TeamInvitationRepository invitationRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private ResendEmailService mockResendEmailService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void templates_matchFlagFlowThemeAndEscapeUntrustedInput() {
        FlagFlowEmailTemplates.EmailContent reset = FlagFlowEmailTemplates.buildPasswordResetEmail(
                "<script>alert(1)</script>",
                "tok_abc_123",
                "https://flagflow.dev/forgot-password?token=tok_abc_123"
        );
        assertEquals("Reset your FlagFlow password", reset.subject());
        assertTrue(reset.html().contains("#111318"));
        assertTrue(reset.html().contains("#0070f3"));
        assertTrue(reset.html().contains("FlagFlow"));
        assertTrue(reset.html().contains("tok_abc_123"));
        assertTrue(reset.html().contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(reset.html().contains("<script>alert(1)</script>"));
        assertTrue(reset.text().contains("https://flagflow.dev/forgot-password?token=tok_abc_123"));

        FlagFlowEmailTemplates.EmailContent invite = FlagFlowEmailTemplates.buildTeamInviteEmail(
                "Acme <Corp>",
                "Alice",
                "EDITOR",
                "inv_xyz_789",
                "https://flagflow.dev/accept-invite?token=inv_xyz_789"
        );
        assertTrue(invite.subject().contains("Acme <Corp>"));
        assertTrue(invite.html().contains("Acme &lt;Corp&gt;"));
        assertTrue(invite.html().contains("EDITOR"));
        assertTrue(invite.html().contains("Accept Invitation"));
        assertTrue(invite.text().contains("inv_xyz_789"));

        FlagFlowEmailTemplates.EmailContent otp = FlagFlowEmailTemplates.buildSignupOtpEmail("Ada", "482913");
        assertEquals("Your FlagFlow verification code: 482913", otp.subject());
        assertTrue(otp.html().contains("#111318"));
        assertTrue(otp.html().contains("482913"));
        assertTrue(otp.text().contains("482913"));
    }

    @Test
    void resendEmailService_skipsWhenApiKeyBlank_andPostsThemedPayloadWhenConfigured() throws IOException {
        ResendEmailService unconfigured = new ResendEmailService(
                objectMapper,
                "",
                "FlagFlow <onboarding@resend.dev>",
                "https://flagflow.dev"
        );
        assertFalse(unconfigured.isConfigured());
        assertFalse(unconfigured.sendPasswordResetEmail("user@example.com", "Alice", "tok_123"));

        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"id\":\"email_123\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/emails";
            ResendEmailService configured = new ResendEmailService(
                    objectMapper,
                    HttpClient.newHttpClient(),
                    "re_test_api_key",
                    "FlagFlow <noreply@flagflow.dev>",
                    "https://flagflow.dev/",
                    endpoint
            );
            assertTrue(configured.isConfigured());

            boolean sent = configured.sendTeamInvitationEmail(
                    "bob@example.com",
                    "Acme Org",
                    "Alice",
                    "admin",
                    "inv_token_99"
            );
            assertTrue(sent);
            assertEquals("Bearer re_test_api_key", capturedAuth.get());

            JsonNode json = objectMapper.readTree(capturedBody.get());
            assertEquals("FlagFlow <noreply@flagflow.dev>", json.get("from").asText());
            assertEquals("bob@example.com", json.get("to").get(0).asText());
            assertTrue(json.get("subject").asText().contains("Acme Org"));
            assertTrue(json.get("html").asText().contains("https://flagflow.dev/accept-invite?token=inv_token_99"));
            assertTrue(json.get("html").asText().contains("#111318"));
            assertTrue(json.get("text").asText().contains("inv_token_99"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void resendEmailService_handlesHttpErrorGracefully() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/emails", exchange -> {
            byte[] resp = "{\"message\":\"invalid api key\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(401, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });
        server.start();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/emails";
            ResendEmailService service = new ResendEmailService(
                    objectMapper,
                    HttpClient.newHttpClient(),
                    "re_bad_key",
                    "FlagFlow <onboarding@resend.dev>",
                    "https://flagflow.dev",
                    endpoint
            );
            assertFalse(service.sendPasswordResetEmail("alice@example.com", "Alice", "tok_123"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void userServiceAndTeamService_triggerResendEmails() {
        UserService userService = new UserService(
                userRepository, passwordEncoder, organizationService, projectService, redisService);
        userService.setResendEmailService(mockResendEmailService);

        UserEntity user = new UserEntity();
        user.setUsername("alice@example.com");
        user.setName("Alice");
        when(userRepository.findByUsername("alice@example.com")).thenReturn(user);

        String resetToken = userService.initiatePasswordReset("alice@example.com");
        assertNotNull(resetToken);
        verify(mockResendEmailService).sendPasswordResetEmail("alice@example.com", "Alice", resetToken);

        TeamService teamService = new TeamService(
                userRepository, invitationRepository, organizationRepository, passwordEncoder);
        teamService.setResendEmailService(mockResendEmailService);

        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-1");
        org.setName("Acme Corp");
        when(organizationRepository.findById("org-1")).thenReturn(Optional.of(org));
        when(invitationRepository.existsByOrgIdAndEmailAndStatus("org-1", "bob@example.com", "PENDING")).thenReturn(false);
        when(invitationRepository.save(any(TeamInvitationEntity.class))).thenAnswer(inv -> {
            TeamInvitationEntity saved = inv.getArgument(0);
            saved.setId("inv-1");
            return saved;
        });
        when(mockResendEmailService.sendTeamInvitationEmail(
                eq("bob@example.com"), eq("Acme Corp"), eq("Alice"), eq("EDITOR"), anyString()))
                .thenReturn(true);

        UserEntity inviter = new UserEntity();
        inviter.setName("Alice");
        inviter.setRole(UserRole.OWNER);

        Map<String, Object> inviteResp = teamService.inviteMember("org-1", "bob@example.com", UserRole.EDITOR, inviter);
        assertEquals(true, inviteResp.get("emailSent"));
        verify(mockResendEmailService).sendTeamInvitationEmail(
                eq("bob@example.com"),
                eq("Acme Corp"),
                eq("Alice"),
                eq("EDITOR"),
                eq((String) inviteResp.get("inviteToken"))
        );
    }

    @Test
    void signupOtp_sendsThemedEmail_verifiesOnce_andBlocksInvalidAttempts() {
        UserService userService = new UserService(
                userRepository, passwordEncoder, organizationService, projectService, redisService);
        userService.setResendEmailService(mockResendEmailService);

        when(userRepository.existsByEmail("ada@flagflow.dev")).thenReturn(false);
        when(userRepository.existsByUsername("ada@flagflow.dev")).thenReturn(false);
        when(redisService.get("SIGNUP-OTP-CD:ada@flagflow.dev", String.class)).thenReturn(null);
        when(mockResendEmailService.sendSignupOtpEmail(eq("ada@flagflow.dev"), eq("Ada"), anyString()))
                .thenReturn(true);

        UserService.SignupOtpResult otpResult = userService.sendSignupOtp("ada@flagflow.dev", "Ada");
        assertTrue(otpResult.emailSent());
        assertTrue(otpResult.rawOtp().matches("^\\d{6}$"));
        verify(mockResendEmailService).sendSignupOtpEmail("ada@flagflow.dev", "Ada", otpResult.rawOtp());

        ArgumentCaptor<String> storedCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisService).set(eq("SIGNUP-OTP:ada@flagflow.dev"), storedCaptor.capture(), eq(600L));
        String storedRecord = storedCaptor.getValue();
        assertFalse(storedRecord.contains(otpResult.rawOtp()), "Raw OTP must never be stored in Redis");

        // Wrong OTP fails and increments attempt counter
        when(redisService.get("SIGNUP-OTP:ada@flagflow.dev", String.class)).thenReturn(storedRecord);
        UserSignupRequest badReq = new UserSignupRequest();
        badReq.setName("Ada");
        badReq.setUsername("ada@flagflow.dev");
        badReq.setEmail("ada@flagflow.dev");
        badReq.setPassword("StrongPass123!");
        badReq.setOtp("000000".equals(otpResult.rawOtp()) ? "111111" : "000000");

        assertThrows(IllegalArgumentException.class, () -> userService.verifySignupOtpAndRegister(badReq));
        verify(userRepository, never()).save(any());

        // Correct OTP succeeds and sets emailVerified = true
        when(redisService.get("SIGNUP-OTP:ada@flagflow.dev", String.class)).thenReturn(storedRecord);
        OrganizationEntity org = new OrganizationEntity();
        org.setId("org-ada");
        ProjectEntity proj = new ProjectEntity();
        proj.setId("proj-ada");
        when(organizationService.getOrgBySlug("ada")).thenReturn(null);
        when(organizationService.createOrganization(anyString(), eq("ada"), eq("hobby"))).thenReturn(org);
        when(projectService.createProject(eq("org-ada"), anyString(), eq("web-app"), anyString())).thenReturn(proj);
        when(passwordEncoder.encode("StrongPass123!")).thenReturn("$2a$hashed");

        UserSignupRequest goodReq = new UserSignupRequest();
        goodReq.setName("Ada");
        goodReq.setUsername("ada@flagflow.dev");
        goodReq.setEmail("ada@flagflow.dev");
        goodReq.setPassword("StrongPass123!");
        goodReq.setOtp(otpResult.rawOtp());

        userService.verifySignupOtpAndRegister(goodReq);

        ArgumentCaptor<UserEntity> savedCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).save(savedCaptor.capture());
        assertTrue(savedCaptor.getValue().isEmailVerified());
        assertEquals(UserRole.VIEWER, savedCaptor.getValue().getRole());
        verify(redisService).delete("SIGNUP-OTP:ada@flagflow.dev");
    }
}
