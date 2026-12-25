# Repository Guidelines

## Project Structure & Module Organization
This is a church management API. Each customer church is a tenant and may see only its own data.

Source lives under `src/main/java/com/anastasia/Anastasia_BackEnd`:

- `modules/<area>`: one folder per business area (`registration`, `payments`, `accounting`, `events`, `services` and so on), each with its own controllers, services, repositories and models.
- `core`: sign-in and permissions (`auth`), notifications, Kafka and the outbox.
- `common`: request filters, security rules, configuration and shared helpers.

Migrations are in `src/main/resources/db/migration`, email templates in `src/main/resources/templates`. Tests are in `src/test/java/com/anastasia/Anastasia_BackEnd`: `UnitTests`, `IntegrationTest` (needs Docker) and `Api`. The Angular app is in the separate repository `anastasia_angular`.

## Build, Test, and Development Commands
The README has the steps for a first start on your computer.

- `./mvnw spring-boot:run`: start the API with your local `application.yml`.
- `./mvnw test -Dgroups='!experimental'`: unit tests.
- `./mvnw -Ptest verify -DskipApiTests=true`: unit and integration tests, as in CI.
- `./mvnw checkstyle:check` and `./mvnw -DskipTests compile spotbugs:check`: style and bug scan.

## Coding Style & Naming Conventions
Use Java 21 with standard Spring Boot formatting (4-space indentation, braces on same line). Service beans end with `Service`, controllers with `Controller`, repositories extend Spring Data interfaces and use plural domain names. Prefer Lombok for boilerplate (`@Getter`, `@Builder`), MapStruct for DTO mapping, and keep DTOs with their module.

## Testing Guidelines
Write JUnit 5 tests. Name unit tests `*UnitTest` or `*Test` and integration tests `*IT`. Use Mockito for mocking and REST Assured for API tests.

`CrossTenantAccessIT` calls every endpoint that takes an ID as a user of another church. When it reports an unknown ID, add a sample record for it there.

## Commit & Pull Request Guidelines
Branch from `staging` and open pull requests into `staging`. `main` holds releases and is behind.

Follow the existing convention `NN: concise summary`, where `NN` maps to the relevant task or issue number. Each commit should isolate a logical change and include updated documentation or tests. PRs must describe the feature, reference tickets, list breaking changes, and attach screenshots or API samples when behavior shifts. Confirm CI passes and Allure/JaCoCo artifacts are attached when QA review is required.

## Security & Configuration Tips
This repository is public. Never commit secrets, and never describe an unfixed security problem in a file, commit or pull request. Secrets go in environment variables or the ignored `.env` file. AWS S3 and STS credentials are resolved via IAM roles or local `.env` files ignored by Git. When updating security modules, check the filters in `common/filter` and `common/security` and JWT handling classes for regression risks. Every query for a record by ID must also check its tenant; `common/security/TenantAccessGuard` helps.
