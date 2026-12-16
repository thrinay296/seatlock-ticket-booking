> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Request path

The browser loads static HTML, JS and CSS from the same Spring Boot JAR as the API. A bearer filter authenticates before MVC binds and validates records. Controllers translate HTTP. Services own policy and transaction boundaries. PostgreSQL is shared across processes.

| Package | Responsibility | Storage |
|---|---|---|
| auth | Sign-up, login, bootstrap, throttling | Accounts via Spring Data JPA and Hibernate |
| catalog | Event and venue definitions, generating inventory | JdbcTemplate for set-based inserts and read projections |
| booking | Holds, expiry, simulated checkout, refunds | JdbcTemplate for conditional writes and row locks |

The application uses one datasource. Flyway migrates before Hibernate validates. Scheduled work runs on each instance. The simulator returns a scenario immediately and never opens a transaction. The JSON history view omits account details. Keep the web process stateless except for the per-process limiter.

Operational boundaries include one primary database, a bounded connection pool, the JVM scheduler and a browser clock used only for display. Inspect readiness before routing traffic. Watch database lock waits, pool acquisition time, conflicts, payment retries and the age of the oldest due hold.
