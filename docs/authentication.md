# Authentication

Astro authenticates users through Discord OAuth 2.

The API keeps Discord tokens and sessions server-side, the browser receives only an HTTP-only session cookie.

## Sign in

```mermaid
sequenceDiagram
    actor User
    participant Browser
    participant API as Central API
    participant Discord

    User->>Browser: Sign in with Discord
    Browser->>API: Start authentication
    API-->>Browser: Redirect to Discord
    Browser->>Discord: Authorize Astro
    Discord-->>API: OAuth callback
    API->>Discord: Exchange code and fetch identity
    API->>API: Create authenticated session
    API-->>Browser: Set session cookie and redirect to Astro
```

The same flow can optionally include installing the Astro bot in a Discord
server.

## Authenticated requests

```mermaid
sequenceDiagram
    participant Browser
    participant API as Central API
    participant Endpoint as Protected endpoint

    Browser->>API: Request with session cookie
    API->>API: Validate session and credentials
    opt Discord token has expired
        API->>API: Refresh Discord credentials
    end
    API->>Endpoint: Continue as authenticated user
    Endpoint-->>Browser: Response
```

The current-user endpoint returns the corresponding Astro user. If that user
does not exist yet, Astro creates it on first access.

## MCP clients

AI assistants (Claude, ChatGPT, Cursor...) connect through the MCP server and
authenticate with OAuth, where the Central API is the authorization server.
The user logs in with the same Discord flow, approves the client on the
website's consent page and the client gets an opaque access token (1 hour) and
a refresh token (30 days).

```mermaid
sequenceDiagram
    actor User
    participant Client as MCP client
    participant API as Central API
    participant Website
    participant MCP as MCP server

    Client->>API: Authorize (PKCE)
    API-->>User: Discord login if there is no session
    API-->>Website: Redirect to the consent page
    User->>Website: Allow (can grant read only)
    Website->>API: Answer the request
    API-->>Client: Redirect with a code
    Client->>API: Exchange the code for tokens
    Client->>MCP: Request with Bearer token
    MCP->>API: Introspect the token
    MCP->>API: Call the API with the same token
```

The API accepts the Bearer token like the session cookie and acts with the
user's stored Discord token, so guild permissions are the same as in the
dashboard. Tokens only reach the endpoints marked `@McpTool` (the MCP tools)
and the OAuth endpoints, anything else is 403. They have scopes: `guilds:read`
for `GET` and `HEAD`, `guilds:write` for everything else, the dashboard session
has both and reaches every endpoint.

Users see and disconnect their clients from the Connected apps page of the
dashboard. [mcp-server.md](mcp-server.md#authentication) has the details.
