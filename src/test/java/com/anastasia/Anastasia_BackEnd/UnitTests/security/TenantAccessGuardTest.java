package com.anastasia.Anastasia_BackEnd.UnitTests.security;

import com.anastasia.Anastasia_BackEnd.common.security.TenantAccessGuard;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.anastasia.Anastasia_BackEnd.core.auth.principal.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TenantAccessGuardTest {

    private final TenantAccessGuard guard = new TenantAccessGuard();
    private final UUID ownTenant = UUID.randomUUID();
    private final UUID otherTenant = UUID.randomUUID();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void tenantUserReachesOnlyTheirOwnTenant() {
        signIn(ownTenant, "MANAGE_TENANT_BILLING");

        assertThat(guard.canView(ownTenant)).isTrue();
        assertThat(guard.canManage(ownTenant)).isTrue();
        assertThat(guard.canView(otherTenant)).isFalse();
        assertThat(guard.canManage(otherTenant)).isFalse();
    }

    @Test
    void readOnlyPlatformStaffViewButDoNotManageOtherTenants() {
        signIn(null, "VIEW_ALL_DATA");

        assertThat(guard.canView(otherTenant)).isTrue();
        assertThat(guard.canManage(otherTenant)).isFalse();
    }

    @Test
    void platformAdminManagesEveryTenant() {
        signIn(null, "MANAGE_TENANTS");

        assertThat(guard.canView(otherTenant)).isTrue();
        assertThat(guard.canManage(otherTenant)).isTrue();
    }

    @Test
    void missingTenantNeverCountsAsAMatch() {
        signIn(null, "MANAGE_PRIESTS");
        assertThat(guard.canView(null)).isFalse();
        assertThat(guard.canManage(null)).isFalse();

        SecurityContextHolder.clearContext();
        assertThat(guard.canView(ownTenant)).isFalse();
        assertThat(guard.canManage(null)).isFalse();
    }

    private void signIn(UUID tenantId, String... authorities) {
        UserEntity user = new UserEntity();
        if (tenantId != null) {
            user.setTenant(TenantEntity.builder().id(tenantId).build());
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(user), null, AuthorityUtils.createAuthorityList(authorities)));
    }
}
