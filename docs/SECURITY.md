> Original release notes. See [the India upgrade](INDIA.md) for current inventory, live updates, data and verification.

# Trust boundaries

The browser holds a 30-minute HS256 JWT in memory. Refresh clears it. The API uses explicit Authorization headers and no session cookies, so CSRF is disabled. There is no cross-origin allowlist. Reassess both choices if cookie login is introduced. Use TLS and generate a unique high-entropy signing secret. Rotate to invalidate all outstanding tokens.

BCrypt cost 11 protects credentials, with a 72-byte upper bound. Registration always grants CUSTOMER. First boot can create ADMIN from environment variables. A matching customer is never promoted. Bootstrap does not rotate an existing password. Remove the bootstrap variables after provisioning. Resource access uses the authenticated subject in SQL. The admin overview deliberately omits emails.

Throttle limits POSTs per remote address per minute per JVM to 15 auth and 120 other writes by default. Shared proxy IPs may collide. Do not trust arbitrary forwarded headers. Add a trusted edge limiter before public scale. JWT revocation, MFA, password recovery, email verification, per-user quotas and an admin audit log are future work. Keep the elevated benchmark limit local.

Secrets belong in environment settings. Never paste values into tickets, screenshots, command history or committed files. The demo accepts no card details.
