# FRWSS release and maintenance policy

## Final capstone baseline

- Release: v1.0.0 (final academic milestone).
- Default branch: main.
- Deployed application revision: bb69e9d5e6b9c92d916e1e3f9665e697309734a0.
- Live demonstration: https://frwss-demo.onrender.com/
- Production is the isolated synthetic demo, not a financial service.

## Feature freeze

After final release, no new features or unrelated refactoring are accepted during assessment. Keep the repository available to evaluators; do not archive until the assessment and any required maintenance are complete.

Critical bug fixes, security corrections and necessary documentation corrections may be submitted on separate branches. Review changes, obtain passing CI, verify the affected behavior against isolated synthetic data, and merge only the approved change. Issue a patch release when necessary. Do not force-push the default branch, rewrite released tags, or modify the live database through test jobs.

## Release gates

1. Java 21 Maven verification against isolated H2.
2. Docker image build and isolated PostgreSQL smoke test.
3. Review authorization, secret handling, and release diff.
4. Verify the public demonstration, login, read-only administration previews and team presentation.
5. Tag the reviewed revision and publish release notes.
6. Deploy only an approved release to Render; retain the existing Free plan and database isolation.

## Academic scope

The application reconciles financial records and supports workflow and audit history. All payment operations remain simulations. Real payments, transfers and production financial processing are out of scope.
