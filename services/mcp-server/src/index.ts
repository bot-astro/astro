import { createHash, randomUUID } from 'node:crypto';
import { serve } from '@hono/node-server';
import {
  bearerAuthChallengeResponse,
  createMcpHandler,
  getOAuthProtectedResourceMetadataUrl,
  McpServer,
  OAuthError,
  OAuthErrorCode,
  type OAuthMetadata,
  oauthMetadataResponse,
  verifyBearerToken,
} from '@modelcontextprotocol/server';
import { Hono } from 'hono';
import { contextStorage } from 'hono/context-storage';
import { cors } from 'hono/cors';
import { requestId, type RequestIdVariables } from 'hono/request-id';
import { LRUCache } from 'lru-cache';
import { registerTools, tools as generatedTools } from './tools/index.js';
import { instructions, registerSkills } from './skills.js';
import { currentRequestId, flushTelemetry, introspectionFailures, logger, reportError, toolCalls, toolDuration, version } from './observability.js';

const port = Number(process.env.MCP_PORT ?? 9002);
const managementPort = Number(process.env.MCP_MANAGEMENT_PORT ?? 9102);
const apiUrl = (process.env.API_CENTRAL_URL ?? 'http://localhost:9001').replace(/\/+$/, '');
// the OAuth issuer, api-central CA__PUBLIC_URL
const issuer = new URL(process.env.API_CENTRAL_PUBLIC_URL ?? apiUrl);
const resource = new URL(process.env.MCP_PUBLIC_URL ?? `http://localhost:${port}/mcp`);
const resourcePath = resource.pathname.replace(/\/+$/, '') || '/';
const metadataUrl = getOAuthProtectedResourceMetadataUrl(resource);

let metadataOptions: Parameters<typeof oauthMetadataResponse>[1] | undefined;
let shuttingDown = false;

// a hung api-central must fail the request instead of piling up open requests here
const authTimeoutMs = 5_000;
const toolTimeoutMs = 30_000;

// api-central can start after this server, so keep trying instead of crashing: readiness stays down meanwhile
async function loadMetadata(): Promise<void> {
  for (let attempt = 1; !shuttingDown; attempt++) {
    try {
      const response = await fetch(`${apiUrl}/.well-known/oauth-authorization-server`, { signal: AbortSignal.timeout(authTimeoutMs) });
      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      metadataOptions = { ...metadataBase, oauthMetadata: (await response.json()) as OAuthMetadata };
      logger.info({ issuer: issuer.origin }, 'Authorization server metadata loaded');
      return;
    } catch (error) {
      const delay = Math.min(1000 * 2 ** (attempt - 1), 30_000);
      logger.warn({ attempt, delayMs: delay, error: String(error) }, 'Loading the authorization server metadata failed, retrying');
      await new Promise((resolve) => setTimeout(resolve, delay));
    }
  }
}

const metadataBase = {
  resourceServerUrl: resource,
  authorizationServerUrls: [issuer],
  scopesSupported: ['guilds:read', 'guilds:write'],
  resourceName: 'Astro',
  dangerouslyAllowInsecureIssuerUrl: issuer.protocol === 'http:',
};

const trimSlash = (value: string) => value.replace(/\/+$/, '');

interface Introspection {
  active: boolean;
  scope?: string;
  client_id?: string;
  aud?: string;
  exp?: number;
}

// every MCP request is checked, a short cache halves the calls to api-central; a revoked token works at most this long
const introspectionTtlMs = 30_000;
const introspectionCache = new LRUCache<string, Introspection>({ max: 10_000, ttl: introspectionTtlMs });

// api-central could not answer, which says nothing about the token: a 401 would make the client throw it away and sign in again
const introspectionUnavailable = () => new OAuthError(OAuthErrorCode.ServerError, 'The authorization server is unavailable');

