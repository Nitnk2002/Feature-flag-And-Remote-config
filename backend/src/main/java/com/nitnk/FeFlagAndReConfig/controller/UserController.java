package com.nitnk.FeFlagAndReConfig.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nitnk.FeFlagAndReConfig.dto.request.AuthRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.ForgotPasswordRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.GitHubCallbackRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.ResetPasswordRequest;
import com.nitnk.FeFlagAndReConfig.dto.request.UserSignupRequest;
import com.nitnk.FeFlagAndReConfig.dto.response.AuthResponse;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.services.OrganizationService;
import com.nitnk.FeFlagAndReConfig.services.ProjectService;
import com.nitnk.FeFlagAndReConfig.services.TeamService;
import com.nitnk.FeFlagAndReConfig.services.TokenRevocationService;
import com.nitnk.FeFlagAndReConfig.services.UserService;
import com.nitnk.FeFlagAndReConfig.utils.JwtUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Public signup, JWT login, password reset, and GitHub OAuth endpoints")
public class UserController {

    private static final String REFRESH_COOKIE_NAME = "ff_refresh_token";

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final UserService userService;
    private final ProjectService projectService;
    private final OrganizationService organizationService;
    private final JwtUtil jwtUtil;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final String githubClientId;
    private final String githubClientSecret;
    private final String githubRedirectUri;
    private TokenRevocationService tokenRevocationService;
    private TeamService teamService;
    private boolean requireSignupOtp;

    @Value("${app.auth.require-signup-otp:false}")
    public void setRequireSignupOtp(boolean requireSignupOtp) {
        this.requireSignupOtp = requireSignupOtp;
    }

    @Autowired(required = false)
    public void setTokenRevocationService(TokenRevocationService tokenRevocationService) {
        this.tokenRevocationService = tokenRevocationService;
    }

    @Autowired(required = false)
    public void setTeamService(TeamService teamService) {
        this.teamService = teamService;
    }

    public UserController(
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            UserService userService,
            ProjectService projectService,
            OrganizationService organizationService,
            JwtUtil jwtUtil) {
        this(authenticationManager, userDetailsService, userService, projectService, organizationService, jwtUtil,
                null, new ObjectMapper(), "", "", "http://localhost:3000/auth/github/callback");
    }

    @Autowired
    public UserController(
            AuthenticationManager authenticationManager,
            UserDetailsService userDetailsService,
            UserService userService,
            ProjectService projectService,
            OrganizationService organizationService,
            JwtUtil jwtUtil,
            Environment environment,
            ObjectMapper objectMapper,
            @Value("${GITHUB_CLIENT_ID:}") String githubClientId,
            @Value("${GITHUB_CLIENT_SECRET:}") String githubClientSecret,
            @Value("${GITHUB_REDIRECT_URI:http://localhost:3000/auth/github/callback}") String githubRedirectUri) {
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.userService = userService;
        this.projectService = projectService;
        this.organizationService = organizationService;
        this.jwtUtil = jwtUtil;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.githubClientId = githubClientId;
        this.githubClientSecret = githubClientSecret;
        this.githubRedirectUri = githubRedirectUri;
    }

