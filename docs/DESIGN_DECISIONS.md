> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Design decisions

- One deployable JAR keeps browser and API same-origin and allows one database transaction to cover inventory, booking and payment records. Split services only for independent ownership or measured scaling needs.
- JPA handles account persistence. Explicit SQL makes lock predicates, batch generation and projection boundaries visible. A second persistence style adds maintenance overhead.
- A rectangular layout is generated once per screen. Replace unused definitions by removing and recreating them. Linked records are protected. Show start times must differ per screen, but duration overlap is not modeled.
- Holds expire conservatively. A background job may run late, especially after hosting sleeps. The confirmation deadline is checked independently.
- Add a shared limiter if multiple replicas need global quotas. Consider a transactional outbox for real payment reconciliation. Introduce a queue, cache or orchestrator only after measurements justify its operating cost.
