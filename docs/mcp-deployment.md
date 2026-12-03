# MCP server: from experiment to production

Plan to deploy the MCP server (`services/mcp-server`, see `mcp-server.md`) and publish it in the official connector directories, the MCP Registry and the website.

## Status (2026-11-30)

Deployed to production and published to the MCP Registry on 2026-11-30 (`space.astro-bot/astro` 1.0.0, plugin in `bot-astro/astro-mcp` tag `v1.0.0`). Not submitted to the directories yet, currently at F3 (submit to the Anthropic Connectors Directory). #68, #72, infra#25 and astro-bot.space#53 are merged.

### Incident: api-central 403 (2026-11-30, 09:22 to 09:37)

infra#25 attached the `api-central-cloudflare-only` ipAllowList (Cloudflare's IPv4 ranges) to the api-central ingress, and every request to `api.astro-bot.space` got Traefik's `403 Forbidden` for about 15 minutes: the API, the dashboard and MCP logins. infra#26 detached the middleware on prod and staging, it stays defined in `apps/api-central/base`.

Root cause not confirmed. The setup should work: the Hetzner load balancer sends proxy protocol (`load-balancer.hetzner.cloud/uses-proxyprotocol: "true"`) and Traefik trusts it from `127.0.0.1/32,10.0.0.0/8` (`k8s-resources/traefik/values.yaml` in `Giuliopime/gport`), so the client address Traefik matches should be Cloudflare's. It is not: the allow list refused every request, and gport#9/#10 hit the same thing on 2026-11-24 (trusting Cloudflare's ranges for `X-Forwarded-For` did not keep the client ip, so forwarded headers went to `insecure`). Nothing logs that address today (no Traefik access logs, api-central does not log the client ip). Likely causes: the load balancer does not actually send proxy protocol to the node ports, or Traefik's client address is the node or load balancer `10.x` address.

Impact until fixed: api-central takes the client ip from `CF-Connecting-IP`, which a request that skips Cloudflare (straight to the load balancer IP) can forge. It only feeds the anonymous per-IP rate limit, authenticated requests are limited per user.

Fix, in order, each a draft PR:

1. Giuliopime/gport#11: Traefik JSON access logs for 4xx/5xx only, keeping `ClientHost`, `X-Forwarded-For`, `X-Real-Ip`, `Cf-Connecting-Ip`. Then `curl https://api.astro-bot.space/v2/auth/grants` (401) and read `ClientHost` in `kubectl -n traefik logs deploy/traefik`. A Cloudflare address means the allow list works; a `10.x` one means proxy protocol does not reach Traefik, check the load balancer's service settings in the Hetzner console and the Traefik entrypoint. Drop the access logs once done, they hold client IPs.
2. bot-astro/infra#27: reattach on staging only, check `api-staging` answers 200 through Cloudflare and 403 straight to the load balancer.
3. bot-astro/infra#28 (stacked on #27): reattach on prod, `curl` the metadata right after the sync, revert on any 403.

