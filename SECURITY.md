# Security policy

## Supported release

The final academic release v1.0.0 is maintained for critical security corrections during evaluation.

## Demo and data safety

The public application uses isolated synthetic data. The four documented evaluator credentials are intentional academic test accounts, not production credentials. Never reuse them elsewhere. Do not upload personal or confidential records, execute real financial transactions, or configure the demo against the team's original database.

Use environment variables for database credentials and connection configuration. Never commit real passwords, private keys or access tokens. Production validates the existing schema rather than automatically creating or modifying it.

The public guest has a restricted server-side permission allowlist. Administration settings are view-only for that role; protected modifications remain restricted to authorized evaluator roles. An audit hash chain is tamper-evident, not a substitute for production security or access controls.

## Reporting

Report suspected vulnerabilities privately to the repository maintainers. Provide a reproducible description and affected version without publishing passwords, database secrets or personal data. Avoid destructive tests against the live demonstration.

## Release review

The final application tree was checked for common high-confidence secret formats (database URL credentials, provider tokens and private-key headers) and tracked build artifacts. No matching high-confidence patterns were found in that snapshot. This limited check is not a guarantee that Git history, every dependency, or every deployment is free of vulnerabilities. Historical or reused credentials should be rotated if discovered.
