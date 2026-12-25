package com.anastasia.Anastasia_BackEnd.modules.registration.service;

import com.anastasia.Anastasia_BackEnd.common.auditing.AuditEventType;
import com.anastasia.Anastasia_BackEnd.common.auditing.AuditLogService;
import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.MembershipStatus;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantAdminAssignmentEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantRole;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantAdminAssignmentRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantAdminAssignmentServiceImpl implements TenantAdminAssignmentService {

    private static final EnumSet<MembershipStatus> PRIMARY_OWNER_GUARDED_STATUSES =
            EnumSet.of(MembershipStatus.ACTIVE, MembershipStatus.INVITED);

    private final TenantAdminAssignmentRepository tenantAdminAssignmentRepository;
    private final TenantRepository tenantRepository;
    private final LocalizedMessageService messageService;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public TenantAdminAssignmentEntity changeRole(UUID tenantId, UUID userId, TenantRole newRole, UUID actorUserId) {
        if (newRole == null) {
            throw new IllegalArgumentException(messageService.get(
                    "tenant.membership.newRole.required",
                    "New role is required"
            ));
        }

        TenantAdminAssignmentEntity entity = requireTenantAdminAssignment(tenantId, userId);
        ensurePrimaryOwnerConstraint(tenantId, newRole, entity);

        TenantRole previousRole = entity.getRole();
        entity.setRole(newRole);
        entity.setUpdatedByUserId(actorUserId);
        TenantAdminAssignmentEntity saved = tenantAdminAssignmentRepository.save(entity);
        auditLogService.record(
                AuditEventType.ACCESS_ROLE_CHANGED,
                "SUCCESS",
                actorUserId,
                null,
                tenantId,
                "TENANT_ADMIN_ASSIGNMENT",
                saved.getId() != null ? saved.getId().toString() : null,
                null,
                "Changed tenant role for user " + userId + " from " + previousRole + " to " + newRole
        );
        return saved;
    }

    @Override
    @Transactional
    public TenantAdminAssignmentEntity setBillingContact(UUID tenantId, UUID userId, boolean billingContact, UUID actorUserId) {
        TenantAdminAssignmentEntity entity = requireTenantAdminAssignment(tenantId, userId);
        if (entity.getStatus() == MembershipStatus.REMOVED) {
            throw new IllegalStateException(messageService.get(
                    "tenant.membership.billingContact.removedUserForbidden",
                    "Removed tenant users cannot be billing contacts"
            ));
        }

        entity.setBillingContact(billingContact);
        entity.setUpdatedByUserId(actorUserId);
        TenantAdminAssignmentEntity saved = tenantAdminAssignmentRepository.save(entity);
        auditLogService.record(
                AuditEventType.BILLING_SUBSCRIPTION_CHANGED,
                "SUCCESS",
                actorUserId,
                null,
                tenantId,
                "TENANT_ADMIN_ASSIGNMENT",
                saved.getId() != null ? saved.getId().toString() : null,
                null,
                "Billing contact for user " + userId + " set to " + billingContact
        );
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TenantAdminAssignmentEntity> listMembers(UUID tenantId) {
        requireTenant(tenantId);
        return tenantAdminAssignmentRepository.findByTenant_IdOrderByCreatedAtAsc(tenantId);
    }

    private TenantEntity requireTenant(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .orElseThrow(() -> new EntityNotFoundException(messageService.get(
                        "tenant.notFound",
                        "Tenant not found"
                )));
    }

    private TenantAdminAssignmentEntity requireTenantAdminAssignment(UUID tenantId, UUID userId) {
        return tenantAdminAssignmentRepository.findByTenant_IdAndUserId(tenantId, userId)
                .orElseThrow(() -> new EntityNotFoundException(messageService.get(
                        "tenant.membership.assignment.notFound",
                        "Tenant admin assignment not found"
                )));
    }

    private void ensurePrimaryOwnerConstraint(UUID tenantId, TenantRole targetRole, TenantAdminAssignmentEntity currentEntity) {
        if (targetRole != TenantRole.PRIMARY_OWNER) {
            return;
        }

        long activeCount = tenantAdminAssignmentRepository.countByTenantIdAndRoleAndStatus(
                tenantId,
                TenantRole.PRIMARY_OWNER,
                MembershipStatus.ACTIVE
        );
        long invitedCount = tenantAdminAssignmentRepository.countByTenantIdAndRoleAndStatus(
                tenantId,
                TenantRole.PRIMARY_OWNER,
                MembershipStatus.INVITED
        );

        long existingPrimaryOwners = activeCount + invitedCount;
        boolean currentIsAlreadyPrimaryOwner = currentEntity.getId() != null
                && currentEntity.getRole() == TenantRole.PRIMARY_OWNER
                && PRIMARY_OWNER_GUARDED_STATUSES.contains(currentEntity.getStatus());

        if (!currentIsAlreadyPrimaryOwner && existingPrimaryOwners > 0) {
            throw new IllegalStateException(messageService.get(
                    "tenant.membership.primaryOwner.alreadyExists",
                    "Tenant already has a PRIMARY_OWNER"
            ));
        }
    }
}
