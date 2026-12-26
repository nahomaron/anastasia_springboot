package com.anastasia.Anastasia_BackEnd.IntegrationTest.service;

import com.anastasia.Anastasia_BackEnd.TestDataUtil;
import com.anastasia.Anastasia_BackEnd.TestSupport.ServiceIntegrationTestBase;
import com.anastasia.Anastasia_BackEnd.common.config.TenantContext;
import com.anastasia.Anastasia_BackEnd.core.auth.role.Role;
import com.anastasia.Anastasia_BackEnd.core.auth.role.RoleType;
import com.anastasia.Anastasia_BackEnd.core.auth.service.AuthService;
import com.anastasia.Anastasia_BackEnd.core.notification.channel.EmailNotificationService;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.church.ChurchEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.member.adult.Adult_MemberDTO;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.member.child.Child_MemberDTO;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestDTO;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.priest.PriestStatus;
import com.anastasia.Anastasia_BackEnd.modules.registration.model.tenant.TenantEntity;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.ChildRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.repository.PriestRepository;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.ChildService;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.MemberService;
import com.anastasia.Anastasia_BackEnd.modules.registration.service.PriestService;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserEntity;
import com.anastasia.Anastasia_BackEnd.modules.users.model.UserType;
import com.anastasia.Anastasia_BackEnd.modules.users.repository.ChurchInvitationRepository;
import com.anastasia.Anastasia_BackEnd.modules.users.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A person joins a church only when the church invites them or approves their application. */
@Transactional
class JoiningAChurchIT extends ServiceIntegrationTestBase {

    @Autowired private AuthService authService;
    @Autowired private UserService userService;
    @Autowired private MemberService memberService;
    @Autowired private ChildService childService;
    @Autowired private PriestService priestService;
    @Autowired private PriestRepository priestRepository;
    @Autowired private ChildRepository childRepository;
    @Autowired private ChurchInvitationRepository invitationRepository;

    @MockitoBean private EmailNotificationService emailNotificationService;

    @Test
    void namingAChurchWhileSigningUpDoesNotJoinIt() throws Exception {
        String email = signUp("stranger");
        authService.activateAccount(rawActivationToken(email), email);

        assertThat(find(email).getTenantId()).isNull();
    }

    @Test
    void namingAChurchWhileSigningInWithGoogleDoesNotJoinIt() {
        String email = uniqueEmail("google");
        authService.authenticateGoogleUser("google-" + UUID.randomUUID(), email, "Google Person");

        assertThat(find(email).getTenantId()).isNull();
    }

    @Test
    void anInvitedPersonJoinsOnceTheirEmailIsConfirmed() throws Exception {
        String email = uniqueEmail("invited");
        userService.inviteUserToTenant(email.toUpperCase());
        TenantContext.clear();
        signUpAs(email);

        assertThat(find(email).getTenantId()).isNull();
        authService.activateAccount(rawActivationToken(email), email);
        assertThat(find(email).getTenantId()).isEqualTo(tenant.getId());
    }

    @Test
    void anExpiredInvitationDoesNotJoinTheChurch() {
        String email = uniqueEmail("expired");
        userService.inviteUserToTenant(email);
        invitationRepository.findByTenant_IdAndEmail(tenant.getId(), email).orElseThrow()
                .setExpiresAt(Instant.now().minusSeconds(1));
        TenantContext.clear();

        authService.authenticateGoogleUser("google-" + UUID.randomUUID(), email, "Late Person");

        assertThat(find(email).getTenantId()).isNull();
    }

    @Test
    void anInvitedPersonJoinsWithGoogle() {
        String email = uniqueEmail("invited.google");
        userService.inviteUserToTenant(email);
        TenantContext.clear();

        authService.authenticateGoogleUser("google-" + UUID.randomUUID(), email, "Google Person");

        assertThat(find(email).getTenantId()).isEqualTo(tenant.getId());
    }

