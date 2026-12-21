package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.dto.request.UserSignupRequest;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private static final String PASSWORD_RESET_PREFIX = "PWD-RESET:";
    private static final long PASSWORD_RESET_TTL_SECONDS = 900L; // 15 minutes
    private static final String SIGNUP_OTP_PREFIX = "SIGNUP-OTP:";
    private static final String SIGNUP_OTP_COOLDOWN_PREFIX = "SIGNUP-OTP-CD:";
    private static final long SIGNUP_OTP_TTL_SECONDS = 600L; // 10 minutes
    private static final long SIGNUP_OTP_COOLDOWN_SECONDS = 60L;
    private static final int SIGNUP_OTP_MAX_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public record SignupOtpResult(String rawOtp, boolean emailSent) {
    }

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationService organizationService;
    private final ProjectService projectService;
    private final RedisService redisService;
    private ResendEmailService resendEmailService;

    @Autowired(required = false)
    public void setResendEmailService(ResendEmailService resendEmailService) {
        this.resendEmailService = resendEmailService;
    }

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            OrganizationService organizationService,
            ProjectService projectService) {
        this(userRepository, passwordEncoder, organizationService, projectService, null);
    }

    @Autowired
    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            OrganizationService organizationService,
            ProjectService projectService,
            RedisService redisService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.organizationService = organizationService;
        this.projectService = projectService;
        this.redisService = redisService;
    }

    public void saveEntry(UserSignupRequest user) {
        saveEntry(user, false);
    }

    private void saveEntry(UserSignupRequest user, boolean emailVerified) {
        String normalizedUsername = user.getUsername() != null ? user.getUsername().trim() : null;
        String normalizedEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase(Locale.ROOT) : null;

        if (normalizedUsername == null || normalizedUsername.isBlank()) {
            throw new IllegalArgumentException("Username is required");
        }
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateResourceException("Username already exists: " + normalizedUsername);
        }
        if (normalizedEmail != null && !normalizedEmail.isBlank() && userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("Email already exists: " + normalizedEmail);
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setName(user.getName());
        userEntity.setUsername(normalizedUsername);
        userEntity.setEmail(normalizedEmail);
        userEntity.setPassword(passwordEncoder.encode(user.getPassword()));
        // Never allow clients to self-assign privileged roles during public signup
        userEntity.setRole(UserRole.VIEWER);
        userEntity.setEmailVerified(emailVerified);
        userEntity.setCreatedAt(LocalDateTime.now());

        provisionOrgAndProject(userEntity);
        userRepository.save(userEntity);
    }

    public SignupOtpResult sendSignupOtp(String email, String name) {
        if (redisService == null) {
            throw new IllegalStateException("Email verification service is unavailable");
        }
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(normalizedEmail) || userRepository.existsByUsername(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists: " + normalizedEmail);
        }

        String cooldownKey = SIGNUP_OTP_COOLDOWN_PREFIX + normalizedEmail;
        if (redisService.get(cooldownKey, String.class) != null) {
            throw new IllegalArgumentException("Please wait 60 seconds before requesting another verification code.");
        }

        int code = 100000 + SECURE_RANDOM.nextInt(900000);
        String rawOtp = String.valueOf(code);
        String otpKey = SIGNUP_OTP_PREFIX + normalizedEmail;
        redisService.set(otpKey, sha256Hex(rawOtp) + ":0", SIGNUP_OTP_TTL_SECONDS);
        redisService.set(cooldownKey, "1", SIGNUP_OTP_COOLDOWN_SECONDS);

        boolean emailSent = resendEmailService != null
                && resendEmailService.sendSignupOtpEmail(normalizedEmail, name, rawOtp);
        return new SignupOtpResult(rawOtp, emailSent);
    }

    public void verifySignupOtpAndRegister(UserSignupRequest user) {
        if (redisService == null) {
            throw new IllegalStateException("Email verification service is unavailable");
        }
        String email = user.getEmail() != null && !user.getEmail().isBlank()
                ? user.getEmail()
                : user.getUsername();
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String rawOtp = user.getOtp() != null ? user.getOtp().trim() : "";
        if (!rawOtp.matches("^\\d{6}$")) {
            throw new IllegalArgumentException("A valid 6-digit verification code is required");
        }

        String otpKey = SIGNUP_OTP_PREFIX + normalizedEmail;
        String stored = redisService.get(otpKey, String.class);
        if (stored == null || !stored.contains(":")) {
            throw new IllegalArgumentException("Verification code expired or not found. Please request a new code.");
        }

        String[] parts = stored.split(":", 2);
        String expectedHash = parts[0];
        int attempts;
        try {
            attempts = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            attempts = 0;
        }
        if (attempts >= SIGNUP_OTP_MAX_ATTEMPTS) {
            redisService.delete(otpKey);
            throw new IllegalArgumentException("Too many invalid attempts. Please request a new verification code.");
        }

        String candidateHash = sha256Hex(rawOtp);
        boolean matches = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                candidateHash.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            int nextAttempts = attempts + 1;
            if (nextAttempts >= SIGNUP_OTP_MAX_ATTEMPTS) {
                redisService.delete(otpKey);
                throw new IllegalArgumentException("Too many invalid attempts. Please request a new verification code.");
            }
            redisService.set(otpKey, expectedHash + ":" + nextAttempts, SIGNUP_OTP_TTL_SECONDS);
            throw new IllegalArgumentException("Invalid verification code");
        }

        redisService.delete(otpKey);
        redisService.delete(SIGNUP_OTP_COOLDOWN_PREFIX + normalizedEmail);
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            user.setEmail(normalizedEmail);
        }
        saveEntry(user, true);
    }

    public UserEntity findOrCreateOAuthUser(String username, String email, String displayName) {
        String normalizedUsername = username != null ? username.trim() : null;
        String normalizedEmail = email != null && !email.isBlank() ? email.trim().toLowerCase() : null;

        UserEntity existing = normalizedUsername != null ? userRepository.findByUsername(normalizedUsername) : null;
        if (existing == null && normalizedEmail != null) {
            existing = userRepository.findByEmail(normalizedEmail);
        }
        if (existing == null && normalizedEmail != null) {
            existing = userRepository.findByUsername(normalizedEmail);
        }
        if (existing != null) {
            return existing;
        }

        String finalUsername = normalizedEmail != null ? normalizedEmail : normalizedUsername;
        if (finalUsername == null || finalUsername.isBlank()) {
            throw new IllegalArgumentException("Unable to determine account identity from GitHub");
        }

        UserEntity userEntity = new UserEntity();
        userEntity.setName(displayName != null && !displayName.isBlank() ? displayName : finalUsername);
        userEntity.setUsername(finalUsername);
        userEntity.setEmail(normalizedEmail);
        byte[] randomSecret = new byte[32];
        SECURE_RANDOM.nextBytes(randomSecret);
        userEntity.setPassword(passwordEncoder.encode(Base64.getUrlEncoder().withoutPadding().encodeToString(randomSecret)));
        userEntity.setRole(UserRole.VIEWER);
        userEntity.setEmailVerified(normalizedEmail != null);
        userEntity.setCreatedAt(LocalDateTime.now());

        provisionOrgAndProject(userEntity);
        return userRepository.save(userEntity);
    }

    public String initiatePasswordReset(String identifier) {
        if (identifier == null || identifier.isBlank() || redisService == null) {
            return null;
        }
        String trimmed = identifier.trim();
        UserEntity user = userRepository.findByUsername(trimmed);
        if (user == null) {
            user = userRepository.findByEmail(trimmed.toLowerCase());
        }
        if (user == null) {
            return null;
        }

        byte[] tokenBytes = new byte[24];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        String redisKey = PASSWORD_RESET_PREFIX + sha256Hex(rawToken);
        redisService.set(redisKey, user.getUsername(), PASSWORD_RESET_TTL_SECONDS);

        String targetEmail = (user.getEmail() != null && user.getEmail().contains("@"))
                ? user.getEmail()
                : (user.getUsername() != null && user.getUsername().contains("@") ? user.getUsername() : null);
        if (resendEmailService != null && targetEmail != null) {
            resendEmailService.sendPasswordResetEmail(targetEmail, user.getName(), rawToken);
        }
        return rawToken;
    }

    public void resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank() || redisService == null) {
            throw new IllegalArgumentException("Invalid or expired password reset token");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        String redisKey = PASSWORD_RESET_PREFIX + sha256Hex(rawToken.trim());
        String username = redisService.get(redisKey, String.class);
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Invalid or expired password reset token");
        }

        UserEntity user = userRepository.findByUsername(username);
        if (user == null) {
            redisService.delete(redisKey);
            throw new IllegalArgumentException("Invalid or expired password reset token");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        redisService.delete(redisKey);
    }

    private void provisionOrgAndProject(UserEntity userEntity) {
        String baseSlug = userEntity.getUsername().split("@")[0].toLowerCase().replaceAll("[^a-z0-9]", "-");
        if (baseSlug.isBlank()) {
            baseSlug = "org";
        }
        String orgSlug = baseSlug;
        while (organizationService.getOrgBySlug(orgSlug) != null) {
            orgSlug = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);
        }

        var org = organizationService.createOrganization(userEntity.getName() + "'s Org", orgSlug, "hobby");
        projectService.createProject(org.getId(), "Default Project", "web-app", "Your first project");
        userEntity.setOrgId(org.getId());
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    public boolean updateUser(UserSignupRequest user) {
        UserEntity userExist = userRepository.findByUsername(user.getUsername());
        if (userExist != null) {
            userExist.setName(user.getName());
            if (user.getPassword() != null && !user.getPassword().isEmpty()) {
                userExist.setPassword(passwordEncoder.encode(user.getPassword()));
            }
            if (user.getEmail() != null) {
                userExist.setEmail(user.getEmail().trim().toLowerCase());
            }
            userRepository.save(userExist);
            return true;
        }
        return false;
    }

    public UserEntity getUser(String username) {
        return userRepository.findByUsername(username);
    }

    public boolean deleteUser(String username) {
        UserEntity userEntity = userRepository.findByUsername(username);
        if (userEntity != null) {
            userRepository.delete(userEntity);
            return true;
        }
        return false;
    }
}
