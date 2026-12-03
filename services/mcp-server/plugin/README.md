# Astro for AI agents

Connect an AI assistant to [Astro](https://astro-bot.space), the Discord bot for temporary voice channels and voice roles, and let it read and change Astro's configuration in the servers you manage: generators, interfaces, voice roles, templates, the bot profile and language.

This repository is a [Claude Code](https://claude.com/claude-code) plugin marketplace with one plugin, `astro-discord-bot`, which contains:

- the Astro MCP server (remote, `https://mcp.astro-bot.space/mcp`)
- skills that teach the agent the workflows: [`configure-astro`](skills/configure-astro/SKILL.md) and [`diagnose-astro`](skills/diagnose-astro/SKILL.md)

You sign in with Discord the first time a tool is used. Read only access is enough to inspect a server, write access lets the agent change it. You can disconnect an app at any time from the Astro dashboard.

## Claude Code

```
/plugin marketplace add bot-astro/astro-mcp
/plugin install astro-discord-bot@astro-mcp
```

## Other clients

Add a remote MCP server (Streamable HTTP) with this URL, OAuth is discovered automatically:

```
https://mcp.astro-bot.space/mcp
```

The server also serves the skills as MCP resources and prompts. Agents that support [Agent Skills](https://agentskills.io) can use the `skills/` folder directly.

## Data

The plugin runs no code on your machine, it only points your client at the remote server `https://mcp.astro-bot.space/mcp`, which calls Astro's own API (`astro-bot.space`). What it sends and stores:

- Your Discord login, used only to know which servers you can manage. Tools only work in servers where you have the Manage Server permission.
- Reads: your Discord server list, the channel and role names of a server, Astro's configuration for it and its error log.
- Writes (only with write access): Astro's configuration, which can create or delete a voice channel or an interface message in Discord.
- Access tokens last 1 hour and refresh tokens 30 days, both are revoked when you disconnect. Conversations with your assistant are not stored.

[Privacy policy](https://astro-bot.space/privacy) · [Terms](https://astro-bot.space/terms) · [Support](https://astro-bot.space/support)

## Contributing

This repository is synced automatically from [bot-astro/astro](https://github.com/bot-astro/astro) (`services/mcp-server/plugin`), changes made here are overwritten. Open issues and pull requests there.
