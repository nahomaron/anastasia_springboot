package com.anastasia.Anastasia_BackEnd.modules.users.service;

import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.users.model.ChurchInvitationEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.repository.ChurchInvitationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Ties an invitation to the invited email address, so nobody else can use it to join the church. */
@Service
@RequiredArgsConstructor
public class ChurchInvitationService {

    private static final Duration VALID_FOR = Duration.ofDays(30);

    private final ChurchInvitationRepository invitationRepository;
    private final TenantRepository tenantRepository;

    /** Inviting the same address again renews its invitation. */
    @Transactional
    public void invite(UUID tenantId, String email) {
        String address = normalize(email);
        ChurchInvitationEntity invitation = invitationRepository.findByTenant_IdAndEmail(tenantId, address)
                .orElseGet(() -> ChurchInvitationEntity.builder()
                        .tenant(tenantRepository.getReferenceById(tenantId))
                        .email(address)
                        .build());
        Instant now = Instant.now();
        invitation.setInvitedAt(now);
        invitation.setExpiresAt(now.plus(VALID_FOR));
        invitation.setAcceptedAt(null);
        invitationRepository.save(invitation);
    }

    /**
     * Joins the person to the church that invited them last, if any. Call it only once they have shown
     * that the email address is theirs. The caller saves the user.
     */
    @Transactional
    public void joinInvitingChurch(UserEntity user) {
        if (!user.isVerified() || user.getTenantId() != null) {
            return;
        }
        Instant now = Instant.now();
        invitationRepository.findFirstByEmailAndAcceptedAtIsNullAndExpiresAtAfterOrderByInvitedAtDesc(
                        normalize(user.getEmail()), now)
                .ifPresent(invitation -> {
                    user.assignAffiliatedTenant(invitation.getTenant());
                    invitation.setAcceptedAt(now);
                    invitationRepository.save(invitation);
                });
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
