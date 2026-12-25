# anastasia_springboot
Anastasia Church management api

## Run it on your computer

You need Java 21 and Docker.

```bash
cp src/main/resources/application.yml.example src/main/resources/application.yml
echo "ANASTASIA_JWT_CURRENT_SECRET=$(openssl rand -base64 48)" >> .env
docker compose up -d postgres
./mvnw spring-boot:run
```

`http://localhost:8080/actuator/health` then answers `{"status":"UP"}`. Both new files are ignored by Git. Skip the first line if you already have an `application.yml`.

Payments, text messages, file uploads and Google sign-in need real keys in `.env`; `.env.staging.example` lists the names. For uploads without AWS, also start `localstack`.

`AGENTS.md` describes the code and the checks. `docs/ci-cd.md` describes releases.

## Accounting Module Enhancements

- Full double-entry posting for income, expenses, transfers, and journal entries with Kafka-driven payment capture integration.
- Reporting API now produces period-aware Balance Sheet and Income Statement outputs (monthly, quarterly, half-year, annual, and custom ranges) using ledger aggregates.
- Bank reconciliation service matches statement lines to ledger activity, highlights outstanding/unrecorded items, and computes adjusted balances.
- QuickBooks IIF import/export pipeline enabling round-trip data exchange with account auto-mapping and journal validation.
