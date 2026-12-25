package com.anastasia.Anastasia_BackEnd.modules.users.repository;

import com.anastasia.Anastasia_BackEnd.modules.users.model.ChurchInvitationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ChurchInvitationRepository extends JpaRepository<ChurchInvitationEntity, UUID> {

    Optional<ChurchInvitationEntity> findByTenant_IdAndEmail(UUID tenantId, String email);

    Optional<ChurchInvitationEntity> findFirstByEmailAndAcceptedAtIsNullAndExpiresAtAfterOrderByInvitedAtDesc(
            String email, Instant now);
}