If proxy protocol cannot be made reliable, the alternative that does not depend on addresses is Cloudflare Authenticated Origin Pulls (mTLS from Cloudflare to the origin, a Traefik `TLSOption` with Cloudflare's origin pull CA on the api hostnames).

Cloudflare's Browser Integrity Check (zone wide) answers 1010 to the `Python-urllib` user agent on every host, MCP and OAuth endpoints included. httpx, requests, Go, Java, Node and axios pass, so the MCP SDKs and the hosted clients are not affected; turn it off for `mcp.` and `api.` with a configuration rule if a client reports 403s.

| PR | Content |
|---|---|
| bot-astro/astro#68 | MCP server, api-central OAuth and hardening, generation pipeline, CI/CD (Phases 0, 1, 3) |
| bot-astro/infra#25 | Workload, ingress `mcp.astro-bot.space`, DNS record, Grafana dashboard (Phase 2, Phase 6 dashboard) |
| bot-astro/astro-bot.space#53 | Privacy and terms, Connected apps page, AI agents guide (Phase 0 website, Phase 5 website) |

The public repo `bot-astro/astro-mcp` exists and is empty, the "Publish MCP" promotion fills it.

Tested end to end (again after the refactors) on a local stack (api-central, MCP server, bot, website) against the Astro Dev server, with the Claude Code client id: Discord login, consent with write and read only, every tool family (reads, generators with dry run and real writes, templates, voice role connections, `PREMIUM_REQUIRED` on interfaces, 403 on a guild not managed), refresh rotation, refresh token reuse revoking the grant, `/oauth/revoke`, disconnecting from Connected apps, dashboard logout keeping the MCP connection.

Bugs found by that test and fixed in #68:

- Loopback redirect URIs had to match exactly, Claude Code listens on a random port (RFC 8252 7.3: any port matches now).
- The consent form failed with "Invalid CORS request": `Referrer-Policy: no-referrer` makes the browser send `Origin: null`, and behind the proxy the scheme Spring sees differs from the page's. Obsolete since the consent page moved to the website.
- Every property of every tool schema was required (springdoc loses Kotlin nullability), templates could not be created by an agent. Required and nullable now come from the Kotlin classes, template regions are documented.
- After a disconnect the MCP server kept a token cached for up to 30 s and returned the 401 inside the tool result, the client did not sign in again.
- The anonymous IP rate limit used Traefik's address, so all anonymous users shared one bucket. Requests go through Cloudflare (DNS records are `proxied`), the Hetzner load balancer (proxy protocol) and Traefik: api-central now uses Spring Boot's standard forwarded-header support with `CF-Connecting-IP`, and the ingress accepts only Cloudflare (infra#25).
- Settings responses exposed the Mongo `id` and `java_locale`.
- Standardized: the MCP server is served with Hono (CORS and request id middleware), logs with pino and caches introspections with lru-cache, instead of hand-rolled HTTP, logging and cache code.
- From a code review: any `dryRun` value other than `false` is refused on endpoints without dry run (`dryRun=1` ran the real change), more non-public ranges blocked in the CIMD fetch, idempotency lock 10 minutes.

## Launch plan

Anthropic and OpenAI review the connector by using it, so it must run in production before the submissions: deploy, test it ourselves, publish to the MCP Registry, submit, keep it stable during review, then link and announce once listed.

A Discord bot is allowed in both directories. What matters is that the server calls your own API, not someone else's: Anthropic "Your server must call your own first-party APIs … The MCP server domain should match your service", OpenAI 3.5.b refuses "unofficial connectors to third-party services, including pass-through intermediary software layers". Astro passes: the MCP server only calls api-central (`astro-bot.space`), the tools change Astro's configuration, Discord is only the login. Present it as "Astro" everywhere (name, description, icon), never as a "Discord connector" and without Discord's logo (Anthropic 1.F, OpenAI 1.1.b).

Sources: [Anthropic review criteria](https://claude.com/docs/connectors/building/review-criteria), [Anthropic Software Directory Policy](https://support.claude.com/en/articles/13145358-anthropic-software-directory-policy), [Anthropic publish](https://claude.com/docs/directory/publish.md), [OpenAI app submission guidelines](https://developers.openai.com/apps-sdk/app-submission-guidelines), [OpenAI submission](https://developers.openai.com/apps-sdk/deploy/submission).

Owner: **[claude]** can be done from this session (code, PRs, `gh`, `curl`, checks), **[you]** needs an account, a console or a decision. A step is done when its **Done when** holds, do not start the next stage before.

### Stage A: finish the code (before merging anything)

- [x] A1. `GET /.well-known/openai-apps-challenge` on the MCP server: returns `OPENAI_APPS_CHALLENGE` as text, 404 when empty, tested in `server.test.ts`. The env var is in infra#25 (`envs/astro/env.yml`, empty), so the token can be set during the OpenAI submission without a release.
- [x] A2. Tools checked against the directory rules: the 24 tools all declare `readOnlyHint`, `destructiveHint` and `openWorldHint`, read and write tools are separate, no catch-all tool, nothing presents it as a "Discord connector".
- [x] A3. PR descriptions updated (#68 challenge endpoint and Infisical paths, infra#25 env var and TXT record, astro-bot.space#53 retitled for the AI agents guide and consent page).
- [x] A4. License of `bot-astro/astro-mcp`: MIT. Website wording in astro-bot.space#53 confirmed, translations already in all locales.

### Stage B: accounts and secrets (in parallel with A)

- [x] B1. Infisical `prod`: api-central `CA__PUBLIC_URL` and `CA__MCP_RESOURCE_URL` were already set; `/mcp-server` created with `SENTRY_DSN` of the new Sentry project `bot-astro/mcp-server`.
- [x] B2. MCP Registry key (commands checked against the registry docs, the key is hex as `mcp-publisher login dns --private-key` expects). Private key: Semaphore secret `mcp-registry` (`MCP_REGISTRY_KEY`) and Infisical prod `/ci/MCP_REGISTRY_KEY`, not in `/mcp-server` since that folder is synced to the pods. The TXT record is `cloudflare_dns_record.mcp_registry` in infra#25, created by the `terraform apply` of C3 (check: `dig TXT astro-bot.space +short`). To rotate: new key, update the record, both secrets.
- [x] B3. Deploy key with write access on `bot-astro/astro-mcp`, private key in Semaphore secret `astro-mcp-deploy-key` (`/home/semaphore/.ssh/astro_mcp_deploy_key`) and Infisical prod `/ci/ASTRO_MCP_DEPLOY_KEY`.
- [x] B4. Accounts: paid Claude plan, Discord Developer Policy, OpenAI organization verified as an individual ([organization settings](https://platform.openai.com/settings/organization/general)).
- [x] B5. Reviewer test account: a dedicated Discord account (no 2FA, Gmail address since Discord refused the custom domain, credentials in Infisical prod `/ci`) in the test server `1576734108988608512`, which has Astro and premium. **[claude]** fills it with sample generators, templates and an interface once the MCP server is live (E2). Discord can ask to verify a login from a new location: the verification email goes to that Gmail, be ready to approve it during review.

### Stage C: deploy backend and infrastructure

C1. [x] Merge bot-astro/astro#68. **[claude]** watches CI: api-central builds, `ghcr.io/bot-astro/mcp-server:<sha>`, `:<version>`, `:latest` are pushed.

C2. [x] GHCR: not needed, the `docker-registry` pull secret could already pull `mcp-server`.

C3. [x] Merge bot-astro/infra#25, then `terraform apply` in `terraform/cloudflare` (`mcp` record and the registry TXT record). ArgoCD creates `mcp-server-astro` on `latest`; it stays unready until api-central serves the new metadata, that is expected. The Cloudflare-only api-central ingress goes live here, before api-central trusts `CF-Connecting-IP`.
**[claude]** checks: `dig mcp.astro-bot.space`, `dig TXT astro-bot.space`, the existing site and API still answer through Cloudflare.

C4. [x] Promote **Deploy api-central to production**.
**[claude]** checks: `curl https://api.astro-bot.space/.well-known/oauth-authorization-server` returns the metadata, the dashboard login still works, no new errors in Sentry.

C5. [x] Promote **Deploy mcp-server to production** (pins the image sha in `infra`).
**[claude]** checks: `curl -i https://mcp.astro-bot.space/mcp` returns 401 with `WWW-Authenticate`, `/.well-known/oauth-protected-resource` is correct, `/.well-known/openai-apps-challenge` returns 404 (token not set yet), both pods ready.

Done when: all checks pass. Rollback at any point: revert the image tag in `infra`, api-central first is always safe.

### Stage D: website

D1. [x] Merge and deploy astro-bot.space#53: the consent page (`/authorize`), Connected apps, privacy and terms, AI agents guide.
**[claude]** checks: `/authorize`, `/guides/ai-agents`, the privacy and terms sections are live.

### Stage E: test in production, unannounced

The URL works but is not listed anywhere.

E1. Claude Code client (its CIMD client id and loopback redirect) passed on 2026-11-30: Discord login, consent with write and with read only (7 read tools listed, write tools absent), every tool family (reads, create, update with `dryRun` then real, delete, error log, invite link, 403 on a guild not managed). **[you]** Add `https://mcp.astro-bot.space/mcp` in Claude (custom connector, the browser extension cannot open Claude's settings), ChatGPT (developer mode, not logged in in the test browser), Cursor and VS Code. For each: Discord login, consent write and read only, a read, a write with `dryRun`, a real write, a delete.

E2. [x] Test server "Astro Bot MCP Test" filled through the MCP server: generator `➕ Join to create` (`{nickname}'s channel`, limit 5), interface in #general, template `Gaming squad`. It has no voice category or extra roles, the review test cases are written for what it has.

E3. [x] Refresh rotates the refresh token, reusing an old one returns `invalid_grant` and revokes the grant (access and newest refresh token dead), disconnecting from Connected apps cuts the token (HTTP 401 with `WWW-Authenticate` once the 30 s introspection cache of each pod expires). **[you]** the guide's Cursor and VS Code install buttons.

E4. **[claude]** Fix what agents get wrong (descriptions in the api-central annotations, `just mcp-generate`, normal PR, deploy api-central then mcp-server). Bump `version` in `package.json`, `server.json`, `plugin/.claude-plugin/plugin.json`, `marketplace.json` and `openai/plugin.json` for every release after the first (CI fails when they differ). Repeat E1 to E4 until the scenarios pass.

E5. [x] mcp-server pods use about 60 MiB of the 192 MiB limit and under 5m CPU at rest, no change for now; check again once there is real traffic. No new Sentry issues after the deploy.

E6. Submission material, drafted: `docs/mcp-listing.md` (Anthropic listing, example prompts, reviewer instructions) and `services/mcp-server/openai/plugin.json` (OpenAI listing, 5 positive and 3 negative test cases, release notes), icon `openai/assets/logo.png`. **[you]** review the texts, record the demo video (OpenAI) and add its URL to `openai/plugin.json`, store the reviewer credentials in Infisical prod `/ci`.

Done when: all clients pass, the material is approved.

### Stage F: publish and submit

F1. [x] Promote **Publish MCP** (from `master`): `server.json` to the MCP Registry, plugin synced to `bot-astro/astro-mcp` with tag `v<version>`.
**[claude]** checks: `https://registry.modelcontextprotocol.io/v0.1/servers/space.astro-bot%2Fastro/versions/<version>`, the repo has the plugin, the tag and the license, `/plugin marketplace add bot-astro/astro-mcp` works in Claude Code.

F2. **[claude]** Right before submitting: the reviewer account logs in, the test server has premium and sample data, every example prompt works.

F3. **[you]** Submit to the **Anthropic Connectors Directory** (claude.ai/directory/manage) with the material from E6.

F4. **[you]** Submit to the **OpenAI app directory** at [platform.openai.com/plugins](https://platform.openai.com/plugins) ("Upload new or existing plugin", "With MCP"). OpenAI now calls apps "plugins" and takes a plugin ZIP with an `mcp.json`; OAuth client settings come from it. Upload `services/mcp-server/build/astro-openai.zip` from `just mcp-openai-zip` (`openai/` + the shared skills, `mcp.json` with `client.mode: "cimd"`). Checked against the docs: ChatGPT supports CIMD with public clients, and since api-central returns `iss` in authorization responses (RFC 9207) ChatGPT uses its stable redirect `https://chatgpt.com/connector_platform_oauth_redirect`. Claude also picks CIMD from our metadata, callback `https://claude.ai/api/mcp/auth_callback`. Neither needs a client id, secret or DCR. The form also asks for website, support, privacy and terms URLs, a square icon (48 px or more), reviewer credentials, 5 positive and 3 negative test cases, a video URL and release notes. When the form gives the challenge token: set `OPENAI_APPS_CHALLENGE` in the infra manifest, **[claude]** opens the infra PR and checks `curl https://mcp.astro-bot.space/.well-known/openai-apps-challenge` returns it, then you continue the form.

### Stage G: during review

Reviewers test the production server, so until both are decided:

- No breaking tool change (removed or renamed tool, new required argument), PATCH and MINOR releases only.
- Do not touch the reviewer account, its test server or its premium.
- **[claude]** once a week, or on request: Sentry for mcp-server errors, the reviewer flow still works.
- **[you]** Answer reviewer questions. A rejection becomes a fix PR (E4), then resubmit.

### Stage H: listed

H1. **[claude]** Set `CLAUDE_DIRECTORY_URL` and `CHATGPT_DIRECTORY_URL` on the website (each as soon as its listing is live), PR; **[you]** merge and deploy.

H2. **[claude]** Draft the announcement and changelog entry; **[you]** post them in the support server.

H3. **[claude]** Sentry alerts on 5xx of the MCP server and on introspection failures (Sentry MCP), **[you]** approve.

### Rollback

Revert the image tag in `infra` (mcp-server or api-central). The MCP server keeps working with a newer api-central, never deploy the MCP server ahead of it. During review, a broken release is rolled back first and fixed after.

## Decisions

| | Decision |
|---|---|
| D1 Tool generation | `openapi.json` and `src/tools` are committed, CI regenerates them and fails on a diff. Tool descriptions are prompts, changes are reviewed in the PR. |
| D2 Spec export | `springdoc-openapi-gradle-plugin` (`generateOpenApiDocs`) boots api-central in CI with Mongo and Redis as Semaphore services. |
| D3 Hosting | Own Deployment in the `astro` namespace of the cluster, at `mcp.<domain>`. |
| D4 Image | Plain Dockerfile, `docker buildx` push to GHCR from a new Semaphore block. |
| D5 Plugin and skills | Separate public repo `bot-astro/astro-mcp` (plugin marketplace + skills), synced by CI from `services/mcp-server/plugin`. |
| D6 Publishing | Official connector directories (Anthropic, OpenAI), official MCP Registry, "Add to ..." install links on the website. |
| D7 Testing | No staging. Production deploy first without announcing it, manual test with real clients, then publish. |

## Architecture

```
api-central (Kotlin) --springdoc--> openapi.json --forge--> services/mcp-server/src/tools (committed)
                                                                    |
                         mcp-server (Node, stateless, 2 replicas) <-+
                              |  introspection + tool calls, in cluster (http://api-central.astro.svc)
                              v
                         api-central -- Mongo / Redis / Discord

Claude, ChatGPT, Cursor, VS Code, Claude Code --HTTPS + OAuth (api-central is the AS)--> https://mcp.<domain>/mcp
```

- api-central is the only source of truth: endpoints, OAuth, scopes, permissions.
- The MCP server has no state and no secrets of its own, it can be scaled and rolled back freely.
- Deploy order: api-central before the MCP server. The tools are generated from the committed `openapi.json`, so a newer api-central never breaks an older MCP server.

## Phase 0: code needed before deploying

api-central:

- [x] Rate limit by user for Bearer requests. `IpRateLimitFilter` uses `remoteAddr`, so every MCP user would share the MCP pod's IP and one bucket. Enable `UserIdRateLimitFilter` for authenticated requests (it is commented out in `SecurityConfig`) and keep the IP limit for anonymous ones.
- [x] Grant management: `GET /v2/auth/grants` (connected apps of the user) and `DELETE /v2/auth/grants/{id}`, plus RFC 7009 `POST /oauth/revoke`. Directories expect users to be able to disconnect an app.
- [x] Revoke the tokens of a reused authorization code.

MCP server:

- [x] `GET /healthz` (liveness) and readiness that checks api-central's metadata was loaded.
- [x] Retry loading the authorization server metadata at startup instead of crashing when api-central is not up yet.
- [x] Graceful shutdown on `SIGTERM` (stop accepting, finish in-flight requests).
- [x] Forward `X-Request-Id` to api-central and log it.
- [x] Sentry (`@sentry/node`) and OTLP metrics: tool calls by tool and status, latency, introspection failures.
- [x] Short cache (30 s) of introspection results by token hash, to halve the calls to api-central.
- [x] `Dockerfile`: multi-stage, `node:24-alpine`, `npm ci --omit=dev`, `tsc`, runs as non-root, copies `plugin/skills`.
- [x] `plugin/.mcp.json` with the production URL.
- [x] `server.json` for the MCP Registry, remote only (no `packages`):
  ```json
  {
    "$schema": "https://static.modelcontextprotocol.io/schemas/2025-12-11/server.schema.json",
    "name": "space.astro-bot/astro",
    "title": "Astro",
    "description": "Configure the Astro Discord bot: temporary voice channels, voice roles, interfaces, templates",
    "repository": { "url": "https://github.com/bot-astro/astro-mcp", "source": "github" },
    "version": "1.0.0",
    "remotes": [{ "type": "streamable-http", "url": "https://mcp.<domain>/mcp" }]
  }
  ```
  `description` is at most 100 characters. OAuth is not declared in `server.json` (the registry has no field for it), clients discover it from the protected resource metadata. `name` follows the namespace (see Phase 5), `space.astro-bot` is the reverse DNS of `astro-bot.space` as the docs' pattern implies, check it with `mcp-publisher validate`.

Website (`astro-bot.space` repo):

- [x] Privacy policy and terms sections about AI clients: what data the connector reads and changes, retention of tokens (1 h access, 30 days refresh), how to disconnect.
- [x] "Connected apps" page in the dashboard on top of the grant endpoints.
- [x] Consent page (`/authorize`) in the website style, on top of `/v2/auth/mcp-requests/{id}`, replacing the HTML page served by api-central.

## Phase 1: generation pipeline

- [x] api-central: add `springdoc-openapi-gradle-plugin`, `generateOpenApiDocs` writes `services/mcp-server/openapi.json`. Spring profile `openapi` that disables Discord, Chargebee and BigQuery startup calls.
- [x] `justfile`: `mcp-generate` = `generateOpenApiDocs` + `npm run generate` + format.
- [x] Semaphore drift check, on every branch when `services/api-central/`, `shared/` or `services/mcp-server/` change: start Mongo and Redis with `sem-service`, run `just mcp-generate`, `git diff --exit-code services/mcp-server`. A failure means "run `just mcp-generate` and commit".
- [x] `npm test` fails if the generated set does not have the 24 tools.

## Phase 2: infrastructure (`infra` repo)

- [x] `mcp-server` Deployment in `astro`: 2 replicas, `cpu: 50m`, `memory: 192Mi` request and limit, `NODE_OPTIONS=--max-old-space-size=128`, probes on the management port, `topologySpreadConstraints` across the two cpx52 nodes. The cluster has the room (about 8 GiB of free memory requests per worker), check the real memory after launch.
- [x] Service, Ingress at `mcp.<domain>` with cert-manager, no rate limiting at the ingress (api-central does it per user).
- [x] Infisical (`prod`), synced by the operator (the other MCP server variables are inline in the manifests):
  - mcp-server (`/mcp-server`, optional): `SENTRY_DSN`
  - api-central: `CA__PUBLIC_URL`, `CA__MCP_RESOURCE_URL=https://mcp.<domain>/mcp`
- [x] Cloudflare DNS record for `mcp.<domain>`.
- [x] ArgoCD Application for the new workload.
- [ ] Optional: NetworkPolicy so only the ingress and mcp-server reach api-central's API port. Deferred.

## Phase 3: CI/CD (Semaphore)

- [x] Block "Build, test and push mcp-server", `change_in(['/services/mcp-server/', '/.semaphore/'])` on `master`: `npm ci`, `tsc --noEmit`, `npm test`, `docker buildx build --push ghcr.io/bot-astro/mcp-server:<sha>`.
- [x] `.semaphore/deploy/mcp-server` promotion that bumps the tag in `infra`, manual like the other production promotions.
- [x] Promotion "Publish MCP" (manual, after the deploy):
  - publish `server.json` to the MCP Registry: `mcp-publisher login dns --domain astro-bot.space --private-key $MCP_REGISTRY_KEY` then `mcp-publisher publish`. The Ed25519 private key is a Semaphore secret (from Infisical). A version can be published only once and never changed, so the step is skipped when the version in `server.json` is already in the registry, and CI fails if `server.json` and `package.json` versions differ
  - sync `services/mcp-server/plugin` to `bot-astro/astro-mcp` and tag it with the same version

## Phase 4: launch without announcing, manual test

The production URL works but is not listed anywhere yet.

- [ ] Deploy api-central (OAuth changes) then the MCP server.
- [ ] Add it as a custom connector in Claude, ChatGPT (developer mode), Claude Code, Cursor and VS Code. For each: Discord login, consent with write and with read only, tools list, a read, a write with `dryRun`, a real write, a delete with confirmation.
- [ ] Refresh after an hour, reuse of a refresh token revokes the grant, dashboard logout keeps the MCP connection, revoking from "Connected apps" cuts it.
- [ ] Run the scenarios the skills cover ("create a generator in category X", "why are channels not created") and fix tool descriptions and skills where the agent fails. Each fix is a normal PR (descriptions live in the api-central annotations, regenerate).
- [ ] Check memory and CPU of the pods, adjust the requests.

## Phase 5: publish

- [x] **MCP Registry** (published 2026-11-30, 1.0.0 active): domain namespace `space.astro-bot/*` proved with DNS. Generate an Ed25519 key pair, add the `v=MCPv1; k=ed25519; p=<public key>` TXT record at the apex of `astro-bot.space` in Cloudflare (not under a subdomain), store the private key in Infisical. Then run the "Publish MCP" promotion. Why not `io.github.bot-astro`: GitHub OIDC login only works from GitHub Actions (we use Semaphore), and the interactive `login github` cannot publish to an org namespace yet. A domain namespace also shows users the server is really ours, the registry does not check who owns the remote URL.
- [ ] **Anthropic Connectors Directory** and **OpenAI app directory**: see "Launch plan", stages E and F.
- [x] **Website** (`astro-bot.space`): an "AI agents" guide (`/guides/ai-agents`) with the URL, the prompt to paste in coding agents (they add the MCP server themselves), the Claude and ChatGPT connector steps, the Claude Code plugin and the Discord login. Add the Claude and ChatGPT directory links once listed.
- [ ] Announce in the support server and the changelog.

## Phase 6: operate

- Grafana dashboard: tool calls by tool and status, latency, error codes (`PREMIUM_REQUIRED`, 4xx, 5xx), active grants.
- Sentry alerts on 5xx of the MCP server and on introspection failures.
- Optional: tool call events in BigQuery to see which tools agents use.
- Rollback: revert the tag in `infra`, like the other services.

## Versioning

- MCP server version = `MAJOR.MINOR.PATCH` in `package.json`, used by `McpServer`, `server.json` and the plugin tag. Registry versions are immutable: a fix to the listing alone (description, title) needs a new version too.
- A removed or renamed tool, or a tool argument that becomes required, is a breaking change for agents of users. Deprecate it in the tool description for one release, then bump MAJOR.
- New tools or optional arguments bump MINOR, description fixes PATCH.

## Order of work

1. Phase 0 api-central (rate limit, grants, tests), Phase 0 MCP server, Phase 1, in parallel.
2. Phase 2 and 3.
3. Phase 4, fixes, Phase 4 again until the scenarios pass.
4. Phase 5, then the website guide last so it never links to something not yet listed.
