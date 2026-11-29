# Life Mate API Gateway

Spring Cloud Gateway is the local entry point for browser and API requests. It listens on `127.0.0.1:8080` by default and requires Redis for rate limiting.

## Run locally

Start Redis with `docker compose -f docker/docker-compose.yml up -d redis`, then run `mvn spring-boot:run` from this directory. Start the expense service on port 8081 and AI agent service on port 8000 for the default upstream URLs. The Vite development server proxies `/api` to this gateway.

## Routes

| Path | Upstream |
| --- | --- |
| `/api/v1/expenses` and `/api/v1/expenses/**` | Expense service |
| `/api/v1/accounts` and `/api/v1/accounts/**` | Expense service |
| `/api/v1/dashboard/**` | Expense service |
| `/api/v1/categories/**` | Expense service |
| `/api/v1/onboarding/**` | Expense service |
| `/api/v1/ai/**` | AI agent service |

The internal `/api/v1/budget-alerts` receipt endpoint is deliberately not routed through the gateway. The notification service calls the expense service directly.

## API documentation

With the gateway and expense service running, open Swagger UI at `http://127.0.0.1:8080/swagger-ui.html`. The gateway serves the expense-service OpenAPI document at `http://127.0.0.1:8080/v3/api-docs/expense-service`; Swagger UI uses this same-origin gateway URL for Try it out requests.

For normal API operations, use **Authorize** and enter a Firebase Authentication ID token when gateway authentication is enabled. The gateway validates it and establishes the user identity; `X-Authenticated-User` is intentionally not a public request header. For the SMS webhook, choose the separate `X-Webhook-Token` scheme instead. The internal budget-alert receipt endpoint is excluded from the public specification.

The AI agent is a FastAPI service and provides its own interactive documentation at `http://127.0.0.1:8000/docs` when run locally.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Gateway port |
| `SERVER_ADDRESS` | `127.0.0.1` | Bind address |
| `EXPENSE_SERVICE_URL` | `http://localhost:8081` | Expense upstream |
| `AI_AGENT_URL` | `http://localhost:8000` | AI upstream |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` | Redis connection |
| `GATEWAY_ALLOWED_ORIGINS` | localhost Vite origins | Browser CORS allowlist |
| `GATEWAY_RATE_REPLENISH` | `10` | Tokens added per second |
| `GATEWAY_RATE_BURST` | `20` | Maximum tokens per client |
| `GATEWAY_AUTH_ENABLED` | `false` | Require Firebase authentication for API routes; `true` is mandatory for non-loopback binds |
| `GATEWAY_FIREBASE_PROJECT_ID` | empty | Firebase project ID used to validate ID-token issuer and audience |
| `GATEWAY_LOCAL_USER_ID` | `usr_abhishek` | Loopback-only identity used when no Firebase bearer token is supplied |
| `GATEWAY_WEBHOOK_TOKEN` | none | Dedicated `X-Webhook-Token` for SMS ingestion; at least 32 characters when gateway authentication is enabled |
| `GATEWAY_WEBHOOK_USER_ID` | `usr_abhishek` | Owner identity assigned to accepted SMS webhook calls |

Rate limiting uses the authenticated user ID after the gateway establishes an identity. Requests that do not have an identity, such as preflight requests, fall back to the direct remote IP address. Requests exceeding the limit receive HTTP 429. Forwarded IP headers are ignored because callers could forge them without a trusted reverse proxy.

Normal API requests use a Firebase Authentication ID token in `Authorization: Bearer <id-token>`. The gateway verifies the RS256 signature against Firebase's published keys, checks expiration, issuer, project audience, verified-email claim, and subject, then injects the verified Firebase UID as `X-Authenticated-User`. Caller-supplied identity headers and the bearer token are removed before forwarding.

The frontend requires verified-email Firebase accounts and sends a fresh ID token with each API request. The Firebase web configuration is public client configuration, not a server credential; restrict its API key and authorized domains in Firebase Console. The gateway rejects unverified-email tokens even if the client UI is bypassed.

The SMS webhook remains on its separate `X-Webhook-Token` credential and is assigned the configured `GATEWAY_WEBHOOK_USER_ID`; it is not a per-user SMS identity. When authentication is disabled on loopback, requests without credentials use `GATEWAY_LOCAL_USER_ID`. If a Firebase bearer token is supplied in this local mode, it is still validated and its UID is used.

When authentication is enabled, `GATEWAY_FIREBASE_PROJECT_ID` and a distinct strong webhook token are required. Authentication may be disabled only on loopback; a non-loopback bind fails startup otherwise. Keep the expense and AI services on private networks so callers cannot bypass gateway validation.

For a separately hosted frontend, set `VITE_API_BASE_URL` to the gateway's public URL ending in `/api/v1` at frontend build time, set the Firebase web app configuration, and include the frontend origin in `GATEWAY_ALLOWED_ORIGINS`. Add new users through Firebase email/password sign-up; a verified user's first authenticated request creates a zero-balance INR account and default category budgets if they do not already exist.

For a gateway running on a nondefault local port, set `API_GATEWAY_PROXY_TARGET` when starting Vite, for example `API_GATEWAY_PROXY_TARGET=http://localhost:18080 npm run dev`.
