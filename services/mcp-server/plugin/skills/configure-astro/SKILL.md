---
name: configure-astro
description: Set up the Astro Discord bot in a server and change its configuration through the Astro MCP tools - generators (temporary voice channels), interfaces (control buttons), voice roles, templates, the bot profile and language. Use when the user wants to set up Astro, or create, change, move or delete any of these.
---

# Configure Astro

Astro creates temporary voice channels and gives roles for voice channels. These are the things you can configure in a Discord server:

- **Generator**: a voice channel members join to get their own temporary channel. It holds the defaults of the channels it creates (name, limits, category, permissions, extras).
- **Interface**: a message with buttons so the owner of a temporary channel controls it without commands.
- **Voice role** (connection): a role Astro gives, removes or toggles when someone joins a voice channel.
- **Template**: saved channel settings members can re-apply.
- **Settings and profile**: bot language, and the nickname, bio, avatar and banner Astro shows in the server.

## What a generator can change

A generator has about 40 settings, described one by one in the `guilds_generators_update` schema. They fall into these groups:

- **Names**: name of the VCs, and the names they take when locked or hidden, with placeholders (owner, activity, VC number like `#{n}`)
- **Size and audio**: user limit and bitrate of the VCs, and the range owners can set with /limit and /bitrate
- **Placement**: category of the VCs, position next to the generator, a fallback generator for when the category is full
- **Access**: initial state (locked or hidden), the role locking applies to, a moderator role that bypasses it, where permissions are copied from
- **Owner**: permissions the owner gets, a role given to the owner while they own the VC
- **Automatic renames**: when Astro keeps a VC name up to date (state, owner or activity changes, or after the owner renamed it)
- **Private chat**: a text chat for each VC, its category, topic, slowmode, permissions, and a welcome message or interface posted in it
- **Waiting room**: a VC where members wait to be let in, its name, category, position, limit and bitrate
- **Queue mode**: fill existing VCs that have room before creating new ones

When the user asks what they can configure, list these groups with one example each and offer to go into the ones they care about. Don't list every field, and don't list only the few that come to mind first.

## Guides

The tool schemas say what each field does. The guides on the website explain how the features behave and work together, and what needs premium (Ultimate). Read the one you need when you have to explain a feature or are unsure how settings interact, not before every call. Request them with the `Accept: text/markdown` header to get markdown instead of HTML.

- https://astro-bot.space/guides/generator: name placeholders and why renames can be delayed, permission inheriting, target and moderator role, owner role, queue mode, fallback generator, waiting rooms, private chats
- https://astro-bot.space/guides/interface: interface messages, buttons, images and custom emojis
- https://astro-bot.space/guides/voice-role: voice role channels and actions
- https://astro-bot.space/guides/template: templates and which generators they apply to
- https://astro-bot.space/guides/basic: bot permissions, language, bot profile, Ultimate

## Workflow

1. Find the server with `discord_guilds_list`. It returns every server the user is in: keep those with `can_manage: true`. Never guess a guild id. A `404 BOT_NOT_IN_GUILD` from `guilds_settings_get` means Astro isn't in that server yet: call `guilds_invite_get` and give the user the returned `url` exactly as is, never write an invite link yourself. They open it, click Authorize on Discord and tell you when it's done, then retry.
2. Read `guilds_settings_get` first. It returns every generator, interface, voice role and template with their ids, the ids the other tools need. Use `discord_guilds_listChannels` and `discord_guilds_listRoles` to find channel and role ids by name, ask the user when a name matches more than one.
   - Setting Astro up in a server that has no generator yet: `guilds_setup_run` does what the `/setup` command does in one call. It creates a category with a generator and an interface channel, plus an updates channel if there is none, all with default names and settings. Use it when the user just wants Astro working. When they want their own names, category or placement, create the generator and the interface with their own tools instead, then adjust them with the update tools. Don't run it on a server that is already set up unless the user asks for another set: every call creates new channels.
3. Make the smallest change that does what was asked, with the `update` tools. They are partial updates: send only the fields that change. Nested objects are merged, lists are replaced as a whole (so send the whole list), `null` resets a field to its default (the tool schema lists the fields that have none and reject `null`). Do not send back the whole object you read.
4. For a change that is large, hard to undo or that you are unsure about, call the update tool with `query.dryRun: true` first. Nothing is saved, the result shows what the settings would be. Only Astro's checks run, Discord can still reject the real call (for example an image it can't load). Show the user the difference, then repeat the call without `dryRun` once they agree.
5. After a write, check the returned settings contain what the user asked for. Every write returns the whole guild settings, so read only the part you changed.

## Rules

- Creating or deleting touches Discord: a generator creates and deletes a real voice channel, an interface posts or deletes a real message, the setup creates a category and several channels. Say so and get a clear yes before deleting. Temporary channels a deleted generator already created stay.
- Free servers have limits on generators, interfaces, voice roles and templates, and some settings are premium only. A `403 PREMIUM_REQUIRED` is not a bug and retrying does not help: tell the user what needs premium and offer the alternative that does not.
- Give every setup, create, update or move call a new `headers["idempotency-key"]` (a UUID). If the call fails or times out, retry it with the same key and the same arguments: the change is never applied twice, and you get the first result back. Use a new key only for a different change.
- `429` means wait the `Retry-After` seconds. A `404` on a guild or channel usually means Astro is not in the server or the id is wrong.
- A read only connection does not list the tools that change things. Tell the user to connect again and allow changes.
- Never put secrets, invite links of other servers or personal data in names, bios or templates.
