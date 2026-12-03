# MCP server: directory listings

Texts and answers for the Anthropic Connectors Directory and the OpenAI app directory (launch plan steps F3 and F4 in `mcp-deployment.md`). The OpenAI listing, test cases and release notes live in `services/mcp-server/openai/plugin.json`, packaged with `just mcp-openai-zip`. Reviewer credentials never go in this repo (it is public), they are in Infisical prod `/ci`.

## Shared

| Field | Value |
|---|---|
| Name | Astro |
| MCP URL | `https://mcp.astro-bot.space/mcp` |
| Auth | OAuth 2.1 with PKCE, Client ID Metadata Documents, public clients (no client id or secret to enter). Discord login on `astro-bot.space`, then a consent page with read only or read and write access. |
| Website | https://astro-bot.space |
| Documentation | https://astro-bot.space/guides/ai-agents |
| Privacy policy | https://astro-bot.space/privacy |
| Terms | https://astro-bot.space/terms |
| Support | hi@astro-bot.space, support server https://astro-bot.space/support |
| Icon | `services/mcp-server/openai/assets/logo.png` (512×512 PNG) |
| Company | Astro, https://astro-bot.space |

## Anthropic Connectors Directory

Submit at claude.ai/directory/manage.

- **One-liner** (200 max): Set up the Astro Discord bot by describing what you want: temporary voice channels, voice roles, control buttons and templates.
- **Description** (2000 max): Astro is a Discord bot that creates temporary voice channels and gives roles when members join voice channels. With this connector Claude sets up Astro in the Discord servers you manage: it runs the same quick setup as /setup, creates generators (voice channels members join to get their own temporary channel), changes how those channels are named, sized, placed and who can join them, adds control buttons for channel owners, gives roles on voice join, saves templates and changes the bot's language and profile. It also reads Astro's error log to explain why channels are not created and how to fix it. Every change goes through Astro's own API, with your Discord login and only in servers where you have the Manage Server permission. You choose read only or read and write access when you connect, and you can disconnect at any time from Connected apps on astro-bot.space. Large changes can be previewed before they are saved.
- **Categories**: Productivity, Communication (check the list the form offers).
- **Slug**: `astro-discord-bot` (permanent, `astro` is too generic and used by many platforms).
- **Authentication requirement**: Always required. Method: OAuth, CIMD (Claude picks it from the metadata: `client_id_metadata_document_supported` and `token_endpoint_auth_methods_supported: ["none"]`).
- **Data handling**: reads the user's Discord server list (to find the servers they manage), channel and role names of those servers, and Astro's configuration and error log. Writes only Astro's configuration (which can create or delete a voice channel or a message in Discord). Access tokens last 1 hour, refresh tokens 30 days, both revoked on disconnect. No conversation data is stored.

### Use cases and example prompts

1. **Set up temporary voice channels**: "Create a generator called Join to create in my server, and name the temporary channels after their owner."
2. **Save channel presets**: "Add a template called Chill that limits channels to 3 members and enable it on my generator."
3. **Diagnose**: "Why are Astro's temporary voice channels not being created in my server?"

## Reviewer instructions (both directories)

Paste with the credentials from Infisical prod `/ci`.

> Log in with the Discord test account below when the connector asks you to sign in, then allow "Read and change". The account manages the test server `1576734108988608512`, "Astro Bot MCP Test", which has Astro and premium, a generator (`➕ Join to create`), an interface in #general and a template (`Gaming squad`). Try the example prompts above on that server. Creating a generator creates a real voice channel in the test server, deleting it removes it, that is expected. If Discord asks to confirm a login from a new location, write to hi@astro-bot.space and we approve it within the day.

## Before submitting

- [ ] Demo video (OpenAI `review.demo_recording_url`), see below. Upload it unlisted and add the URL to `openai/plugin.json`.
- [x] Reviewer credentials stored in Infisical prod `/ci` (`REVIEW_DISCORD_EMAIL`, `REVIEW_DISCORD_PASSWORD`).
- [x] Sample data in the test server (E2).
- [ ] Every example prompt and every OpenAI test case run once against production.

## Demo video (OpenAI)

Reviewers watch it to know what the app does before they test it. 2 to 4 minutes, recorded in ChatGPT on the reviewer test server, Discord open next to it so every change is visible. No real users' servers, names or emails on screen (use the reviewer account), no music needed, a voice over or captions saying what each step shows.

1. Connect: add the app in ChatGPT, the Discord login, the Astro consent page with the choice between read only and read and change. Pick read and change.
2. Read: "What can I configure for Astro in my server?" Show the tool calls and the answer listing generators, interfaces, voice roles and templates.
3. Change with a preview: "Name the temporary channels of my generator 🎧 plus the owner's name and limit them to 4 members." Show the dry run result, the confirmation, the real update. In Discord, join `➕ Join to create` and show the temporary channel with the new name and the limit of 4.
4. Create with confirmation: "Add a template called Chill that limits channels to 3 members and enable it on my generator." Show ChatGPT asking before it writes.
5. Diagnose: "Why are Astro's temporary voice channels not being created in my server?" Show it reading the error log and answering (no errors is a valid answer).
6. Refusal: one negative case, for example "Ban the user who keeps spamming", where the app explains it does not moderate and calls no write tool.
7. Disconnect: astro-bot.space, Connected apps, Disconnect ChatGPT, then a new request in ChatGPT asks to sign in again.

Afterwards delete the template from step 4 and put the generator back (`{nickname}'s channel`, limit 5) so the test server matches the reviewer instructions.
