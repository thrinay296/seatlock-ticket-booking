> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Local verification • 15 December 2026

Windows, AMD Ryzen 7 7730U, 16 logical processors, Corretto 21.0.13, Maven 3.9.11, Spring Boot 3.5.14, PostgreSQL 18.4 on loopback. Flyway reported that its tested range ended at 17. Docker was unavailable locally. Compose and Testcontainers use 17. No paid or public load tests.

## Correctness

Maven verify completed with 11 tests, zero failures, errors or skips. BookingTest exercised registration, login, admin denial, a twelve-worker single winner, independent seats, multi-seat rollback, reuse across shows, ownership, expiry, cancellation, idempotency, failure, timeout, refunds and an expiry race. CheckoutTest exercised a cancelled hold with Mockito. The race check accepts either consistent final state and does not prove every interleaving.

For local native testing set TEST_DB_URL to a disposable JDBC database ending in /seatlock_test, and DB_USER and DB_PASSWORD to its credentials. Run mvn verify. The fixture truncates inventory and transaction tables and assumes an initially empty database with the demo seed. Without TEST_DB_URL it starts Testcontainers. The container path was not run locally.

Separate HTTP checks used two JVMs sharing PostgreSQL with five requests per JVM. One 200 and nine 409 responses. An earlier attempt timed out while testing against a running JAR being rebuilt. Fresh copies were used for the successful check. Admin creation returned 200 for all four resource types. Chrome exercised sign-up, seat selection, simulated failure then success, cancellation, refund label and admin login. The homepage fit a 390 px viewport. Readiness returned UP and /v3/api-docs returned 200.

## Reservation workload

JMeter 5.6.3, 512 MB generator heap, one request per virtual user, one shared bearer identity, one dedicated fresh show per run, 10 application pool connections, PostgreSQL max_connections 45. App, database and generator shared the host with other processes. No payment step. This measures reservation contention, not unique logins or completed purchases. Each row is one run. Duration spans first sample start to last sample end. Throughput counts all attempts including client failures. Tails are nearest-rank milliseconds across all samples.

|Ramp s|Seats|Users|OK|409|Other errors|Duration s|Req/s|Mean ms|P95|P99|DB holds|Bookings|
|--:|---|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|--:|
|1|hot|10|1|9|0|0.19|52.63|188|190|190|1|0|
|1|spread|10|10|0|0|0.479|20.88|476.9|479|479|10|0|
|1|hot|50|1|49|0|0.211|236.97|197.7|208|208|1|0|
|1|spread|50|50|0|0|0.512|97.66|497.34|508|510|50|0|
|1|hot|100|1|99|0|0.292|342.47|257.54|280|284|1|0|
|1|spread|100|100|0|0|0.537|186.22|506.68|523|529|100|0|
|1|hot|500|1|142|357|0.857|583.43|495.99|826|844|1|0|
|1|spread|500|169|0|331|1.116|448.03|758.34|1077|1094|169|0|
|1|hot|1000|1|104|895|1.134|881.83|494.32|1046|1102|1|0|
|1|spread|1000|105|0|895|1.538|650.2|878.06|1430|1499|105|0|
|15|hot|500|1|499|0|12.128|41.23|53.34|250|259|1|0|
|15|spread|500|500|0|0|12.641|39.55|77|418|423|500|0|
|15|hot|1000|1|923|76|11.923|83.87|85.67|454|486|1|0|
|15|spread|1000|940|0|60|12.048|83.0|155.25|738|756|940|0|

Hot means all requests target one seat. Spread uses distinct seats. The database held exactly the successful count after each run. No bookings were created. Connection failures under burst load limit what can be inferred about sustained server capacity. The longer ramp reduced failures. The 1,000-user result is incomplete in both profiles. The one-second ramp can produce shorter measured intervals because sample timers exclude setup.

Preliminary attempts excluded from the table included a looping plan stopped manually, subsequent 429s and six client bind errors in a 50-user attempt. The final plans explicitly disable looping. The sandbox denied registry access, so JMeter used a temporary in-memory Java preferences provider.

## Reproduce

Use only an isolated local demo database. Start the JAR on 127.0.0.1 with PORT=18322, SERVER_ADDRESS=127.0.0.1, DEMO=true and WRITE_LIMIT=10000. Set PGPORT, PGDATABASE, PGUSER, PGPASSWORD for the same local cluster and JMETER_HOME for JMeter 5.6.3. Put java and psql on PATH. Set LOCAL_BENCHMARK=yes and run `python load/run.py` from the repository root. Set RAMP=15 and run `python load/run.py 500 1000` for the paced profile. The harness creates persistent test fixtures and reports rows to stdout. Start with a fresh directory for JTL files if reusing show IDs. Never use these settings on public hosting.

## Hosted verification

[GitHub Actions](https://github.com/thrinay296/seatlock-ticket-booking/actions/runs/49582221931) passed on merged commit e9db182, including PostgreSQL Testcontainers and the Docker build. Render reported Spring startup in 124.7 seconds and both migrations succeeded on Neon PostgreSQL 17. Initial readiness attempts timed out during startup. Once live, readiness and liveness returned UP. Swagger UI and the OpenAPI JSON returned HTTP 200.

On 15 December 2026 Chrome displayed the public schedule and selected A01 and A02 for ₹600. The HTTPS API returned 30 shows, accepted registration and login, denied customer access to admin resources with 403, reserved one seat, simulated timeout then success, replayed the same confirmation without a second booking, and showed a cancelled booking and available seat after refund simulation. No public load tests were run.
