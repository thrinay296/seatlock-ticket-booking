# SeatLock

A movie and event booking system that handles two customers choosing the same seat at the same time.

**Java 21 · Spring Boot 3.5.14 · Spring MVC · PostgreSQL · Flyway · Spring Data JPA · Hibernate · Spring Security · JWT · vanilla JavaScript**

The modular monolith serves the UI and API together. A conditional PostgreSQL update claims each show-specific seat in a stable order. If any seat is taken, the whole transaction rolls back. Confirmation, cancellation and scheduled expiration serialize on the reservation row. Payment is simulated.

![SeatLock listings](docs/listings.png)
![Interactive seat map](docs/seats.png)

## Run locally

1. Install Docker with Compose. Copy .env.example to .env. Set DB_PASSWORD and JWT_SECRET to independent random values, using at least 32 random bytes for the signing key. Keep DEMO=true for the first startup. Optional admin bootstrap requires ADMIN_EMAIL and a unique 16–72 byte ASCII ADMIN_PASSWORD.
2. Run `docker compose up --build`. Open [SeatLock](http://localhost:8080), [Swagger](http://localhost:8080/swagger-ui/index.html) or [readiness](http://localhost:8080/actuator/health/readiness). The named database volume persists across restarts.
3. Register with a 10+ character password. Pick a show, reserve seats and simulate a payment. Sign in with the admin account for the venue desk.

For a native build, install Java 21 and Maven, export the same settings plus DB_URL in JDBC format and DB_USER for an empty PostgreSQL database. Run `mvn -DskipTests package` then `java -jar target/seatlock.jar`. For tests run `mvn verify` with Docker available or use the [isolated database procedure](docs/TEST_REPORT.md).

## Evidence and limits

11 local tests passed. Ten requests across two application processes produced one winner. JMeter found one winner in every reported single-seat run. Connection failures affected larger bursts. See the [test report](docs/TEST_REPORT.md) before interpreting throughput.

[Live demo](https://seatlock-ticket-booking.onrender.com) · [Swagger](https://seatlock-ticket-booking.onrender.com/swagger-ui/index.html) · [Readiness](https://seatlock-ticket-booking.onrender.com/actuator/health/readiness) · [Verified CI](https://github.com/thrinay296/seatlock-ticket-booking/actions/runs/49582221931)

The free service sleeps when idle. Allow a few minutes for startup. Rectangular layouts, a 30-day starter schedule, simulated payments, per-instance throttling and recent history limited to 200 entries. AI-assisted implementation and documentation.

[Architecture](docs/ARCHITECTURE.md) · [Database](docs/DATABASE.md) · [Concurrency](docs/CONCURRENCY.md) · [Booking flow](docs/BOOKING_FLOW.md) · [API](docs/API_REFERENCE.md) · [Security](docs/SECURITY.md) · [Deployment](docs/DEPLOYMENT.md) · [Decisions](docs/DESIGN_DECISIONS.md)
