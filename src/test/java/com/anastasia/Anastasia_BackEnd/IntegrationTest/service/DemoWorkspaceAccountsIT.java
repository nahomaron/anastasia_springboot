package com.anastasia.Anastasia_BackEnd.IntegrationTest.service;

import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.TestSupport.ServiceIntegrationTestBase;
import com.anastasia.Anastasia_BackEnd.core.auth.role.RoleType;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.onboarding.TenantDemoTemplateCloneService;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.onboarding.TenantDemoWorkspaceSeederService;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Demo people are only there to look at. Nobody can sign in as one of them. */
@Transactional
class DemoWorkspaceAccountsIT extends ServiceIntegrationTestBase {

    private static final String FORMER_PASSWORD = "{demo-seed}";

    @Autowired private TenantDemoWorkspaceSeederService seederService;
    @Autowired private TenantDemoTemplateCloneService cloneService;

    @Test
    void sampleAccountsHaveNoSharedPassword() {
        seederService.seedDemoWorkspace(tenant, owner());

        List<UserEntity> accounts = demoAccounts(tenant.getId());
        assertThat(accounts).hasSizeGreaterThanOrEqualTo(3)
                .noneMatch(account -> passwordEncoder.matches(FORMER_PASSWORD, account.getPassword()));
    }

    @Test
    void copiedAccountsDoNotKeepTheTemplatePassword() {
        TenantEntity template = tenant;
        UserEntity owner = owner();
        seederService.seedDemoWorkspace(template, owner);
        demoAccounts(template.getId())
                .forEach(account -> account.setPassword(passwordEncoder.encode(TestDataUtil.TEST_PASSWORD)));
        cloneService.configureTemplateTenant(template.getId());

        TenantEntity target = TestDataUtil.createTestTenantEntity();
        target.setSlug("tenant-" + UUID.randomUUID());
        target.setOwnerEmail("owner." + UUID.randomUUID() + "@example.com");
        target = tenantRepository.save(target);
        ChurchEntity targetChurch = TestDataUtil.createTestChurchEntity(target);
        targetChurch.setChurchNumber("OTHER" + UUID.randomUUID().toString().substring(0, 8));
        churchRepository.saveAndFlush(targetChurch);

        assertThat(cloneService.cloneWorkspaceFromConfiguredTemplate(target, owner)).isTrue();
        assertThat(demoAccounts(target.getId())).isNotEmpty()
                .noneMatch(account -> passwordEncoder.matches(TestDataUtil.TEST_PASSWORD, account.getPassword()));
    }

    private UserEntity owner() {
        return persistUser("owner." + UUID.randomUUID() + "@example.com", fetchRole(RoleType.PRIMARY_ADMIN));
    }

    private List<UserEntity> demoAccounts(UUID tenantId) {
        return userRepository.findByTenantId(tenantId).stream()
                .filter(user -> user.getEmail().endsWith("@demo.anastasia.local"))
                .toList();
    }
}
