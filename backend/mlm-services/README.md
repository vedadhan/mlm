# MLM backend

Spring Boot API for the Ayuvexa Lifecare website. The design is in
[`../MLM_ARCHITECTURE_AND_API_SPEC.md`](../MLM_ARCHITECTURE_AND_API_SPEC.md). Phases 1 (foundation), 2 (members and binary tree), 3 (wallets), 4 (catalogue, orders and payments), 5 (activation) and 6 (compensation) are built.

The API runs at `http://localhost:5000/api`, where the frontend's dev server expects it.

## Run it

**Without installing a database.** Data is lost when it stops:

```
mvn spring-boot:test-run "-Dspring-boot.run.main-class=com.mlm.ecommerce.LocalServer"
```

**With your own PostgreSQL 16.** Create a database named `mlm`, then:

```
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

This connects to `localhost:5432` as `postgres` / `postgres`. Set `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` to change that.

The `local` profile adds demo data and two logins: `AYU100245` / `demo@123` and `ADMIN` / `12345`.
It refuses to start on Cloud Run or together with the `prod` profile.

## Test it

```
mvn test
```

Tests start their own PostgreSQL 16. Docker is not needed.

## Environment variables

| Variable | Needed | Meaning |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Yes | PostgreSQL connection |
| `JWT_SECRET` | Yes | At least 32 random bytes. Changing it signs everyone out. |
| `DATA_ENCRYPTION_KEY` | Yes | 32 random bytes in Base64, for PAN and bank account numbers. **Back it up: without it they cannot be read.** |
| `FILES_DIR` | Yes | Folder for KYC documents. On Cloud Run, mount a private Cloud Storage bucket here; the container's own disk is lost at every restart. |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | First start | Creates the first administrator, only if none exists. At least 8 characters. |
| `ADMIN_EMAIL` | No | Defaults to `admin@ayuvexa.com` |
| `CORS_ORIGINS` | No | Website origins, if it is served from a different origin than the API |
| `DB_POOL_SIZE` | No | Connections per instance, default 5 |
| `JOBS_TRIGGER` | Yes | `http` on Cloud Run, where Cloud Scheduler calls the jobs. `spring` on a server that is always on. |
| `JOBS_OIDC_AUDIENCE`, `JOBS_SERVICE_ACCOUNT` | With `http` | The audience and service account email set on the Cloud Scheduler jobs |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | No | All three or none. Without them members can only pay from their wallet. |
| `RAZORPAY_MOCK` | No | `true` confirms orders **without any money**. For demonstrations only. |
| `COMPANY_GSTIN`, `COMPANY_ADDRESS`, `COMPANY_STATE` | Before selling | Printed on invoices. The state (default Uttar Pradesh) decides between CGST + SGST and IGST. |
| `PORT` | No | Default 5000. Cloud Run sets it. |

## Before the first live order

No matching, direct referral or monthly bonus is paid until `plan.confirmed` is `true`. Set the approved percentages and
caps first. The week and month in which it is switched on are the first ones to be paid.

## Rules for new code

- **Every endpoint needs** `@RequirePermission`, `@SignedIn` or `@PublicEndpoint`. Without one it answers `403`.
  Public paths must also be listed in `SecurityConfig`.
- **Never return 401** except for a missing session or failed sign-in: the frontend signs the user out on any 401.
- **Change the tree or BV only through** `BinaryTree` and `BvLedger`, inside a transaction.
- **Move money only through** `WalletLedger`, inside a transaction. Call `lockAll` first when two wallets are involved.
  Wrap requests that move money in `Idempotency`.
- **Create income only through** `Incomes`. Its `sourceKey` stops the same event from paying twice.
- **Change plan settings with an SQL `UPDATE` or the API, never by replacing the row:** a trigger dates the changes of
  `plan.confirmed` and `matching.frequency`, and closings depend on those dates.
- **Change stock only through** `Stock`, and an order's status only through `OrderLifecycle`.
- **Take locks in this order:** order, products, wallets, tree. Never call Razorpay inside a transaction.
- **Add scheduled work as a task in** `Jobs`, never as another Cloud Scheduler job: three are free.
- **Record every administrator change** with `AuditLog`. Never pass it a password, PAN or full account number.
- **After a bulk import of members,** run `ANALYZE members`, or tree queries can be very slow until PostgreSQL catches up.
- **Never edit a migration that has run.** Add the next number. New tables need `created_at`, `updated_at` and the `set_updated_at` trigger (see `V6`).
