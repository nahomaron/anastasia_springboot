# Backend source inventory

Snapshot ae373c543d0c0fa8dd549778733d67c78ce8eb5f. Counts physical lines incl. blank lines in production Java or client TS, HTML and styles under src. Excludes build output, generated native wrappers, dependencies, translations, binary assets, SQL and test files from application lines. Boilerplate within maintained source is included.

| Measure | Working source census |
| --- | --- |
| Application source files / physical lines | 958 / 70,214 |
| Test-root Java files or client specs | 218 |
| Files with JUnit declarations or client specs | 166 |
| Source and test path/content fingerprint (SHA-256) | dfb07f74e3b1ab079337dd64b368e944496f30593b908535dc9a2d54bc213db1 |

## Direct package inventory

| Package | Declared version (clients include locked version) | Scope |
| --- | --- | --- |
| spring-boot-starter-actuator | BOM / parent | compile |
| spring-boot-starter-data-jpa | BOM / parent | compile |
| spring-boot-starter-mail | BOM / parent | compile |
| spring-boot-starter-websocket | BOM / parent | compile |
| spring-boot-starter-hateoas | BOM / parent | compile |
| spring-security-messaging | BOM / parent | compile |
| spring-data-commons | BOM / parent | compile |
| flyway-core | BOM / parent | compile |
| flyway-database-postgresql | BOM / parent | compile |
| spring-boot-starter-oauth2-client | BOM / parent | compile |
| spring-boot-starter-security | BOM / parent | compile |
| spring-boot-starter-web | BOM / parent | compile |
| s3 | BOM / parent | compile |
| sesv2 | BOM / parent | compile |
| spring-boot-starter-thymeleaf | BOM / parent | compile |
| spring-boot-starter-validation | BOM / parent | compile |
| twilio | 11.0.0 | compile |
| bucket4j-core | 8.0.1 | compile |
| guava | 33.5.0-jre | compile |
| slf4j-api | BOM / parent | compile |
| logback-classic | BOM / parent | compile |
| spring-boot-devtools | BOM / parent | runtime |
| spring-boot-docker-compose | BOM / parent | runtime |
| h2 | BOM / parent | runtime |
| postgresql | BOM / parent | runtime |
| spring-boot-configuration-processor | BOM / parent | compile |
| lombok | ${lombok.version} | compile |
| mapstruct | ${org.mapstruct.version} | compile |
| lombok-mapstruct-binding | 0.2.0 | compile |
| spring-boot-starter-test | BOM / parent | test |
| spring-security-test | BOM / parent | test |
| jjwt-api | BOM / parent | compile |
| jjwt-impl | BOM / parent | runtime |
| jjwt-jackson | BOM / parent | runtime |
| mockito-core | BOM / parent | test |
| datafaker | 2.5.2 | compile |
| springdoc-openapi-starter-webmvc-ui | 2.8.11 | compile |
| annotations | 26.0.2-1 | compile |
| rest-assured | 5.5.6 | test |
| json-schema-validator | 5.5.0 | test |
| jackson-databind | ${jackson.version} | compile |
| allure-junit5 | ${allure.version} | test |
| allure-rest-assured | ${allure.version} | test |
| javafaker | 1.0.2 | test |
| jakarta.xml.bind-api | 4.0.2 | compile |
| jaxb-runtime | 4.0.5 | runtime |
| junit-jupiter | 1.21.3 | test |
| postgresql | 1.20.1 | test |
| spring-retry | BOM / parent | compile |
| spring-aspects | BOM / parent | compile |
| spring-boot-starter-cache | BOM / parent | compile |
| spring-boot-starter-data-redis | BOM / parent | compile |
| embedded-redis | 0.7.3 | test |
| stripe-java | 31.0.0 | compile |
| spring-kafka | BOM / parent | compile |
| kafka-avro-serializer | 7.6.1 | compile |
| spring-boot-starter | BOM / parent | compile |
| spring-dotenv | 3.0.0 | compile |
| core | 3.5.3 | compile |
| javase | 3.5.3 | compile |
| pdfbox | ${pdfbox.version} | compile |

## Largest maintained units

