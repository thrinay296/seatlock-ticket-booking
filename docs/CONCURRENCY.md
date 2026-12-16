> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Who wins the last seat?

At PostgreSQL READ COMMITTED the claim is a conditional UPDATE. A competing writer waits for the row and rechecks its predicate on the committed version. Zero changed rows means the request loses. The conflict exception rolls back the inserted reservation and any earlier seat writes. Requests sort distinct seat IDs before taking locks. No read from the seat map authorizes a write.

```sql
update inventory set reservation_id = ?
where show_id = ? and seat_id = ? and reservation_id is null;
```

Confirmation and cancellation use SELECT FOR UPDATE on the reservation. Cleanup locks due rows with SKIP LOCKED. If confirmation locks first it must still pass a database clock check at the transition. Cleanup subsequently sees BOOKED. If cleanup wins, confirmation sees EXPIRED. The expiry job may lag by a sweep or longer under contention. A stale pointer temporarily blocks sale, never authorizes late payment. Ordering reduces deadlocks without guaranteeing their absence.

| Option | Cost and use |
|---|---|
| Explicit pessimistic read | Useful for a decision spanning several reads. Adds a round trip for a simple claim. |
| Version column | UPDATE ... WHERE version=? AND reservation_id IS NULL with version=version+1 supports stale edit detection. Many contenders would still lose. |
| Conditional update | One statement per seat, bounded here to ten. Uses PostgreSQL write locks. |
| Unique constraint | Essential backstop for inventory identity and charges. Alone it cannot decide expiry or ownership. |
| Serializable | Detects broader anomalies but requires whole transaction retries. The row-local invariant suffices here. |

An alternative trial can read a version in two sessions, update using the same old version in both and compare affected rows. No alternative throughput measurement is claimed.
