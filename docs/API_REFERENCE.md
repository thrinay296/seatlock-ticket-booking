> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# HTTP reference

Open /swagger-ui/index.html or /v3/api-docs. Send JSON and an Authorization header with Bearer followed by the login token. UUIDs identify holds and bookings. Numeric IDs identify catalog records. Prices are INR.

| Method and path under /api | Body or result |
|---|---|
| POST /auth/register or /auth/login | email, password → token, role |
| GET /catalog/shows | Future listings with event, venue, start instant and price |
| GET /catalog/shows/{id}/seats | id, label, status |
| POST /reservations | {"show":1,"seats":[1,2]} → id, expires |
| POST /reservations/{id}/confirm | {"scenario":"SUCCESS"} with Idempotency-Key UUID header → id, outcome |
| POST /reservations/{id}/cancel | Empty body, releases or refunds |
| GET /history | Up to 200 owned reservations, ordered by expiry |
| GET /admin/resources | Event, theatre and screen lists |
| POST /admin/events | name, description, kind MOVIE or EVENT |
| POST /admin/theatres | name |
| POST /admin/screens | theatre ID, name, rows 1–26, columns 1–50 |
| POST /admin/shows | event and screen IDs, starts ISO instant, positive price |
| DELETE /admin/{type}/{id} | Remove an unused event, theatre, screen or show using plural type |
| GET /admin/bookings | Recent reservations across accounts |
| POST /admin/bookings/{id}/cancel | Same cutoff as customer |

Auth and catalog are public. Admin paths require ADMIN. Other API routes require a valid bearer token. HTTP 400 indicates invalid input, 401 missing or bad credentials, 403 insufficient role, 404 missing or unowned resource, 409 state conflict and 429 throttling. A 200 on payment returns the simulated outcome, including FAILURE or TIMEOUT. Always inspect it.
