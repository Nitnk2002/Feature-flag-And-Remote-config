package com.nitnk.FeFlagAndReConfig.controller;

import com.nitnk.FeFlagAndReConfig.config.OpenApiConfig;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import com.nitnk.FeFlagAndReConfig.services.TokenRevocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@Tag(name = "User Settings", description = "Authenticated user profile and password management")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class UserProfileController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private TokenRevocationService tokenRevocationService;

    public UserProfileController(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Autowired(required = false)
    public void setTokenRevocationService(TokenRevocationService tokenRevocationService) {
        this.tokenRevocationService = tokenRevocationService;
    }

    @Operation(summary = "Get current authenticated user profile")
    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> getCurrentUser() {
        UserEntity user = requireAuthenticatedUser();
        return ResponseEntity.ok(toProfileMap(user));
    }

    @Operation(summary = "Update current user profile (name and email)")
    @PutMapping("/me")
    public ResponseEntity<Map<String, Object>> updateProfile(@RequestBody Map<String, String> payload) {
        UserEntity user = requireAuthenticatedUser();

        String name = payload.get("name");
        if (name != null) {
            String trimmed = name.trim();
            if (trimmed.isBlank()) {
                throw new IllegalArgumentException("Full name cannot be blank");
            }
            user.setName(trimmed);
        }

        String email = payload.get("email");
        if (email != null) {
            String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
            if (!normalizedEmail.isBlank()) {
                UserEntity owner = userRepository.findByEmail(normalizedEmail);
                if (owner != null && !owner.getId().equals(user.getId())) {
                    throw new DuplicateResourceException("Email is already in use: " + normalizedEmail);
                }
                user.setEmail(normalizedEmail);
            }
        }

        UserEntity saved = userRepository.save(user);
        return ResponseEntity.ok(toProfileMap(saved));
    }

    @Operation(summary = "Change current user password")
    @PutMapping("/me/password")
    public ResponseEntity<Map<String, String>> changePassword(@RequestBody Map<String, String> payload) {
        UserEntity user = requireAuthenticatedUser();

        String currentPassword = payload.get("currentPassword");
        String newPassword = payload.get("newPassword");

        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("Current password is required");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("New password must be at least 8 characters");
        }
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        if (tokenRevocationService != null) {
            tokenRevocationService.revokeAllUserTokens(user.getUsername());
        }
        return ResponseEntity.ok(Map.of("message", "Password updated successfully. Previous sessions have been revoked."));
    }

    private UserEntity requireAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new ResourceNotFoundException("Authenticated user not found");
        }
        UserEntity user = userRepository.findByUsername(auth.getName());
        if (user == null) {
            throw new ResourceNotFoundException("User not found: " + auth.getName());
        }
        return user;
    }

    private Map<String, Object> toProfileMap(UserEntity user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("name", user.getName());
        map.put("username", user.getUsername());
        map.put("email", user.getEmail() != null ? user.getEmail() : user.getUsername());
        map.put("role", user.getRole() != null ? user.getRole().name() : "VIEWER");
        map.put("orgId", user.getOrgId());
        map.put("createdAt", user.getCreatedAt());
        return map;
    }
}
