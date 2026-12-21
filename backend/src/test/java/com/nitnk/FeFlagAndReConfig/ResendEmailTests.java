package com.nitnk.FeFlagAndReConfig;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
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
}
