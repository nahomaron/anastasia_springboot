package com.anastasia.Anastasia_BackEnd.common.security;

import com.anastasia.Anastasia_BackEnd.core.auth.principal.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

/**
 * Answers whether the signed-in user may work with a record that belongs to a given tenant.
 * Permissions say what a user may do; this says whose records they may do it to.
 */
@Component
public class TenantAccessGuard {

    /** Platform staff may manage records of every tenant. */
    public boolean canManage(UUID recordTenantId) {
        return hasAnyAuthority("MANAGE_TENANTS") || isOwnTenant(recordTenantId);
    }

    /** Platform staff, including read-only staff, may view records of every tenant. */
    public boolean canView(UUID recordTenantId) {
        return canViewAllTenants() || isOwnTenant(recordTenantId);
    }

    public boolean canViewAllTenants() {
        return hasAnyAuthority("MANAGE_TENANTS", "VIEW_ALL_DATA");
    }

    public UUID currentTenantId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.getTenantId();
        }
        return null;
    }

    public boolean hasAnyAuthority(String... authorities) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        Set<String> accepted = Set.copyOf(Arrays.asList(authorities));
        return authentication.getAuthorities().stream()
                .anyMatch(granted -> accepted.contains(granted.getAuthority()));
    }

    private boolean isOwnTenant(UUID recordTenantId) {
        return recordTenantId != null && recordTenantId.equals(currentTenantId());
    }
}
