# Interactive demonstration access

The live demo uses a separate Neon child branch (`public-demo`). Do not activate guest access on the team's original database or on a database containing real financial or personal information.

## Deployment

Set the following environment variables **only on the isolated demo Render service**:

* `FRWSS_DEMO_ENABLED=true`
* `FRWSS_DEMO_EXPECTED_DB_HOST=<direct-host-of-public-demo-Neon-branch>`

The feature is off by default. Production startup refuses demo provisioning unless the JDBC hostname exactly matches the expected host. Provisioning adds one reserved `demo` user and `ROLE_DEMO` when absent and appends a user creation event to the audit chain. It does not replace existing accounts, update passwords, re-enable a disabled demo user, or change the database schema.

Visitors use the **Try Interactive Demo** button. The dedicated account's generated BCrypt password is never displayed or embedded in the login page. Guest sessions expire after 15 idle minutes, with a maximum of five concurrent sessions. Evaluator accounts continue to use normal username/password authentication and their existing roles.

Guest pages do not automatically poll notification badges, so an unattended browser does not continuously consume hosting resources or extend the demo session.

## Guest permissions

The guest may browse financial, reconciliation, payment, report, workflow, tax, audit and aggregate administration screens, read-only User Management and Tax Configurations; upload and save at most 200 synthetic rows in a 256 KB file; add manual records; run reconciliation; submit records into workflows; simulate payment actions; and generate reports. Bulk uploads, updates to existing records, workflow approval/verification, audit acknowledgements, direct webhook/REST mutations, messaging writes, account switching and user/security/tax administration writes are reserved for existing evaluator roles. These restrictions are enforced by a method-and-path allowlist on the server, independently from the UI.

All guests share the isolated synthetic dataset and the demo audit identity. This is a portfolio demonstration; visitors should not upload personal or sensitive information. Disable `FRWSS_DEMO_ENABLED` to withdraw guest access. An administrator can also disable the reserved account without changing existing evaluator identities.