async function introspect(token: string): Promise<Introspection> {
  const key = createHash('sha256').update(token).digest('hex');
  const cached = introspectionCache.get(key);
  if (cached) {
    return cached;
  }
  let info: Introspection;
  try {
    const response = await fetch(`${apiUrl}/oauth/introspect`, {
      method: 'POST',
      headers: { 'content-type': 'application/x-www-form-urlencoded', 'x-request-id': currentRequestId() ?? randomUUID() },
      body: new URLSearchParams({ token }),
      signal: AbortSignal.timeout(authTimeoutMs),
    });
    if (!response.ok) {
      introspectionFailures.add(1, { reason: `http_${response.status}` });
      logger.error({ status: response.status }, 'Token introspection failed');
      throw introspectionUnavailable();
    }
    info = (await response.json()) as Introspection;
  } catch (error) {
    if (error instanceof OAuthError) {
      throw error;
    }
    introspectionFailures.add(1, { reason: 'unreachable' });
    logger.error({ error: String(error) }, 'Token introspection failed');
    throw introspectionUnavailable();
  }
  const ttl = Math.min(introspectionTtlMs, info.exp ? info.exp * 1000 - Date.now() : Infinity);
  // a ttl of 0 would mean no expiry in lru-cache
  if (info.active && ttl > 0) {
    introspectionCache.set(key, info, { ttl });
  }
  return info;
}

// api-central owns the tokens (opaque, hashed in Redis), so the check is asking it with token introspection (RFC 7662)
const bearerAuth = {
  resourceMetadataUrl: metadataUrl,
  requiredScopes: ['guilds:read'],
  verifier: {
    async verifyAccessToken(token: string) {
      const info = await introspect(token);
      // a token issued for another resource must not work here, even if api-central would accept it
      if (!info.active || trimSlash(info.aud ?? '') !== trimSlash(resource.href)) {
        if (info.active) {
          introspectionFailures.add(1, { reason: 'audience' });
        }
        throw new OAuthError(OAuthErrorCode.InvalidToken, 'Invalid or expired token');
      }
      return {
        token,
        clientId: info.client_id ?? 'mcp',
        scopes: (info.scope ?? '').split(' ').filter(Boolean),
        expiresAt: info.exp,
        resource,
      };
    },
  },
};
// clients request the scope of the 401 challenge, so it names write too while a read only token is still accepted
const challengeScopes = { resourceMetadataUrl: metadataUrl, requiredScopes: metadataBase.scopesSupported };

// browser based clients call the MCP endpoint and its metadata from any origin, the token is in a header and not a cookie
const corsPolicy = cors({
  origin: '*',
  allowMethods: ['GET', 'POST', 'DELETE', 'OPTIONS'],
  allowHeaders: ['authorization', 'content-type', 'mcp-protocol-version', 'mcp-session-id', 'last-event-id', 'x-request-id'],
  exposeHeaders: ['www-authenticate', 'mcp-session-id', 'x-request-id'],
  maxAge: 600,
});

// the generated schemas point body at a $ref without a type, directories require a type on every parameter
const tools = generatedTools.map((tool) => {
  const schema = tool.inputSchema as { properties?: Record<string, { $ref?: string; type?: string }>; $defs?: Record<string, { type?: string }> };
  const properties = Object.fromEntries(
    Object.entries(schema.properties ?? {}).map(([name, property]) => [
      name,
      property.$ref && !property.type ? { ...property, type: schema.$defs?.[property.$ref.split('/').pop() ?? '']?.type ?? 'object' } : property,
    ]),
  );
  return { ...tool, inputSchema: { ...tool.inputSchema, properties } };
});

const handler = createMcpHandler(
  (ctx) => {
    const server = new McpServer({ name: 'astro', version }, { instructions });
    registerSkills(server);
    const token = ctx.authInfo?.token;
    const canWrite = ctx.authInfo?.scopes.includes('guilds:write') ?? false;
    // api-central rejects the writes of a read only token, so the agent should not see the tools for them
    const available = tools.filter((tool) => canWrite || tool.annotations?.readOnlyHint === true);
    // one registration per tool so the fetch knows which tool it measures
    for (const tool of available) {
      registerTools(server, [tool], {
        baseUrl: apiUrl,
        fetch: async (input, init) => {
          const request = new Request(input, init);
          request.headers.set('authorization', `Bearer ${token}`);
          request.headers.set('x-request-id', currentRequestId() ?? randomUUID());
          const start = performance.now();
          try {
            const response = await fetch(request, { signal: AbortSignal.timeout(toolTimeoutMs) });
            if (response.status === 401 && token) {
              // the grant was revoked, so the next MCP request gets a 401 and the client signs in again
              introspectionCache.delete(createHash('sha256').update(token).digest('hex'));
            }
            const status = response.ok ? 'ok' : `${Math.floor(response.status / 100)}xx`;
            const errorCode = response.ok
              ? undefined
              : ((await response.clone().json().catch(() => undefined)) as { code?: string } | undefined)?.code;
            toolCalls.add(1, { tool: tool.name, status, ...(errorCode && { error_code: errorCode }) });
            logger[response.ok ? 'info' : 'warn']({ tool: tool.name, status: response.status, ...(errorCode && { errorCode }) }, 'Tool call');
            return response;
          } catch (error) {
            toolCalls.add(1, { tool: tool.name, status: 'error' });
            reportError(error);
            throw error;
          } finally {
            toolDuration.record((performance.now() - start) / 1000, { tool: tool.name });
          }
        },
      });
    }
    return server;
  },
  { onerror: reportError },
);

