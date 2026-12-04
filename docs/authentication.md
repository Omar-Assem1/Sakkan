# Authentication and request security

This note describes the implementation in `backend/src/main/java/com/sakan`. The system has local username/password login, Google OpenID Connect sign-in, and stateless JWT authentication for API requests.

## Main components

| Component | Responsibility |
| --- | --- |
| `auth/web/AuthController` | Public registration, member login, admin login, Google handoff exchange/completion, and authenticated `/me` endpoints. |
| `auth/service/AuthService` | Validates self-service roles, hashes new local passwords, checks credentials, and returns a bearer JWT. |
| `user/service/UserService` and `user/repository/UserRepository` | Persist and query users; local passwords are stored in `password_hash`. |
| `common/security/SecurityConfig` | Stateless Spring Security chain, public and role-gated routes, JWT decoder, role conversion, CORS, and BCrypt encoder. |
| `auth/security/LoginRateLimitFilter` and `LoginAttemptLimiter` | Limit failed POSTs to `/api/auth/login` and `/api/auth/admin/login` by remote client address. |
| `auth/service/JwtService` | Signs HS256 access tokens with user ID subject, username, roles, issued-at, and expiry claims. |
| `common/security/RestAuthenticationEntryPoint` and `RestAccessDeniedHandler` | Return consistent JSON 401 and 403 responses. |
| `auth/security/GoogleOAuthSuccessHandler` and `GoogleOAuthService` | Complete Google OIDC login, create a short-lived one-time handoff, then exchange it for a Sakan JWT. |
| `auth/service/SeededAdminRunner` | Creates one initial admin from environment configuration, storing only a BCrypt hash. |

## Local username/password request flow

1. `POST /api/auth/register` validates `RegisterRequest`. `AuthService.register` only accepts `BUYER_TENANT`, `OWNER`, or `AGENT`; it BCrypt-hashes the password before calling the user service. Admin and maintenance roles cannot be self-selected.
2. `POST /api/auth/login` (or `/api/auth/admin/login`) passes through `LoginRateLimitFilter`. After five failed responses from an address within 15 minutes, the next attempt gets 429 and `Retry-After`. A successful login resets that address's failure count.
3. `AuthService.authenticate` loads the user and calls BCrypt `matches`. Unknown users and passwordless Google users still incur a dummy BCrypt comparison. Disabled accounts, bad passwords, and non-admin accounts on the admin endpoint all receive the same authentication failure.
4. `JwtService` signs an HS256 token that expires after 24 hours. The login response contains `token` and `tokenType: "Bearer"`.
5. The client sends `Authorization: Bearer <token>` on protected API calls. Spring's resource-server filter verifies the signature and expiry; `JwtAuthenticationConverter` maps the token's `roles` claim to `ROLE_*` authorities. URL rules and `@PreAuthorize` enforce role access. `CurrentUserProvider` reads the ID from `sub` and roles from the verified security context.

## Google sign-in request flow

1. Spring Security starts the Google OIDC redirect under `/oauth2/authorization/google` and validates the provider response at `/login/oauth2/code/google`.
2. `GoogleOAuthSuccessHandler` reads the verified subject/email claims and asks `GoogleOAuthService` to create a cryptographically random one-time code. Only a SHA-256 hash of that code is stored in `google_login_handoffs`; the code expires after five minutes.
3. The browser is redirected to the configured frontend callback with the one-time code. The frontend posts it to `POST /api/auth/google/exchange` (or completes new account registration at `/api/auth/google/complete`).
4. The service locks and validates the handoff, removes it after successful use, and issues the same Sakan HS256 JWT. Google access/ID tokens are not used as API bearer tokens.

## Credentials and token handling

- `ADMIN_USERNAME`, `ADMIN_PASSWORD`, `ADMIN_EMAIL`, `JWT_SECRET`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, and `CORS_ALLOWED_ORIGINS` are runtime environment settings. `.env.example` contains development-only examples; real secrets must not be committed.
- `JWT_SECRET` has no application default and must contain at least 32 UTF-8 bytes. Both signing and verification are pinned to HS256. Startup errors do not print the supplied secret.
- Local passwords are BCrypt-hashed before storage. The user entity deliberately has no generated `toString`, and authentication code avoids logging passwords, hashes, tokens, or user credentials.
- JWTs are bearer credentials: anyone holding one can act as that user until it expires. The backend is stateless and does not persist or revoke JWTs. Angular's `TokenStorageService` stores the token in `localStorage`, and `auth.interceptor.ts` adds it only to backend API requests. Since scripts running in the page can read browser storage, XSS protection remains important; clients should never put tokens in URLs or logs.
- Google handoff values are random, short-lived, single-use, and stored only as SHA-256 hashes. This limits exposure if the handoff table is read.
- CORS uses exact origins from `CORS_ALLOWED_ORIGINS`, comma-separated. It is a browser policy and does not replace API authentication or authorization.
- The login limiter is in-memory and per application instance. With multiple backend replicas or restarts, the failure budget is not shared/persistent; deployments needing a cluster-wide limit should move this state to a shared store. It keys on the socket address and deliberately ignores untrusted `X-Forwarded-For`.

## Configuration

Set `CORS_ALLOWED_ORIGINS` to exact origins such as `https://sakan.example,https://admin.sakan.example`. Do not include paths or use `*`. The default `http://localhost:4200` is for local development. `app.security.login-rate-limit.max-attempts` and `window-minutes` default to 5 and 15.

Swagger describes the bearer JWT scheme at `/swagger-ui.html`; both login operations document the 401 failure and 429 response, including the `Retry-After` header. The checked-in `docs/openapi.json` includes the same rate-limit response contract. CORS and rate limiting are in-memory/configuration concerns and require no database migration or Flyway change.

## Request IDs and operational health

Every HTTP request receives an `X-Request-ID`. Clients may send a value containing 1–64 ASCII letters, digits, periods, underscores, or hyphens, beginning with a letter or digit. The server echoes a valid supplied value; missing or unsafe values are replaced with a generated UUID. The same ID is placed in the logging context and returned in the response header so client reports can be matched to backend logs. Console logs use ECS structured JSON and include the `requestId` field on request-scoped entries.

`GET /actuator/health` is public and reports overall health plus component statuses, including the database status. Detailed health data is hidden. Only the `health` and `info` actuator endpoints are exposed over HTTP; readiness and liveness health groups are enabled. This adds no application data or schema objects, so no Flyway migration is needed.
