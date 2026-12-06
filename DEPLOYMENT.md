# Deploy FRWSS on Render Free and Neon

FRWSS is a single Spring Boot application with an embedded Thymeleaf frontend. The Docker image uses Java 21 and starts the production profile. No live financial transactions are executed.

## Preconditions

1. Provision an isolated synthetic PostgreSQL database or Neon test branch for initial validation. Keep the existing database untouched during tests.
2. Back up the existing database and verify the backup can be restored. Review its schema against the current application. The production profile uses Hibernate `validate` and disables SQL initialization. It does not create or modify the schema automatically.
3. Review existing account credentials. Retire or rotate all publicly known default passwords and review approval PINs. Production does not run the demo account seeder. Never commit database URLs containing passwords or local credentials.
4. Review historic credentials in Git and rotate any that are still valid or were reused. Use a dedicated database role limited to the required application permissions; do not grant schema ownership or audit deletion rights where feasible.
5. Run `./mvnw -B verify -Dspring.profiles.active=test` on Java 21. The test profile uses an in-memory H2 database. Run PostgreSQL integration and workflow smoke tests on the isolated database as a separate release gate.

## Create the Render web service

- Select **New > Web Service**, connect the personal GitHub repository, and select the tested deployment branch.
- Choose **Docker**, the **Free** instance type, repository root and `./Dockerfile`.
- Select the closest available region to Neon. Keep automatic deployment off until validation is completed.
- Set the health check path to `/health` (HTTP liveness only, does not expose database information).
- Add `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` directly in Render's environment settings. `DB_URL` must use `jdbc:postgresql://<host>/<database>?sslmode=require` or a verified TLS configuration; do not put the password in the URL. Set `SPRING_PROFILES_ACTIVE=prod` and `SECURITY_ENABLED=true`.
- Do not supply database credentials as Docker arguments, build secrets or CI variables. The build does not connect to Neon.
- The application binds to `PORT` (Render provides it). The Dockerfile supplies initial Java memory options; override `JAVA_TOOL_OPTIONS` only after measuring memory.

## Release verification

On the isolated database, check login, role restrictions, ingestion, reconciliation, approvals, reports, notifications and audit-chain verification. Test restart recovery and resource consumption with representative synthetic data. Pending previews, login sessions and generated reports awaiting download are temporary; committed database rows persist.

Confirm schema validation and review existing accounts before changing the deployment's database environment variables to the existing Neon database. If schema validation fails, stop, review the differences and apply an approved migration separately. Do not switch Hibernate to `update`, `create`, or `create-drop` against existing data.

Render Free is suitable for limited demonstrations; the application starts with a 5 MB upload ceiling, a small Hikari connection pool and bounded Tomcat threads. Measure memory before adjusting these limits. No paid service is required for this setup; monitor Render and Neon free allowances.
