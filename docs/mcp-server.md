# MCP server for api-central

Experiment: generate an MCP server from the api-central OpenAPI spec with [Cloudflare Forge](https://github.com/cloudflare/forge) (`@cloudflare/forge` 0.3.0).

## Status

- The spec is improved for tool generation (see below).
- `forge generate --target mcp` works on the real spec and gives 35 tools.
- A smoke test with a stdio MCP server and a client lists the 35 tools (about 38 KB of schemas) and calls them. Without a session cookie every call fails with `401 UNAUTHENTICATED`, which is expected. An authenticated call was not tested.
- api-central is an OAuth authorization server for MCP clients with CIMD (see "Authentication").
- The API follows the usual conventions for machines that retry and act on their own (see "API conventions"): request ids, one error shape, idempotency keys, partial updates, dry run, read and write scopes. They were tested against a local api-central with seeded data, the spec was not regenerated with Forge since.
- The MCP server is in `services/mcp-server` (TypeScript, streamable HTTP, stateless). It exposes 22 tools so an agent can read a server's configuration and change it (see "The server"). It is tested against a stub api-central (`npm test`), not against a real login: a real token needs a Discord login through the OAuth flow.

## The server

`services/mcp-server`, `npm run dev` (needs api-central running, Node 24):

- Resource server only. `GET /.well-known/oauth-protected-resource/mcp` points at api-central as the authorization server, `/mcp` answers `401` with `WWW-Authenticate: Bearer scope="guilds:read guilds:write", resource_metadata="..."` without a valid token, clients request the scope of this challenge so they ask for write by default. A token is valid if `POST /oauth/introspect` on api-central says it is active, its audience is this server and it has `guilds:read`. It is forwarded as is to every tool call, so api-central keeps enforcing scopes and guild permissions. With a read only token the server lists only the tools with `readOnlyHint`. CORS is open (`*`, no cookies) on `/mcp` and the metadata for browser clients.
- Config (env, default in brackets):
  - `MCP_PORT` (9002), `MCP_PUBLIC_URL` (`http://localhost:9002/mcp`)
  - `MCP_MANAGEMENT_PORT` (9102): `GET /healthz` (liveness) and `GET /readyz` (200 once api-central's authorization server metadata is loaded, 503 before and while shutting down). Not to be exposed by the Service.
  - `API_CENTRAL_URL` (`http://localhost:9001`), `API_CENTRAL_PUBLIC_URL` (issuer, same as `CA__PUBLIC_URL` of api-central)
  - `SENTRY_DSN` (unset = Sentry off), `SENTRY_ENVIRONMENT` (`production`). The release is the `package.json` version.
  - `OTEL_ENDPOINT` (unset = metrics off): the OTLP HTTP receiver, `/v1/metrics` is appended like in api-central.
  - `MCP_SHUTDOWN_DRAIN_MS` (5000): how long it keeps accepting after `SIGTERM` before closing.
- Operations: the metadata is loaded with retries (exponential backoff up to 30 s), so the server starts before api-central. On `SIGTERM` readiness goes 503, it keeps serving for the drain delay, stops accepting, waits for in-flight requests and exits, after 25 s at the latest. HTTP is Hono on `@hono/node-server` (`hono/cors`, `hono/request-id`, `hono/context-storage`), the MCP endpoint is the SDK's web-standard `createMcpHandler(...).fetch` behind `requireBearerAuth`. Logs are pino JSON lines on stdout. `X-Request-Id` (the incoming one if it is 1 to 128 of `[A-Za-z0-9_.:-]`, else a new UUID) is in the logs, the response and every call to api-central (introspection and tools).
- Introspection results of active tokens are cached 30 s (at most until `exp`) by SHA-256 of the token in an `lru-cache` of at most 10000 entries, dropped when api-central answers a tool call with 401, so a revoked token keeps working here up to 30 s.
- Metrics: `mcp.tool.calls` (`tool`, `status` = `ok`, `error` or `4xx`/`5xx`, `error_code` from api-central's error body), `mcp.tool.duration` (seconds, `tool`), `mcp.introspection.failures` (`reason` = `unreachable`, `http_<status>`, `audience`). Resource `service.name=mcp-server`.
- Image: `services/mcp-server/Dockerfile` (`docker build services/mcp-server`), pushed to `ghcr.io/bot-astro/mcp-server` by CI. Version in `package.json`, `server.json` (MCP Registry), `plugin/.claude-plugin/plugin.json` and `marketplace.json` must match, CI checks it.
- The write tools take an optional `headers["idempotency-key"]` (the spec documents the header on every `POST`, `PATCH` and `PUT`). The agent picks it and reuses it when it retries a call, the server adds none: a key made per HTTP call would differ on every retry and protect nothing.
- Calls to api-central time out (5 s for the metadata and introspection, 30 s for tools). When introspection fails (unreachable, timeout, non-2xx, bad body) the MCP endpoint answers 503 with `Retry-After`, not 401, so clients keep the token.
- Skills: `services/mcp-server/plugin/skills/*/SKILL.md` are Agent Skills (the open `SKILL.md` format that Claude Code, Codex, Cursor, Gemini CLI and others read), written once and used three ways: the server sends them as `instructions` on `initialize` and serves them as MCP resources (`skill://astro/<name>/SKILL.md`) and prompts, so any MCP client gets them; the `plugin` folder is a Claude Code plugin (`.claude-plugin/plugin.json`, `.mcp.json`, `skills/`); and the folders can be copied to the skills directory of any agent that supports the format. Skills: `configure-astro` (workflow and rules for changes) and `diagnose-astro` (find why Astro misbehaves). `plugin/.mcp.json` points at production; the `plugin` folder is the root of the public repo `bot-astro/astro-mcp` (a plugin marketplace, synced by the "Publish MCP" promotion).
- Tools (the endpoints marked `@McpTool` in api-central, every other operation gets `x-forge-skip` in the spec so forge does not generate it): list guilds, channels, roles and channel permissions; get the settings; update settings and bot profile (`PATCH`, `dryRun` available); create, update, delete generators, interfaces (also move), voice role connections and templates; set the updates channel; run the one-call setup (same as `/setup`); list guild errors.
- Not exposed: billing, premium, media, `auth.me`, `discord.users.getSelf` (it returns the email, so that open decision is closed), clearing the VC cache and the error log.
- No ad-hoc endpoints were needed: the `PATCH` endpoints are partial updates with `dryRun`, so the model does not resend whole objects. Writes return the whole guild settings, no slim responses (decided).
- `src/tools` is generated, do not edit. Regenerate with `just mcp-generate`.

## Reproduce

```sh
docker compose up -d mongo redis
just mcp-generate
```

`mcp-generate` runs `generateOpenApiDocs`, which boots api-central with the `openapi` profile (placeholder secrets, only Mongo and Redis, port 9011 so it can run next to a local api-central) and writes `services/mcp-server/openapi.json`, then `npm run generate` (forge) writes `src/tools`. Both are committed: CI regenerates them and fails on a diff, so run it and commit after changing the API.

Forge generates only the tools as data (`tools/index.ts` exports `tools` and `registerTools`). The server around them is ours:

```ts
import { McpServer } from '@modelcontextprotocol/server';
import { StdioServerTransport } from '@modelcontextprotocol/server/stdio';
import { registerTools, tools } from './tools/index.js';

const server = new McpServer({ name: 'astro', version: '0.0.1' });
registerTools(server, tools, {
  baseUrl: 'http://localhost:9001',
  fetch: (input, init) => {
    const request = new Request(input, init);
    request.headers.set('cookie', `session=${process.env.ASTRO_SESSION}`);
    return fetch(request);
  },
});
await server.connect(new StdioServerTransport());
```

## What changed in the spec

Springdoc builds the spec from the code. It reads types, nullability, enums and the swagger annotations. It does **not** read KDoc, so descriptions need `@Operation` / `@Schema` (kept to the places where the name alone is not enough).

- `OpenApiConfiguration`:
  - API description (auth, errors, premium, id format), tag descriptions, `AErrorCode` meanings.
  - Fixed the security scheme, which was registered as `sessionCookie` but referenced as `session`. It is now global.
  - `OperationCustomizer`: describes the path parameters (`guildId`, `generatorId`...) and adds the 400/401/403/404/429/500 `AErrorResponse` responses to every operation, so controllers don't repeat them.
  - `ModelResolver` (`snakeCaseModelResolver`): `required` and nullable (`["string", "null"]`) come from the primary constructor of our Kotlin classes, springdoc loses the nullability. A property with a default value is not required, so tools don't have to send what the API fills or ignores (the `id` of a new template).
- Controllers: forge-style `operationId` (`guilds.generators.update`, forge splits at the last dot into group and method), descriptions, `x-forge-require-confirmation` on destructive operations, `@McpTool` on the endpoints to expose as tools (opt-in, `OpenApiConfiguration.operationCustomizer` adds `x-forge-skip` to all the others). Webhooks are under a `Webhooks` tag.
- The full replace `POST` updates are `*.replace` and not tools, the tools are the `PATCH` ones (`*.update`).
- Property names are snake_case, like the JSON the API really reads and writes (the global mapper is snake_case, springdoc documented camelCase before, so generated tools would have sent fields the API ignores). `snakeCaseModelResolver` fixes it.
- The wrong "Get bot user" summary of `/v2/discord/users/@me` is fixed, it returns the logged in user.
- The explicit 404 `@ApiResponses` on the Discord channels and roles endpoints were removed: they replaced the default 200 response, so the spec had no success schema for them.

## Forge findings

- No Arazzo, workflow or overlay support in the repo (grepped). The MCP target is one tool per operation. Levers: `operationId`, `x-forge-*` extensions, and mapping over the generated `tools` before registering.
- Tool name is `group_method` in camelCase (`guilds_generators_update`). The arguments mirror the HTTP request: `{path, query, body}`.
- Annotations come from the HTTP method. Our "update" endpoints are `POST`, so they get `idempotentHint: false`. `x-forge-require-confirmation` sets `destructiveHint` and adds a "Confirm with the user" line.
- A tool's `outputSchema` is the success body, and clients validate it.

## Findings in the spec that remain

- The shared Mongo entities (`GuildSettingsEntity`, `GeneratorSettings` with about 45 fields, `InterfaceData`, `TemplateData`) are request and response bodies, with no descriptions (`shared:core` has no swagger dependency).
- Every write returns the whole guild settings.
- `updatesChannel.update` (`PUT`) and `interfaces.move` have no `PATCH` or dry run, they are not partial updates.
- `discord.users.getSelf` returns the user's email.

## Authentication

api-central is the OAuth authorization server for MCP clients (hand rolled, `OAuthServerController`), Discord is only the login step:

1. The client sends the user to `GET /oauth/authorize` with `client_id` = the HTTPS URL of its metadata document (CIMD). api-central fetches it (`McpClientMetadataService`: https only, public hosts only, no redirects, 5 s, 10 KB), requires the `redirect_uri` to be listed in it and PKCE `S256`.
2. The request is saved in Redis (10 minutes) and bound to the user: right away if there is a session cookie, otherwise after the normal Discord login (`/v2/auth/discord` with `mcp_request_id`, the Discord callback binds it).
3. The user lands on the website's consent page (`/authorize?request_id=...`, astro-bot.space repo). It reads the request with `GET /v2/auth/mcp-requests/{id}` (client name, host, scopes) and answers with `POST /v2/auth/mcp-requests/{id}` (`approve`, optional `scopes`), which returns the client's `redirect_uri` with `code` (or `error`), `state` and `iss` for the browser to follow. Both need the dashboard session of the user the request is bound to (403 otherwise, 404 when expired or already answered) and are not tools.
4. `POST /oauth/token` exchanges the code (PKCE checked, one use, 1 minute) for an opaque access token (1 hour) and a refresh token (30 days, rotated on every use). Only SHA-256 hashes are stored in Redis (`MCP_*` keys in `McpOAuthService`).
5. `AuthFilter` accepts `Authorization: Bearer`, it resolves the user and uses the stored Discord token like it does for the cookie. Permissions per guild are the same as in the dashboard.

Hardening:

- **Audience (RFC 8707)**: `resource` on authorize and token must be `CA__MCP_RESOURCE_URL` (`invalid_target` otherwise, a missing one defaults to it). It is stored in the code and the tokens, and `/oauth/introspect` returns it as `aud`, the MCP server rejects any other.
- **Scopes**: introspection returns `scope`, the MCP server hides the write tools from read only tokens. The consent page lets the user grant read only when the client asked for write, the granted scopes are in the token response.
- **Refresh token reuse**: every authorization is a grant (`MG:` key, 30 days, renewed on rotation) and all its tokens check it. A rotated refresh token is remembered (`MRU:`), using it again deletes the grant, so the leaked and the legitimate tokens stop working (access tokens within seconds, they check the grant on every request). A client that retries a refresh after a timeout also hits this and has to log in again.
- **Code reuse (RFC 6749 4.1.2)**: an exchanged code is remembered for 10 minutes (`MACU:` → grant id), using it again deletes the grant.
- **Revocation (RFC 7009)**: `POST /oauth/revoke` (in the metadata as `revocation_endpoint`) always answers 200. A refresh token deletes its grant, an access token only itself.
- **Connected apps**: `GET /v2/auth/grants` lists the active grants of the user (`id`, `client_id`, `client_name`, `scopes`, `created_at`, `last_used_at` from `MGL:`, updated on every Bearer request), `DELETE /v2/auth/grants/{id}` deletes one (204, 404 if not the user's). Only with the dashboard session, a Bearer token gets 403. Not `@McpTool`, so they never become tools.
- **Rate limit**: authenticated requests (cookie or Bearer) share one bucket per user (`UserIdRateLimitFilter`), anonymous ones are limited by IP, so MCP users don't share the bucket of the MCP pod's IP. The client IP is the standard Spring Boot forwarded-header support (`server.forward-headers-strategy: native`, Tomcat `RemoteIpValve`) reading `CF-Connecting-IP` from internal proxies, and the ingress accepts only Cloudflare (`api-central-cloudflare-only` in bot-astro/infra), so the header can't be forged.
- **Logout**: the dashboard logout keeps the Discord token while the user has active grants (`MUG:` set), so MCP tokens survive it.
- **CORS**: `/oauth/token`, `/oauth/revoke` and the metadata allow any origin without credentials. The consent endpoints are called by the website with the session cookie, so they use the dashboard CORS config (allowed origins only, JSON body, preflighted).
- **Loopback redirect URIs**: for `http://localhost` and `http://127.0.0.1` redirect URIs any port matches (RFC 8252 7.3), native clients like Claude Code listen on a random port.
- **CIMD fetch**: OkHttp with a DNS lookup that rejects non public addresses, so the connection goes only to the checked addresses.

Not done yet:

- Set `CA__PUBLIC_URL` (issuer) and `CA__MCP_RESOURCE_URL` in api-central and the matching variables of the MCP server in each environment, and deploy it (manifests in bot-astro/infra).

## API conventions

Modelled on what Stripe and similar APIs do, because an LLM client retries, times out and edits without seeing the whole object.

| Feature | How it works |
|---|---|
| Request id | `RequestIdFilter` reuses the caller's `X-Request-Id`, else Cloudflare's `CF-Ray` (Traefik adds no request id), else generates `req_...`. Ids that are not 8 to 128 safe characters are ignored. The MCP server applies the same rules and forwards its id. It is in the MDC (log pattern `[%X{requestId}]`), the `X-Request-Id` response header and `request_id` of errors. Exposed through CORS. |
| One error shape | `AErrorResponse`: `code`, `message`, `param` (field path like `rename_conditions.x` or query parameter), `request_id`. The rate limit filter and the security handlers go through `ControllersExceptionHandler` too. The OAuth `/oauth/token` keeps the RFC 6749 shape. |
| Retry-After | On 429 (our limiter and Discord's) and on `409 IDEMPOTENCY_IN_PROGRESS`, from `AException.retryAfterSeconds`. |
| Idempotency | `Idempotency-Key` header on `POST`, `PATCH` and `PUT` (`IdempotencyFilter`). Per user, 24 h in Redis (`IDK:` keys). Only 2xx responses are stored and replayed (`Idempotent-Replayed: true`), a failed request releases the key. Same key with another request: 422 `IDEMPOTENCY_KEY_REUSED`. Concurrent: 409. Not on multipart. MCP agents pass their own key as a tool argument. |
| Partial updates | `PATCH` on the update endpoints of generators, interfaces, connections, templates, guild settings and the bot profile (`MergePatchHelper`, JSON Merge Patch). Nested objects merge, lists are replaced, null resets to the default. Unknown fields are a 400. The body schemas are generated (`GeneratorSettingsPatch`...) with nothing required. |
| Dry run | `?dryRun=true` on those same `PATCH` endpoints (`@SupportsDryRun`): everything runs, nothing is saved or sent to Discord, the would-be guild settings are returned. Any other endpoint answers 400 (`DryRunInterceptor`). It is a query parameter, not a header, so it is a normal tool argument. |
| Scopes | `guilds:read` for `GET`/`HEAD`, `guilds:write` for everything else and it includes read. Enforced once in `SecurityConfig`, and `McpToolInterceptor` limits tokens to the `@McpTool` endpoints and the OAuth ones (403 otherwise). No scope requested means both (the consent page can still grant read only), the dashboard cookie has both. A missing scope is 403 `INSUFFICIENT_SCOPE` with `WWW-Authenticate: Bearer error="insufficient_scope"`. |

Not done on purpose: pagination (lists are small), `expand`, prefixed ids, date based versions.

## Options

| Option | Pros | Cons |
|---|---|---|
| A. 1:1 tools on the current endpoints | No backend work | A model must send the full `GeneratorSettings` back and can clobber fields. Big outputs. `POST` updates have wrong hints. |
| B. A on a curated subset (`x-forge-skip`, tool overrides in the server) | Cheap, fine for read tools | Semantics don't change |
| C. Task-shaped endpoints for MCP (for example slim responses) | Safe small tools, correct hints, forge generates them as they are | New controller layer to maintain. The `PATCH` part of it is done, writes still return the whole guild settings |

Recommendation: B for the read tools (guilds, channels, roles, settings, errors), C for writes.

## Open decisions

- Writes keep returning the whole guild settings, no slim responses (decided).
- Test with a real MCP client (OAuth login through Discord) and tune the tool descriptions from what the agent gets wrong.