    @Test
    void anApplicantJoinsOnlyWhenTheChurchApproves() {
        UserEntity applicant = personWithoutChurch("applicant");

        Long memberId = apply(applicant);

        UserEntity pending = find(applicant.getEmail());
        assertThat(pending.getTenantId()).isNull();
        assertThat(pending.getUserType()).isEqualTo(UserType.GUEST);
        assertThat(pending.getMembership().getStatus()).isEqualTo("PENDING");

        memberService.approveByChurch(memberId);

        UserEntity approved = find(applicant.getEmail());
        assertThat(approved.getTenantId()).isEqualTo(tenant.getId());
        assertThat(approved.getUserType()).isEqualTo(UserType.MEMBER);
        assertThat(approved.getRoles()).extracting(Role::getRoleName).contains("MEMBER");
    }

    @Test
    void aRejectedApplicantHasNoMembershipAndNoChurch() {
        UserEntity applicant = personWithoutChurch("rejected");
        Long memberId = apply(applicant);

        memberService.deleteMembership(memberId);
        memberRepository.flush();

        UserEntity rejected = find(applicant.getEmail());
        assertThat(rejected.getTenantId()).isNull();
        assertThat(rejected.getMembership()).isNull();
    }

    @Test
    void someoneInAnotherChurchCannotApply() {
        UserEntity member = personWithoutChurch("elsewhere");
        member.assignTenant(anotherChurch().getTenant());
        userRepository.save(member);

        assertThatThrownBy(() -> apply(member)).isInstanceOf(IllegalStateException.class);
        assertThat(memberRepository.countByTenantId(tenant.getId())).isZero();
    }

    @Test
    void anApplicantWhoJoinedAnotherChurchMeanwhileCannotBeApproved() {
        UserEntity applicant = personWithoutChurch("two.churches");
        Long memberId = apply(applicant);
        TenantEntity other = anotherChurch().getTenant();
        applicant.assignTenant(other);
        userRepository.save(applicant);

        assertThatThrownBy(() -> memberService.approveByChurch(memberId)).isInstanceOf(IllegalStateException.class);
        assertThat(find(applicant.getEmail()).getTenantId()).isEqualTo(other.getId());
    }

    @Test
    void editingAMemberCannotMoveThemToAnotherChurch() {
        Long memberId = apply(personWithoutChurch("moved"));
        Adult_MemberDTO edit = TestDataUtil.createTestMemberDTO(anotherChurch());

        assertThatThrownBy(() -> memberService.updateMembershipDetails(memberId, edit))
                .isInstanceOf(IllegalStateException.class);
        assertThat(memberRepository.findById(memberId).orElseThrow().getTenantId()).isEqualTo(tenant.getId());
    }

    @Test
    void editingAChildCannotMoveThemToAnotherChurch() {
        authenticate(persistUser(uniqueEmail("parent"), fetchRole(RoleType.USER)));
        childService.registerChild(childService.convertToEntity(TestDataUtil.createTestChildDTO(church)));
        Long childId = childRepository.findByTenantId(tenant.getId()).getFirst().getId();
        Child_MemberDTO edit = TestDataUtil.createTestChildDTO(anotherChurch());

        assertThatThrownBy(() -> childService.updateChildDetails(childId, edit))
                .isInstanceOf(IllegalStateException.class);
        assertThat(childRepository.findById(childId).orElseThrow().getTenantId()).isEqualTo(tenant.getId());
    }

    @Test
    void aPriestGetsNoAccessUntilTheChurchApproves() {
        PriestDTO dto = TestDataUtil.createTestPriestDTO(church.getChurchNumber());
        priestService.registerPriest(dto);

        UserEntity pending = find(dto.getPersonalEmail());
        assertThat(pending.getTenantId()).isNull();
        assertThat(pending.getUserType()).isEqualTo(UserType.GUEST);
        assertThat(pending.getRoles()).extracting(Role::getRoleName).containsExactly("USER");

        authenticate(persistUser(uniqueEmail("admin"), fetchRole(RoleType.PRIMARY_ADMIN)));
        PriestEntity record = priestRepository.findByUser_Uuid(pending.getUuid()).orElseThrow();
        priestService.updatePriestDetails(record.getId(),
                PriestEntity.builder().status(PriestStatus.ACTIVE).build(), true);

        UserEntity approved = find(dto.getPersonalEmail());
        assertThat(approved.getTenantId()).isEqualTo(tenant.getId());
        assertThat(approved.getUserType()).isEqualTo(UserType.PRIEST);
        assertThat(approved.getPriestNumber()).isEqualTo(record.getPriestNumber());
        assertThat(approved.getRoles()).extracting(Role::getRoleName).contains("PRIEST");
    }

