> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# PostgreSQL model

```mermaid
erDiagram
 roles ||--o{ accounts : grants
 accounts ||--o{ reservations : owns
 theatres ||--o{ screens : contains
 screens ||--o{ seats : defines
 screens ||--o{ shows : hosts
 events ||--o{ shows : schedules
 shows ||--o{ inventory : offers
 seats ||--o{ inventory : reused
 shows ||--o{ reservations : receives
 reservations o|--o{ inventory : claims
 reservations ||--o| bookings : becomes
 bookings ||--|{ booking_items : retains
 seats ||--o{ booking_items : identifies
 reservations ||--o{ payments : records
```

V1 is authoritative. Composite foreign keys constrain inventory to the show's screen and the reservation's show. The inventory primary key supports seat lookup. A null holder means available. Booked rows retain their pointer until cancellation. Booking items preserve the original labels by reference even after release. Screen deletion is blocked by linked records. Released unbooked holds lose their seat labels.

The partial due index limits cleanup to active holds. The owner and expiry index serves recent history. The holdings index supports release and totals. The payment primary key scopes retries to one reservation. A partial unique index allows at most one successful payment and one refund per hold. Monetary values use exact numeric rupees. PostgreSQL timestamptz stores instants, and the browser localizes them.

Check for active bookings with missing or different inventory. Expect zero rows.

```sql
select b.id, x.seat_id from bookings b
join reservations r on r.id=b.id
join booking_items x on x.booking_id=b.id
left join inventory i on i.show_id=r.show_id and i.seat_id=x.seat_id
where b.cancelled is null and i.reservation_id is distinct from b.id;
```

V2 can seed a fresh database once. Set DEMO before first startup. To extend the schedule later, use the venue desk. Never edit a migration already applied to a shared database.
