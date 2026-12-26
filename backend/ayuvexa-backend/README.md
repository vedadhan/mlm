# Ayuvexa backend

Spring Boot API for the Ayuvexa Lifecare website. The design is in
[`../MLM_ARCHITECTURE_AND_API_SPEC.md`](../MLM_ARCHITECTURE_AND_API_SPEC.md). All seven phases of its build order are built.

The API runs at `http://localhost:5000/api`, where the frontend's dev server expects it.

## Run it

**Without installing a database.** The program brings its own PostgreSQL 16. Data is lost when it stops:

```
mvn spring-boot:test-run "-Dspring-boot.run.main-class=com.ayuvexa.backend.LocalServer"
```

**With your own PostgreSQL 16,** to keep the data. Create an empty database named `mlm`; the tables are made at the first start:

```
mvn spring-boot:run "-Dspring-boot.run.profiles=local"
```

This connects to `localhost:5432` as `postgres` / `postgres`. Set `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` to change that.

The `local` profile adds demo data and two logins: `AYU100245` / `demo@123` and `ADMIN` / `12345`.
It refuses to start on Cloud Run or together with the `prod` profile.

### Look at the data

While the server runs, connect a tool such as DBeaver or pgAdmin:

| | Host and port | Database | User / password |
| --- | --- | --- | --- |
| Without installing | `localhost:5433` | `mlm` | `postgres` / `postgres` |
| Your own | `localhost:5432` | `mlm` | yours |

### Try the endpoints

[`requests.http`](requests.http) holds ready-made requests for the VS Code extension "REST Client": sign in, add funds, order, approve.
From PowerShell:

```powershell
$api = "http://localhost:5000/api"
$login = Invoke-RestMethod "$api/auth/login" -Method Post -ContentType "application/json" -Body '{"userId":"AYU100245","password":"demo@123"}'
Invoke-RestMethod "$api/members/AYU100245/topup-wallet" -Headers @{ Authorization = "Bearer $($login.token)" }
```

### Mock data or real data

`MOCK_DATA` decides where replies come from. Restart after changing it.

```powershell
$env:MOCK_DATA = "true"    # sample data; nothing is saved
$env:MOCK_DATA = "false"   # the database (default)
```

- A mocked reply has the header `X-Mock-Data: true`, and the log says so at the start.
- **Still real:** signing in, the session and passwords, so a database is needed in both modes. Roles and permissions work as usual.
- Every member sees the sample member `AYU100245`.
- Filters, search and paging work. The reply to a change repeats what was sent, but **nothing is remembered**, and the business rules
  (balances, stock, duplicate emails) are not checked. Use real data to test those.
- It works only with the `local` profile, which cannot start in production.
- The samples are in `src/main/resources/mock/data`, one file each; `routes.json` says which endpoint uses which file.

## Test it

```
mvn test
```

Tests start their own PostgreSQL 16. Docker is not needed.

## Database scripts

The application runs the scripts in `src/main/resources/db/migration` itself, once each and in order. Nothing has to be run by hand.
To set up an empty server database yourself, use the single file [`database/setup_database.sql`](database/README.md).
`db/local/R__demo_data.sql` is demo data for the `local` profile and must never reach production.

## Environment variables

| Variable | Needed | Meaning |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Yes | PostgreSQL connection |
| `JWT_SECRET` | Yes | At least 32 random bytes. Changing it signs everyone out. |
| `DATA_ENCRYPTION_KEY` | Yes | 32 random bytes in Base64, for PAN and bank account numbers. **Back it up: without it they cannot be read.** |
| `FILES_DIR` | Yes | Folder for KYC documents, payment receipts, photos and product images. On Cloud Run, mount a private Cloud Storage bucket here; the container's own disk is lost at every restart. |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | First start | Creates the first administrator, only if none exists. At least 8 characters. |
| `ADMIN_EMAIL` | No | Defaults to `admin@ayuvexa.com` |
| `CORS_ORIGINS` | No | Website origins, if it is served from a different origin than the API |
| `DB_POOL_SIZE` | No | Connections per instance, default 5 |
| `JOBS_TRIGGER` | Yes | `http` on Cloud Run, where Cloud Scheduler calls the jobs. `spring` on a server that is always on. |
| `JOBS_OIDC_AUDIENCE`, `JOBS_SERVICE_ACCOUNT` | With `http` | The audience and service account email set on the Cloud Scheduler jobs |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | No | All three or none. Without them members can only pay from their wallet. |
| `RAZORPAY_MOCK` | No | `true` confirms orders **without any money**. For demonstrations only. |
| `MOCK_DATA` | No | `true` answers with sample data. Only with the `local` profile. |
| `COMPANY_GSTIN`, `COMPANY_ADDRESS`, `COMPANY_STATE` | Before selling | Printed on invoices. The state (default Uttar Pradesh) decides between CGST + SGST and IGST. |
| `PORT` | No | Default 5000. Cloud Run sets it. |

## Before the first live order

No matching, direct referral or monthly bonus is paid until `plan.confirmed` is `true`. Set the approved percentages and
caps first, with `PUT /api/admin/settings`. **Set `payout.limit_pct` too:** without it the repurchase bonuses alone can take 63% of an order
(specification section 5.14). The week and month in which it is switched on are the first ones to be paid.

## Rules for new code

- **Every endpoint needs** `@RequirePermission`, `@SignedIn` or `@PublicEndpoint`. Without one it answers `403`.
  Public paths must also be listed in `SecurityConfig`.
- **Every endpoint also needs a sample** in `src/main/resources/mock`. `MockDataTest` fails if one is missing or its fields differ from the real reply.
- **Never return 401** except for a missing session or failed sign-in: the frontend signs the user out on any 401.
- **Change the tree or BV only through** `BinaryTree` and `BvLedger`, inside a transaction.
- **Move money only through** `WalletLedger`, inside a transaction. Call `lockAll` first when two wallets are involved.
  Wrap requests that move money in `Idempotency`.
- **Create income only through** `Incomes`. Its `sourceKey` stops the same event from paying twice.
- **Change plan settings through the API,** which checks the values. If it must be SQL, use `UPDATE` and never replace the row: a trigger dates the changes of
  `plan.confirmed` and `matching.frequency`, and closings depend on those dates.
- **Change stock only through** `Stock`, and an order's status only through `OrderLifecycle`.
- **Take locks in this order:** order, products, wallets, tree. Never call Razorpay inside a transaction.
- **Add scheduled work as a task in** `Jobs`, never as another Cloud Scheduler job: three are free.
- **Record every administrator change** with `AuditLog`. Never pass it a password, PAN or full account number.
- **After a bulk import of members,** run `ANALYZE members`, or tree queries can be very slow until PostgreSQL catches up.
- **Never edit a migration that has run.** Add the next number. Then write `database/setup_database.sql` again: `mvn test -Dtest=SetupScriptTest -Dsetup.write=true`. New tables need `created_at`, `updated_at` and the `set_updated_at` trigger (see `V6`).
