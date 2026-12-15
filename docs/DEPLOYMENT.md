# Deployment checklist

Local verification and cloud verification are separate. No public URL is asserted here.

1. Run mvn verify with Java 21 and Docker for PostgreSQL Testcontainers. The Actions job also builds the image. The Dockerfile skips tests during packaging because the test stage needs Docker.
2. Provision a free Neon project with PostgreSQL 17. Use the direct database endpoint and a dedicated role that owns the application schema. Set DB_URL to jdbc:postgresql://HOST/DB?sslmode=verify-full and provide DB_USER and DB_PASSWORD separately. Use a trusted CA bundle if required. Keep credentials out of the URL.
3. Import render.yaml on Render, confirm Free and connect the reviewed GitHub branch. Configure secrets in the provider dashboard. Use a new high-entropy signing key and a unique bootstrap mailbox and password of 16–72 ASCII characters. After the first sign-in remove bootstrap variables. Leave WRITE_LIMIT at its default. The app reads PORT. Render terminates TLS.
4. Inspect startup logs for both Flyway migrations, check /actuator/health/readiness and /actuator/health/liveness over HTTPS, and verify /swagger-ui/index.html and /v3/api-docs. Test registration, hold, failed retry, confirmation, history and cancellation in a browser. Restart and confirm persisted history. Do not load-test public hosting.
5. Review login throttling behind the proxy. Monitor cold starts, pool utilization, memory and quota. Revert the image only with a compatible schema. Back up data before migrations and prefer forward fixes.

[Render Free](https://render.com/docs/free) sleeps after 15 minutes of inactivity and has ephemeral application storage. [Neon Free](https://neon.com/pricing) offers 100 CU-hours per project monthly. Scheduler queries can keep database compute awake while the app is running. Both tiers are intended here at zero cost within quota. Confirm current limits and avoid paid upgrades. The seed schedule covers 30 days from initial migration.