    @Test
    void aDeactivatedPriestLosesThePriestRoleAndGetsItBackWhenReactivated() {
        PriestEntity priest = approvedPriest();

        setStatus(priest, PriestStatus.INACTIVE);
        assertThat(roleNames(priest)).containsExactly("USER");
        assertThat(find(priest.getUser().getEmail()).getUserType()).isEqualTo(UserType.GUEST);

        setStatus(priest, PriestStatus.ACTIVE);
        assertThat(roleNames(priest)).contains("PRIEST");
    }

    @Test
    void aRemovedPriestLosesThePriestRole() {
        PriestEntity priest = approvedPriest();

        priestService.deletePriest(priest.getId());

        assertThat(roleNames(priest)).containsExactly("USER");
        assertThat(find(priest.getUser().getEmail()).getPriestNumber()).isNull();
    }

    @Test
    void registeringAPriestKeepsThePasswordOfAnExistingAccount() throws Exception {
        String email = signUp("priest.with.account");
        String password = find(email).getPassword();
        PriestDTO dto = TestDataUtil.createTestPriestDTO(church.getChurchNumber());
        dto.setPersonalEmail(email);

        priestService.registerPriest(dto);

        assertThat(find(email).getPassword()).isEqualTo(password);
    }

    private PriestEntity approvedPriest() {
        PriestDTO dto = TestDataUtil.createTestPriestDTO(church.getChurchNumber());
        priestService.registerPriest(dto);
        authenticate(persistUser(uniqueEmail("admin"), fetchRole(RoleType.PRIMARY_ADMIN)));
        PriestEntity priest = priestRepository.findByUser_Uuid(find(dto.getPersonalEmail()).getUuid()).orElseThrow();
        setStatus(priest, PriestStatus.ACTIVE);
        assertThat(roleNames(priest)).contains("PRIEST");
        return priest;
    }

    private void setStatus(PriestEntity priest, PriestStatus status) {
        priestService.updatePriestDetails(priest.getId(), PriestEntity.builder().status(status).build(), null);
    }

    private List<String> roleNames(PriestEntity priest) {
        return find(priest.getUser().getEmail()).getRoles().stream().map(Role::getRoleName).toList();
    }

    private Long apply(UserEntity applicant) {
        authenticate(applicant);
        memberService.registerMember(memberService.convertToEntity(TestDataUtil.createTestMemberDTO(church)));
        return find(applicant.getEmail()).getMembership().getId();
    }

    private UserEntity personWithoutChurch(String name) {
        UserEntity person = persistUser(uniqueEmail(name), fetchRole(RoleType.USER));
        person.assignTenant(null);
        return userRepository.save(person);
    }

    private ChurchEntity anotherChurch() {
        TenantEntity other = TestDataUtil.createTestTenantEntity();
        other.setSlug("tenant-" + UUID.randomUUID());
        other.setOwnerEmail(uniqueEmail("owner"));
        other = tenantRepository.save(other);
        ChurchEntity otherChurch = TestDataUtil.createTestChurchEntity(other);
        otherChurch.setChurchNumber("OTHER" + UUID.randomUUID().toString().substring(0, 8));
        return churchRepository.save(otherChurch);
    }

    private String signUp(String name) throws Exception {
        return signUpAs(uniqueEmail(name));
    }

    private String signUpAs(String email) throws Exception {
        authService.createUser(UserEntity.builder()
                .fullName("New Person")
                .email(email)
                .password(TestDataUtil.TEST_PASSWORD)
                .build());
        return email;
    }

    private UserEntity find(String email) {
        return userRepository.findByEmail(email).orElseThrow();
    }

    private static String uniqueEmail(String name) {
        return name + "." + UUID.randomUUID() + "@example.com";
    }
}
