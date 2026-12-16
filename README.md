# SeatLock

A movie and event booking system that handles two customers choosing the same seat at the same time.

**Java 21 · Spring Boot 3.5.14 · Spring MVC · PostgreSQL · Flyway · Spring Data JPA · Hibernate · Spring Security · JWT · vanilla JavaScript**

The modular monolith serves the UI and API together. A conditional PostgreSQL upsert claims each show-specific seat in a stable order. If any seat is taken, the whole transaction rolls back. Confirmation, cancellation and scheduled expiration serialize on the reservation row. Payment is simulated.

[![Verify SeatLock](https://github.com/thrinay296/seatlock-ticket-booking/actions/workflows/verify.yml/badge.svg)](https://github.com/thrinay296/seatlock-ticket-booking/actions)

## Cinema demo

Choose Hyderabad and open a featured film to try the complete flow. The snapshot includes 165 cities, 789 community-mapped cinemas in 117 cities and 141 listings across eight languages. Operating status is unverified. Screens, showtimes, seat demand, prices and payments are simulated. Typography stands in for licensed posters. See [sources, rights, architecture and limitations](docs/INDIA.md).

```mermaid
flowchart LR
 Browser -->|REST + JWT| Spring
 Spring -->|atomic show and seat claim| PostgreSQL
 PostgreSQL -->|committed show ID| Relay
 Relay -->|STOMP refresh| Browser
```

Movies link to cities and languages. Screens share physical seats across shows. Sparse inventory stores a unique show and seat pair on first claim. The database controls five-minute holds. The browser refreshes after a change and reconnects after a dropped socket.

![Hyderabad listings](docs/cinema.png)
[Mobile](docs/phone.png) · [Showtimes](docs/sessions.png) · [Live hold](docs/held.png) · [Ticket](docs/qr.png) · [Admin](docs/metrics.png)

## Run locally

1. Install Docker with Compose. Copy .env.example to .env. Set DB_PASSWORD and JWT_SECRET to independent random values, using at least 32 random bytes for the signing key. Keep DEMO=true for the first startup. Optional admin bootstrap requires ADMIN_EMAIL and a unique 16–72 byte ASCII ADMIN_PASSWORD.
2. Run `docker compose up --build`. Open [SeatLock](http://localhost:8080), [Swagger](http://localhost:8080/swagger-ui/index.html) or [readiness](http://localhost:8080/actuator/health/readiness). The named database volume persists across restarts.
3. Register with a 10+ character password. Pick a show, reserve seats and simulate a payment. Sign in with the admin account for the venue desk.

For a native build, install Java 21 and Maven, export the same settings plus DB_URL in JDBC format and DB_USER for an empty PostgreSQL database. Run `mvn -DskipTests package` then `java -jar target/seatlock.jar`. For tests run `mvn verify` with Docker available or use the [isolated database procedure](docs/TEST_REPORT.md).

## Evidence and limits

13 local tests passed. Ten distinct customers across two JVMs produced one hold and nine conflicts. In a synchronized 100-user JMeter burst, independent seats yielded 100 successes with 668 ms p95. At 1,000 users only 682 independent holds succeeded, with 318 connection failures. See [all four workloads](docs/india-benchmarks.csv) and [test conditions](docs/INDIA.md).

[Live demo](https://seatlock-ticket-booking.onrender.com) · [Swagger](https://seatlock-ticket-booking.onrender.com/swagger-ui/index.html) · [Readiness](https://seatlock-ticket-booking.onrender.com/actuator/health/readiness) · [CI runs](https://github.com/thrinay296/seatlock-ticket-booking/actions)

The free service sleeps when idle. Allow a few minutes for startup. Rectangular layouts, a five-day rolling cinema schedule plus legacy events, simulated payments, per-instance throttling and recent history limited to 200 entries. AI-assisted implementation and documentation.

[Architecture](docs/ARCHITECTURE.md) · [Database](docs/DATABASE.md) · [Concurrency](docs/CONCURRENCY.md) · [Booking flow](docs/BOOKING_FLOW.md) · [API](docs/API_REFERENCE.md) · [Security](docs/SECURITY.md) · [Deployment](docs/DEPLOYMENT.md) · [Decisions](docs/DESIGN_DECISIONS.md)
