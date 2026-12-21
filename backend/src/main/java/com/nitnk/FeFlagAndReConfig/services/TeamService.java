package com.nitnk.FeFlagAndReConfig.services;

import com.nitnk.FeFlagAndReConfig.entity.OrganizationEntity;
import com.nitnk.FeFlagAndReConfig.entity.TeamInvitationEntity;
import com.nitnk.FeFlagAndReConfig.entity.UserEntity;
import com.nitnk.FeFlagAndReConfig.enums.UserRole;
import com.nitnk.FeFlagAndReConfig.exception.DuplicateResourceException;
import com.nitnk.FeFlagAndReConfig.exception.ResourceNotFoundException;
import com.nitnk.FeFlagAndReConfig.repository.OrganizationRepository;
import com.nitnk.FeFlagAndReConfig.repository.TeamInvitationRepository;
import com.nitnk.FeFlagAndReConfig.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TeamService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final TeamInvitationRepository invitationRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private ResendEmailService resendEmailService;

    @Autowired(required = false)
    public void setResendEmailService(ResendEmailService resendEmailService) {
        this.resendEmailService = resendEmailService;
    }

    public TeamService(
            UserRepository userRepository,
            TeamInvitationRepository invitationRepository,
            OrganizationRepository organizationRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<Map<String, Object>> listMembers(String orgId) {
        List<UserEntity> users = userRepository.findByOrgId(orgId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (UserEntity u : users) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("name", u.getName());
            m.put("username", u.getUsername());
            m.put("email", u.getEmail() != null ? u.getEmail() : u.getUsername());
            m.put("role", u.getRole() != null ? u.getRole().name() : UserRole.VIEWER.name());
            m.put("createdAt", u.getCreatedAt());
            result.add(m);
        }
        return result;
    }

    public List<Map<String, Object>> listInvitations(String orgId) {
        List<TeamInvitationEntity> invites = invitationRepository.findByOrgIdOrderByCreatedAtDesc(orgId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (TeamInvitationEntity inv : invites) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", inv.getId());
            m.put("email", inv.getEmail());
            m.put("role", inv.getRole() != null ? inv.getRole().name() : UserRole.VIEWER.name());
            m.put("invitedBy", inv.getInvitedBy());
            m.put("status", inv.getStatus());
            m.put("expiresAt", inv.getExpiresAt());
            m.put("createdAt", inv.getCreatedAt());
            result.add(m);
        }
        return result;
    }

    public Map<String, Object> inviteMember(String orgId, String email, UserRole role, UserEntity inviter) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        UserRole assignedRole = role != null ? role : UserRole.VIEWER;

        // Only OWNER may invite another OWNER
        if (assignedRole == UserRole.OWNER && inviter.getRole() != UserRole.OWNER) {
            throw new AccessDeniedException("Only an organization OWNER can invite another OWNER");
        }

        if (invitationRepository.existsByOrgIdAndEmailAndStatus(orgId, normalizedEmail, "PENDING")) {
            throw new DuplicateResourceException("A pending invitation already exists for " + normalizedEmail);
        }

        UserEntity existingUser = userRepository.findByEmail(normalizedEmail);
        if (existingUser == null) {
            existingUser = userRepository.findByUsername(normalizedEmail);
        }
        if (existingUser != null && orgId.equals(existingUser.getOrgId())) {
            throw new DuplicateResourceException("User is already a member of this organization: " + normalizedEmail);
        }

        byte[] tokenBytes = new byte[24];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);

        TeamInvitationEntity invitation = new TeamInvitationEntity();
        invitation.setOrgId(orgId);
        invitation.setEmail(normalizedEmail);
        invitation.setRole(assignedRole);
        invitation.setInvitedBy(inviter.getName() != null ? inviter.getName() : inviter.getUsername());
        invitation.setTokenHash(sha256Hex(rawToken));
        invitation.setStatus("PENDING");
        invitation.setExpiresAt(LocalDateTime.now().plusDays(7));
        invitation.setCreatedAt(LocalDateTime.now());
        TeamInvitationEntity saved = invitationRepository.save(invitation);

        boolean emailSent = false;
        if (resendEmailService != null) {
            String orgName = organizationRepository.findById(orgId)
                    .map(OrganizationEntity::getName)
                    .orElse("FlagFlow Workspace");
            emailSent = resendEmailService.sendTeamInvitationEmail(
                    saved.getEmail(),
                    orgName,
                    invitation.getInvitedBy(),
                    saved.getRole().name(),
                    rawToken
            );
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", saved.getId());
        resp.put("email", saved.getEmail());
        resp.put("role", saved.getRole().name());
        resp.put("status", saved.getStatus());
        resp.put("expiresAt", saved.getExpiresAt());
        resp.put("inviteToken", rawToken);
        resp.put("emailSent", emailSent);
        return resp;
    }

    public UserEntity acceptInvitation(String rawToken, String name, String password) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Invitation token is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Full name is required");
        }
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }

        TeamInvitationEntity invitation = invitationRepository.findByTokenHash(sha256Hex(rawToken.trim()));
        if (invitation == null || !"PENDING".equals(invitation.getStatus())) {
            throw new IllegalArgumentException("Invalid or already used invitation token");
        }
        if (invitation.getExpiresAt() != null && invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Invitation token has expired");
        }

        String email = invitation.getEmail();
        if (userRepository.existsByUsername(email) || userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists: " + email);
        }

        UserEntity newUser = new UserEntity();
        newUser.setName(name.trim());
        newUser.setUsername(email);
        newUser.setEmail(email);
        newUser.setEmailVerified(true);
        newUser.setPassword(passwordEncoder.encode(password));
        newUser.setRole(invitation.getRole() != null ? invitation.getRole() : UserRole.VIEWER);
        newUser.setOrgId(invitation.getOrgId());
        newUser.setCreatedAt(LocalDateTime.now());
        UserEntity savedUser = userRepository.save(newUser);

        invitation.setStatus("ACCEPTED");
        invitationRepository.save(invitation);

        OrganizationEntity org = organizationRepository.findById(invitation.getOrgId()).orElse(null);
        if (org != null) {
            org.setMemberCount((int) userRepository.countByOrgId(org.getId()));
            organizationRepository.save(org);
        }

        return savedUser;
    }

    public Map<String, Object> updateMemberRole(String orgId, String targetUserId, UserRole newRole, UserEntity actor) {
        if (newRole == null) {
            throw new IllegalArgumentException("Role is required");
        }
        UserEntity target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found: " + targetUserId));
        if (!orgId.equals(target.getOrgId())) {
            throw new AccessDeniedException("Target user does not belong to this organization");
        }
        if (target.getRole() == UserRole.OWNER && actor.getRole() != UserRole.OWNER) {
            throw new AccessDeniedException("Only an OWNER can change another OWNER's role");
        }
        if (newRole == UserRole.OWNER && actor.getRole() != UserRole.OWNER) {
            throw new AccessDeniedException("Only an OWNER can grant OWNER role");
        }
        if (target.getId().equals(actor.getId()) && target.getRole() == UserRole.OWNER && newRole != UserRole.OWNER) {
            long ownerCount = userRepository.findByOrgId(orgId).stream()
                    .filter(u -> u.getRole() == UserRole.OWNER)
                    .count();
            if (ownerCount <= 1) {
                throw new IllegalArgumentException("Cannot demote the sole organization OWNER");
            }
        }

        target.setRole(newRole);
        UserEntity saved = userRepository.save(target);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("id", saved.getId());
        resp.put("name", saved.getName());
        resp.put("email", saved.getEmail() != null ? saved.getEmail() : saved.getUsername());
        resp.put("role", saved.getRole().name());
        return resp;
    }

    public void removeMember(String orgId, String targetUserId, UserEntity actor) {
        UserEntity target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found: " + targetUserId));
        if (!orgId.equals(target.getOrgId())) {
            throw new AccessDeniedException("Target user does not belong to this organization");
        }
        if (target.getId().equals(actor.getId())) {
            throw new IllegalArgumentException("You cannot remove yourself from the organization");
        }
        if (target.getRole() == UserRole.OWNER) {
            throw new AccessDeniedException("Organization OWNER cannot be removed");
        }
        userRepository.delete(target);

        OrganizationEntity org = organizationRepository.findById(orgId).orElse(null);
        if (org != null) {
            org.setMemberCount((int) userRepository.countByOrgId(orgId));
            organizationRepository.save(org);
        }
    }

    public void revokeInvitation(String orgId, String invitationId) {
        TeamInvitationEntity inv = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Invitation not found: " + invitationId));
        if (!orgId.equals(inv.getOrgId())) {
            throw new AccessDeniedException("Invitation does not belong to this organization");
        }
        inv.setStatus("REVOKED");
        invitationRepository.save(inv);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