const app = new Hono<{ Variables: RequestIdVariables }>();
app.use(
  requestId({
    limitLength: 128,
    // same rules as api-central's RequestIdFilter, which would otherwise replace the forwarded id: the client's id,
    // else Cloudflare's CF-Ray (Traefik generates none), else a new one. Ids end up in logs, hence the charset check
    generator: (c) =>
      [c.req.header('x-request-id'), c.req.header('cf-ray')].find((id) => id && /^[A-Za-z0-9._-]{8,128}$/.test(id)) ?? randomUUID(),
  }),
);
app.use(contextStorage());
app.use(corsPolicy);
// OpenAI checks this token on the MCP hostname when the app is submitted to its directory
const openaiChallenge = process.env.OPENAI_APPS_CHALLENGE;
app.get('/.well-known/openai-apps-challenge', (c) => (openaiChallenge ? c.text(openaiChallenge) : c.notFound()));
app.use(async (c, next) => {
  if (!metadataOptions) {
    return c.text('Starting', 503, { 'retry-after': '5' });
  }
  return oauthMetadataResponse(c.req.raw, metadataOptions) ?? next();
});
app.all(resourcePath, async (c) => {
  let auth;
  try {
    auth = await verifyBearerToken(c.req.header('authorization')?.split(',')[0] || undefined, bearerAuth);
  } catch (error) {
    const challenge = bearerAuthChallengeResponse(error, challengeScopes);
    // the SDK answers server_error with a 500, a 503 tells the client to retry later with the same token
    return challenge.status === 500
      ? new Response(challenge.body, { status: 503, headers: { ...Object.fromEntries(challenge.headers), 'retry-after': '5' } })
      : challenge;
  }
  return handler.fetch(c.req.raw, { authInfo: auth });
});
app.notFound((c) => c.text('Not found', 404));
app.onError((error, c) => {
  reportError(error);
  return c.body(null, 500);
});

const management = new Hono();
management.get('/healthz', (c) => c.text('ok'));
management.get('/readyz', (c) => {
  const ready = metadataOptions !== undefined && !shuttingDown;
  return c.text(ready ? 'ready' : 'not ready', ready ? 200 : 503);
});

const http = serve({ fetch: app.fetch, port }, () =>
  logger.info({ version, resource: resource.href, issuer: issuer.origin, managementPort }, 'Astro MCP server started'),
);
const managementServer = serve({ fetch: management.fetch, port: managementPort });
void loadMetadata();

// k8s sends SIGTERM and kills after 30 s: stop being ready, let in-flight requests finish, then exit before that
const drainDelayMs = Number(process.env.MCP_SHUTDOWN_DRAIN_MS ?? 5000);
const shutdownTimeoutMs = 25_000;
async function shutdown(signal: string) {
  if (shuttingDown) {
    return;
  }
  shuttingDown = true;
  logger.info({ signal }, 'Shutting down');
  setTimeout(() => {
    logger.warn('In-flight requests did not finish in time, exiting');
    process.exit(1);
  }, shutdownTimeoutMs).unref();
  // the pod stays in the Service endpoints for a moment after SIGTERM, keep accepting until the ingress notices
  await new Promise((resolve) => setTimeout(resolve, drainDelayMs));
  await new Promise((resolve) => {
    http.close(resolve);
    if ('closeIdleConnections' in http) {
      http.closeIdleConnections();
    }
  });
  managementServer.close();
  await flushTelemetry();
  process.exit(0);
}
process.on('SIGTERM', () => void shutdown('SIGTERM'));
process.on('SIGINT', () => void shutdown('SIGINT'));
