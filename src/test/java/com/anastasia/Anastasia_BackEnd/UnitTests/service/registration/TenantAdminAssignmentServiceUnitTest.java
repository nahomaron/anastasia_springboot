package com.anastasia.Anastasia_BackEnd.UnitTests.service.registration;

import com.anastasia.Anastasia_BackEnd.common.auditing.AuditLogService;
import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.UserRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.MembershipStatus;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantAdminAssignmentEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantRole;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantAdminAssignmentRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.TenantRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.TenantAdminAssignmentServiceImpl;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantAdminAssignmentServiceUnitTest {

    @Mock private TenantAdminAssignmentRepository assignmentRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private UserRepository userRepository;
    @Mock private LocalizedMessageService messageService;
    @Mock private AuditLogService auditLogService;
    @InjectMocks private TenantAdminAssignmentServiceImpl service;

    @Test
    void activatingAnInviteDoesNotMoveAUserWhoJoinedAnotherTenantMeanwhile() {
        UUID tenantId = UUID.randomUUID();
        UUID otherTenantId = UUID.randomUUID();
        UserEntity user = UserEntity.builder().uuid(UUID.randomUUID()).affiliatedTenantId(otherTenantId).build();
        TenantAdminAssignmentEntity invite = TenantAdminAssignmentEntity.builder()
                .tenant(TenantEntity.builder().id(tenantId).build())
                .userId(user.getUuid())
                .role(TenantRole.COMMITTEE)
                .status(MembershipStatus.INVITED)
                .build();
        when(assignmentRepository.findByTenant_IdAndUserId(tenantId, user.getUuid())).thenReturn(Optional.of(invite));
        when(userRepository.findById(user.getUuid())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.activateMembership(tenantId, user.getUuid(), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);

        assertThat(user.getTenantId()).isEqualTo(otherTenantId);
        assertThat(invite.getStatus()).isEqualTo(MembershipStatus.INVITED);
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void onlyTheInvitedPersonCanAcceptWhenTheyAreNotInTheTenantYet() {
        UUID tenantId = UUID.randomUUID();
        UserEntity user = UserEntity.builder().uuid(UUID.randomUUID()).build();
        TenantAdminAssignmentEntity invite = TenantAdminAssignmentEntity.builder()
                .tenant(TenantEntity.builder().id(tenantId).build())
                .userId(user.getUuid())
                .role(TenantRole.COMMITTEE)
                .status(MembershipStatus.INVITED)
                .build();
        when(assignmentRepository.findByTenant_IdAndUserId(tenantId, user.getUuid())).thenReturn(Optional.of(invite));
        when(userRepository.findById(user.getUuid())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.activateMembership(tenantId, user.getUuid(), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(user.getTenantId()).isNull();

        lenient().when(assignmentRepository.save(invite)).thenReturn(invite);
        service.activateMembership(tenantId, user.getUuid(), user.getUuid());
        assertThat(user.getTenantId()).isEqualTo(tenantId);
        assertThat(invite.getStatus()).isEqualTo(MembershipStatus.ACTIVE);
    }
}