| Source | Lines |
| --- | --- |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/services/marriage/service/MarriageCaseServiceImpl.java` | 2028 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/MemberServiceImpl.java` | 1400 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/users/service/UserServiceImpl.java` | 1365 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/core/auth/service/AuthServiceImpl.java` | 1066 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/groups/service/GroupServiceImpl.java` | 995 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/onboarding/TenantDemoTemplateCloneService.java` | 856 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/appointments/service/AppointmentServiceImpl.java` | 817 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/onboarding/TenantDemoWorkspaceSeederService.java` | 760 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/calendar/service/CalendarOccurrenceServiceImpl.java` | 631 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/TenantWorkspaceLifecycleService.java` | 615 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/events/service/EventServiceImpl.java` | 610 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/card/MembershipCardService.java` | 582 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/ImageAssetServiceImpl.java` | 577 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/registration/service/ChildServiceImpl.java` | 567 |
| `src/main/java/com/anastasia/Anastasia_BackEnd/modules/accounting/service/impl/TransactionServiceImpl.java` | 552 |

## Package census

| Package | Java files | Lines |
| --- | --- | --- |
| AnastasiaBackEndApplication.java | 1 | 43 |
| TestControllers | 4 | 233 |
| TestSupport | 1 | 44 |
| common/auditing | 5 | 258 |
| common/aws | 5 | 161 |
| common/cache | 1 | 115 |
| common/config | 16 | 768 |
| common/email | 4 | 169 |
| common/exception | 5 | 574 |
| common/filter | 4 | 502 |
| common/i18n | 3 | 167 |
| common/security | 5 | 643 |
| common/specification | 2 | 249 |
| common/utils | 7 | 437 |
| core/auth | 49 | 4282 |
| core/kafka | 10 | 432 |
| core/notification | 83 | 5534 |
| core/outbox | 5 | 313 |
| db | 1 | 96 |
| infrastructure/persistence | 1 | 21 |
| modules | 1 | 36 |
| modules/accounting | 64 | 3438 |
| modules/appointments | 30 | 1920 |
| modules/calendar | 30 | 2347 |
| modules/common | 4 | 241 |
| modules/dashboard | 16 | 948 |
| modules/events | 31 | 2374 |
| modules/groups | 26 | 2109 |
| modules/mobile | 19 | 808 |
| modules/payments | 33 | 2555 |
| modules/platform | 43 | 2203 |
| modules/publiccontact | 4 | 424 |
| modules/registration | 232 | 22740 |
| modules/services | 135 | 6651 |
| modules/staff | 11 | 808 |
| modules/users | 52 | 3521 |
| seeder | 4 | 723 |
| seeder/seeders | 11 | 1327 |

## Test inventory

Source presence establishes intent. Test results need revision-specific evidence.

