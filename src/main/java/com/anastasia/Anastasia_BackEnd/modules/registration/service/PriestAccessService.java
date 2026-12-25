package com.anastasia.Anastasia_BackEnd.modules.registration.service;

import com.anastasia.Anastasia_BackEnd.core.auth.repository.RoleRepository;
import com.anastasia.Anastasia_BackEnd.core.auth.role.Role;
import com.anastasia.Anastasia_BackEnd.core.auth.role.RoleType;
import com.anastasia.Anastasia_BackEnd.common.i18n.LocalizedMessageService;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserType;
import com.anastasia.Anastasia_BackEnd.core.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gives an approved priest the priest role and a place in the church. Registering alone gives neither.
 * The role ends when the priest is deactivated or removed.
 */
@Service
@RequiredArgsConstructor
public class PriestAccessService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final LocalizedMessageService messageService;

    /** The tenant of the priest's church, or the priest's own tenant when independent. */
    public static TenantEntity tenantOf(PriestEntity priest) {
        return priest.getChurch() != null && priest.getChurch().getTenant() != null
                ? priest.getChurch().getTenant()
                : priest.getTenant();
    }

    @Transactional
    public void grantTo(PriestEntity priest, TenantEntity tenant) {
        UserEntity user = priest.getUser();
        if (user == null || tenant == null) {
            return;
        }
        if (user.getTenantId() != null && !user.getTenantId().equals(tenant.getId())) {
            throw new IllegalStateException(messageService.get(
                    "registration.person.inAnotherChurch",
                    "This person already belongs to another church. Ask for a transfer instead."
            ));
        }
        Role priestRole = roleRepository.findByRoleName(RoleType.PRIEST.name())
                .orElseThrow(() -> new IllegalStateException(messageService.get(
                        "role.priest.notFound",
                        "Priest role not found"
                )));
        user.getRoles().add(priestRole);
        user.setUserType(UserType.PRIEST);
        user.setPriestNumber(priest.getPriestNumber());
        user.assignTenant(tenant);
        userRepository.save(user);
    }

    @Transactional
    public void revokeFrom(PriestEntity priest) {
        UserEntity user = priest.getUser();
        if (user == null) {
            return;
        }
        user.getRoles().removeIf(role -> RoleType.PRIEST.name().equals(role.getRoleName()));
        if (user.getUserType() == UserType.PRIEST) {
            user.setUserType(user.getMembership() != null ? UserType.MEMBER : UserType.GUEST);
        }
        user.setPriestNumber(null);
        roleRepository.findByRoleName(RoleType.USER.name()).ifPresent(user.getRoles()::add);
        userRepository.save(user);
    }
}
