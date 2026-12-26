# MLM backend

Spring Boot API for the Ayuvexa Lifecare website. The design is in
[`../MLM_ARCHITECTURE_AND_API_SPEC.md`](../MLM_ARCHITECTURE_AND_API_SPEC.md). Phase 1 (foundation) is built.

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
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | First start | Creates the first administrator, only if none exists. At least 8 characters. |
| `ADMIN_EMAIL` | No | Defaults to `admin@ayuvexa.com` |
| `CORS_ORIGINS` | No | Website origins, if it is served from a different origin than the API |
| `DB_POOL_SIZE` | No | Connections per instance, default 5 |
| `PORT` | No | Default 5000. Cloud Run sets it. |

## Rules for new code

- **Every endpoint needs** `@RequirePermission`, `@SignedIn` or `@PublicEndpoint`. Without one it answers `403`.
  Public paths must also be listed in `SecurityConfig`.
- **Never return 401** except for a missing session or failed sign-in: the frontend signs the user out on any 401.
- **Never edit a migration that has run.** Add a new `V8__...sql`. New tables need `created_at`, `updated_at` and the `set_updated_at` trigger (see `V6`).