- `src/test/java/com/anastasia/Anastasia_BackEnd/AnastasiaBackEndApplicationTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/auth/AuthSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/auth/AuthTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/avatar/AvatarNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/avatar/AvatarPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/avatar/AvatarSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/child/ChildNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/child/ChildPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/child/ChildSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/church/ChurchNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/church/ChurchPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/church/ChurchSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/event/EventNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/event/EventPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/event/EventSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/group/GroupNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/group/GroupPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/group/GroupSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/member/MemberNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/performance/PerformanceTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/priest/PriestNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/priest/PriestPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/priest/PriestSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/security/PhaseOneSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/tenant/TenantNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/tenant/TenantPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/tenant/TenantSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/user/UserNegativeTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/user/UserPositiveTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/Api/tests/user/UserSecurityTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/AuthControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/ChildControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/ChurchControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/EventControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/GroupControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/MemberControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/MobileControllerTenantIsolationIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/PaymentControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/PlatformAdminRegistrationControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/PlatformSubscriptionAdminBillingOverrideControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/PriestControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/SesSnsWebhookControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/TenantControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/UserControllerIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/controller/UserTenantIsolationIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/repository/TokenRepositoryIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/repository/UserRepositoryIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/AuthAndUserServicesIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/AuxiliaryServicesIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/EventVisibilityServiceIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/GroupAndEventServicesIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/NotificationInboxVisibilityIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/PlatformAdminRecoveryServiceIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/RegistrationServicesIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/IntegrationTest/service/cache/MemberServiceCacheIT.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/accounting/security/AccountingTenantResolverTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/auth/RoleTypeAuthorizationCatalogTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/auth/UserPrincipalAuthorizationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/auth/UserPrincipalTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/calendar/CalendarEntryServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/calendar/GeezCalendarSupportTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/common/config/EmailStartupValidationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/common/config/PublicUrlStartupValidationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/common/email/SesEmailDeliveryServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/common/exception/GlobalExceptionHandlerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/config/ApplicationConfigTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/config/RateLimiterConfigTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/config/S3ConfigTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/config/TenantContextTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/AuthControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/ControllerAuthorizationAnnotationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/FundControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/GroupControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/MobileControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/PaymentControllerTenantContextTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/PlatformAdminControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/PlatformAdminRegistrationControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/PriestControllerTenantOverrideTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/PublicContactControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/TenantControllerTenantAccessTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/TransactionControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/UserControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/controller/WebhookControllerUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/channel/EmailNotificationServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/config/WebSocketAuthChannelInterceptorTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/processors/GenericNotificationProcessorTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/service/NotificationInboxServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/service/SesNotificationServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/service/SesSnsMessageVerifierTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/core/notification/service/TenantEmailPolicyServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/filter/HibernateTenantFilterTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/filter/JwtFilterTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/filter/TenantFilterTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/groups/support/GroupSecuritySupportTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/json/EventDtoContractTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/mappers/ChildMapperUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/mappers/GroupMapperUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/mappers/MemberMapperUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/mappers/SimpleMappersUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/notification/domain/NotificationEventTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/notification/template/DevEmailPreviewControllerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/notification/template/EmailTemplateServiceRenderTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/notification/template/TemplateResolverTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/notification/template/TemplateServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/payments/PaymentCheckoutSagaTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/payments/stripe/StripeReadinessServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/OnboardingBillingReadinessServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/OnboardingCookieProfileConfigurationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/OnboardingSessionAccessServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/TenantOnboardingBillingControllerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/TenantOnboardingBillingServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/TenantOnboardingProvisioningServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/registration/onboarding/TenantSelfServiceUpgradeBillingServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/repository/AuditRepositoryUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/repository/ChildRepositoryUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/repository/GroupRepositoryUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/repository/MemberRepositoryUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/repository/UserRepositoryUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/security/CustomPermissionEvaluatorTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/security/OAuth2AuthenticationHandlerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/security/SecurityConfigTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/EventAttendanceServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/EventServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/GroupServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/appointments/AppointmentServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/auth/AuthServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/auth/LogoutServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/auth/RoleServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/auth/UserServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/card/MembershipCardServiceTenantScopeTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/dashboard/MemberDashboardServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/dashboard/TenantAdminDashboardServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/event/EventReportServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/event/QrCheckInServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/marriage/MarriageCaseServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/onboarding/OnboardingEmailVerificationControllerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/onboarding/OnboardingEmailVerificationServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/onboarding/OnboardingStripeWebhookServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/onboarding/TenantSubscriptionStripeWebhookServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/onboarding/WebhookReceiptSanitizerTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/platform/admin/PlatformAdminActionServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/publiccontact/PublicContactServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/ChildServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/ChurchServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/ImageAssetServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/MemberServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/PriestServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/SubscriptionServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/TenantBillingOverrideServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/TenantServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/registration/TenantWorkspaceLifecycleServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/services/BaptismRequestServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/sms/PhoneVerificationServiceUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/service/staff/StaffServiceImplUnitTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/specification/ChildSpecificationsTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/specification/MemberSpecificationTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/users/service/CustomUserDetailServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/util/AttendanceTimeValidatorTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/util/JwtUtilTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/util/RateLimiterServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/UnitTests/util/SecurityUtilsTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/modules/accounting/service/ReconciliationServiceImplTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/modules/accounting/service/ReportServiceImplTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/modules/accounting/service/TransactionServiceImplTests.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/modules/payments/application/query/PaymentQueryServiceTest.java`
- `src/test/java/com/anastasia/Anastasia_BackEnd/util/JwtUtilTest.java`