    @Operation(summary = "Send 6-digit signup verification OTP via email")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Verification OTP generated and emailed"),
            @ApiResponse(responseCode = "400", description = "Invalid email or resend cooldown active"),
            @ApiResponse(responseCode = "409", description = "Email already registered")
    })
    @PostMapping("/signup/send-otp")
    public ResponseEntity<Map<String, Object>> sendSignupOtp(@RequestBody Map<String, String> payload) {
        String email = payload != null ? payload.get("email") : null;
        String name = payload != null ? payload.get("name") : null;
        UserService.SignupOtpResult result = userService.sendSignupOtp(email, name);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "A 6-digit verification code has been sent to your email.");
        body.put("emailSent", result.emailSent());
        if (!isProdProfile() && result.rawOtp() != null) {
            body.put("devOtp", result.rawOtp());
        }
        return ResponseEntity.ok(body);
    }

    @Operation(summary = "Verify 6-digit email OTP and create account")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Email verified and user registered"),
            @ApiResponse(responseCode = "400", description = "Invalid/expired OTP or validation error"),
            @ApiResponse(responseCode = "409", description = "Username or email already exists")
    })
    @PostMapping("/signup/verify")
    public ResponseEntity<Map<String, String>> verifySignupOtp(@Valid @RequestBody UserSignupRequest user) {
        userService.verifySignupOtpAndRegister(user);
        return new ResponseEntity<>(Map.of("message", "Email verified and account created successfully"), HttpStatus.CREATED);
    }

    @Operation(summary = "Register a new user", description = "Creates a user with the least-privileged VIEWER role (client-supplied role is ignored) and provisions an isolated organization and default project.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User registered successfully"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "409", description = "Username or normalized email already exists")
    })
    @PostMapping("/signup")
    public ResponseEntity<Map<String, String>> signup(@Valid @RequestBody UserSignupRequest user) {
        if (requireSignupOtp) {
            userService.verifySignupOtpAndRegister(user);
        } else {
            userService.saveEntry(user);
        }
        return new ResponseEntity<>(Map.of("message", "User registered successfully"), HttpStatus.CREATED);
    }

    @Operation(summary = "Authenticate and obtain JWT", description = "Validates credentials and returns a Bearer JWT alongside the user's organization and default project metadata.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authenticated successfully"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials")
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest authRequest) {
        String username = authRequest.getUsername().trim();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, authRequest.getPassword())
        );

        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
        String jwt = jwtUtil.generateToken(userDetails.getUsername());
        UserEntity user = userService.getUser(username);

        HttpHeaders headers = new HttpHeaders();
        if (tokenRevocationService != null) {
            String refreshToken = tokenRevocationService.issueRefreshToken(userDetails.getUsername());
            headers.add(HttpHeaders.SET_COOKIE, buildRefreshCookie(refreshToken, TokenRevocationService.REFRESH_TOKEN_TTL_SECONDS).toString());
        }
        return new ResponseEntity<>(buildAuthResponse(jwt, user, username), headers, HttpStatus.OK);
    }

    @Operation(summary = "Refresh access JWT using HttpOnly refresh token cookie or body")
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refreshToken(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, String> body) {
        if (tokenRevocationService == null) {
            throw new IllegalStateException("Refresh token service is unavailable");
        }
        String rawRefresh = extractRefreshToken(request, body);
        TokenRevocationService.RotatedRefreshResult rotated = tokenRevocationService.rotateRefreshToken(rawRefresh);

        UserDetails userDetails = userDetailsService.loadUserByUsername(rotated.username());
        String newJwt = jwtUtil.generateToken(userDetails.getUsername());
        UserEntity user = userService.getUser(rotated.username());

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, buildRefreshCookie(rotated.refreshToken(), TokenRevocationService.REFRESH_TOKEN_TTL_SECONDS).toString());
        return new ResponseEntity<>(buildAuthResponse(newJwt, user, rotated.username()), headers, HttpStatus.OK);
    }

    @Operation(summary = "Log out and revoke current JWT + refresh token in Redis")
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            HttpServletRequest request,
            @RequestBody(required = false) Map<String, String> body) {
        if (tokenRevocationService != null) {
            String authHeader = request.getHeader("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                String jwt = authHeader.substring(7).replaceAll("\\s+", "");
                try {
                    String jti = jwtUtil.extractJti(jwt);
                    long ttl = jwtUtil.getRemainingTtlSeconds(jwt);
                    tokenRevocationService.revokeAccessToken(jti, ttl);
                } catch (Exception ignored) {
                    // Already expired or invalid
                }
            }
            String rawRefresh = extractRefreshToken(request, body);
            if (rawRefresh != null) {
                tokenRevocationService.revokeRefreshToken(rawRefresh);
            }
        }

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.SET_COOKIE, buildRefreshCookie("", 0).toString());
        return new ResponseEntity<>(Map.of("message", "Logged out and session revoked successfully"), headers, HttpStatus.OK);
    }

    @Operation(summary = "Accept a team invitation token and join the organization")
    @PostMapping("/invitations/accept")
    public ResponseEntity<AuthResponse> acceptInvitation(@RequestBody Map<String, String> payload) {
        if (teamService == null) {
            throw new IllegalStateException("Team service is unavailable");
        }
        UserEntity user = teamService.acceptInvitation(
                payload.get("token"),
                payload.get("name"),
                payload.get("password"));
        String jwt = jwtUtil.generateToken(user.getUsername());
        HttpHeaders headers = new HttpHeaders();
        if (tokenRevocationService != null) {
            String refreshToken = tokenRevocationService.issueRefreshToken(user.getUsername());
            headers.add(HttpHeaders.SET_COOKIE, buildRefreshCookie(refreshToken, TokenRevocationService.REFRESH_TOKEN_TTL_SECONDS).toString());
        }
        return new ResponseEntity<>(buildAuthResponse(jwt, user, user.getUsername()), headers, HttpStatus.CREATED);
    }

    @Operation(summary = "Request a password reset token", description = "Generates a one-time 15-minute password reset token stored as a SHA-256 hash in Redis. Returns a generic message to avoid user enumeration.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reset request processed"),
            @ApiResponse(responseCode = "400", description = "Validation error")
    })
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String rawToken = userService.initiatePasswordReset(request.getUsername());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("message", "If an account exists for that username or email, a password reset code has been generated (valid for 15 minutes).");
        if (rawToken != null && !isProdProfile()) {
            body.put("devResetToken", rawToken);
        }
        return ResponseEntity.ok(body);
    }

    @Operation(summary = "Reset password with token", description = "Validates the one-time reset token from Redis and updates the user's password.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password reset successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid/expired token or validation error")
    })
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now sign in with your new password."));
    }

    @Operation(summary = "Get GitHub OAuth configuration", description = "Reports whether GitHub OAuth is configured on the server and returns the GitHub authorize URL when enabled.")
    @GetMapping("/github/config")
    public ResponseEntity<Map<String, Object>> githubConfig() {
        boolean configured = isGitHubConfigured();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enabled", configured);
        if (configured) {
            String authorizeUrl = "https://github.com/login/oauth/authorize"
                    + "?client_id=" + URLEncoder.encode(githubClientId, StandardCharsets.UTF_8)
                    + "&redirect_uri=" + URLEncoder.encode(githubRedirectUri, StandardCharsets.UTF_8)
                    + "&scope=" + URLEncoder.encode("read:user user:email", StandardCharsets.UTF_8);
            body.put("authorizeUrl", authorizeUrl);
        } else {
            body.put("authorizeUrl", null);
            body.put("message", "GitHub OAuth is not configured yet. Set GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET environment variables on the backend.");
        }
        return ResponseEntity.ok(body);
    }

    @Operation(summary = "Complete GitHub OAuth login", description = "Exchanges the GitHub authorization code for an access token, fetches the GitHub user profile, provisions or locates the account, and returns a JWT.")
    @PostMapping("/github/callback")
    public ResponseEntity<AuthResponse> githubCallback(@Valid @RequestBody GitHubCallbackRequest request) {
        if (!isGitHubConfigured()) {
            throw new IllegalArgumentException("GitHub OAuth is not configured on this server.");
        }
        try {
            HttpClient httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            String formBody = "client_id=" + URLEncoder.encode(githubClientId, StandardCharsets.UTF_8)
                    + "&client_secret=" + URLEncoder.encode(githubClientSecret, StandardCharsets.UTF_8)
                    + "&code=" + URLEncoder.encode(request.getCode().trim(), StandardCharsets.UTF_8)
                    + "&redirect_uri=" + URLEncoder.encode(githubRedirectUri, StandardCharsets.UTF_8);

            HttpRequest tokenReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://github.com/login/oauth/access_token"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody))
                    .build();

            HttpResponse<String> tokenRes = httpClient.send(tokenReq, HttpResponse.BodyHandlers.ofString());
            JsonNode tokenJson = objectMapper.readTree(tokenRes.body());
            String accessToken = tokenJson.path("access_token").asText("");
            if (accessToken.isBlank()) {
                throw new IllegalArgumentException("GitHub OAuth code is invalid or expired.");
            }

            HttpRequest userReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.github.com/user"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/vnd.github+json")
                    .header("Authorization", "Bearer " + accessToken)
                    .header("User-Agent", "FlagFlow-App")
                    .GET()
                    .build();

            HttpResponse<String> userRes = httpClient.send(userReq, HttpResponse.BodyHandlers.ofString());
            JsonNode userJson = objectMapper.readTree(userRes.body());
            String login = userJson.path("login").asText("");
            String name = userJson.path("name").asText(login);
            String email = userJson.path("email").asText("");

            if (email.isBlank()) {
                HttpRequest emailsReq = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.github.com/user/emails"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Accept", "application/vnd.github+json")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("User-Agent", "FlagFlow-App")
                        .GET()
                        .build();
                HttpResponse<String> emailsRes = httpClient.send(emailsReq, HttpResponse.BodyHandlers.ofString());
                JsonNode emailsJson = objectMapper.readTree(emailsRes.body());
                if (emailsJson.isArray()) {
                    for (JsonNode entry : emailsJson) {
                        if (entry.path("primary").asBoolean(false) && entry.path("verified").asBoolean(false)) {
                            email = entry.path("email").asText("");
                            break;
                        }
                    }
                }
            }

            UserEntity user = userService.findOrCreateOAuthUser(login, email, name);
            String jwt = jwtUtil.generateToken(user.getUsername());
            return ResponseEntity.ok(buildAuthResponse(jwt, user, user.getUsername()));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Unable to complete GitHub authentication. Please try again.");
        }
    }

    private AuthResponse buildAuthResponse(String jwt, UserEntity user, String fallbackUsername) {
        String orgId = user != null ? user.getOrgId() : null;
        var org = orgId != null ? organizationService.getOrgById(orgId) : null;
        var projects = orgId != null ? projectService.getProjectsByOrgId(orgId) : null;

        String projectId = null;
        String projectSlug = null;
        if (projects != null && !projects.isEmpty()) {
            projectId = projects.get(0).getId();
            projectSlug = projects.get(0).getSlug();
        }

        return new AuthResponse(
                jwt,
                user != null ? user.getId() : null,
                user != null ? user.getUsername() : fallbackUsername,
                user != null ? user.getName() : null,
                orgId,
                org != null ? org.getSlug() : null,
                projectId,
                projectSlug
        );
    }

    private boolean isGitHubConfigured() {
        return githubClientId != null && !githubClientId.isBlank()
                && githubClientSecret != null && !githubClientSecret.isBlank();
    }

    private ResponseCookie buildRefreshCookie(String value, long maxAgeSeconds) {
        boolean prod = isProdProfile();
        return ResponseCookie.from(REFRESH_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(prod)
                .sameSite(prod ? "None" : "Lax")
                .path("/api/auth")
                .maxAge(maxAgeSeconds)
                .build();
    }

    private String extractRefreshToken(HttpServletRequest request, Map<String, String> body) {
        if (request != null && request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (REFRESH_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        if (body != null && body.get("refreshToken") != null && !body.get("refreshToken").isBlank()) {
            return body.get("refreshToken");
        }
        return null;
    }

    private boolean isProdProfile() {
        return environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }
}
