> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Reservation and payment

1. Select 1–10 distinct seats for a future show. The hold ends after HOLD_SECONDS (300 by default) or at showtime, whichever comes first.
2. Simulate SUCCESS, FAILURE or TIMEOUT. A timeout is a returned outcome, with no artificial network delay. Failure and timeout preserve an unexpired hold. A deliberate retry uses a new UUID. A transport retry reuses its key.
3. Checkout serializes on the owned reservation. Identical keys replay the original outcome. Reusing a key with a changed scenario conflicts. Repeating success after booking returns the same booking ID. Look up current status in history after any cancellation.
4. Success changes state, totals the held inventory, writes booking items and records payment in one transaction. A failed write rolls everything back.
5. Cancellation of a hold releases the inventory. A booked ticket can be cancelled strictly more than one hour before the start. The same transaction records one simulated full refund. Repeated cancellation is harmless.

For a real provider, validate ownership and amount before initiating payment. Persist an attempt and stable provider key, then call outside locks. Authenticate webhooks, deduplicate provider events and reconcile unknown outcomes. If captured funds cannot be matched to a committed booking, enqueue a durable void or refund, retry with a stable key and escalate unresolved mismatches. Never retry an unknown capture as a new charge.
