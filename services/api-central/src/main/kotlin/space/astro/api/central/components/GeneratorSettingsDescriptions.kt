package space.astro.api.central.components

/**
 * Descriptions of the generator settings properties, by schema name and snake_case property name.
 * They live here and not as `@Schema` annotations because the models are in shared/core, which has no swagger dependency.
 * The MCP tools are generated from them, so agents know what each setting does without guessing from its name.
 */
internal val GENERATOR_SETTINGS_DESCRIPTIONS: Map<String, Map<String, String>> =
    mapOf(
        "GeneratorSettings" to
            mapOf(
                "id" to "Id of the generator voice channel. Members who join it get a new temporary VC, created as a copy of it.",
                "fallback_id" to
                    "Id of another generator, in a different category, where members are moved when the `category` of this one is " +
                    "full (50 channels). Null for none. Premium.",
                "queue_mode" to
                    "When true, members who join are moved into an existing temporary VC of this generator that has room and that " +
                    "they can join, a new VC is created only when none has room.",
                "default_name" to
                    "Name of the temporary VCs (2 to 500 characters, cut to 100). Placeholders, case insensitive: owner `{nickname}` " +
                    "`{username}` `{mention}` `{id}`; VC `{vc_bitrate}` (kbps) `{vc_userlimit}` `{vc_users}`, and `{vc_name}` " +
                    "`{vc_id}` `{vc_mention}` only on renames; premium: activity of the owner `{activity_name}` `{activity_emoji}` " +
                    "`{activity_type}` `{activity_link}` `{activity_start_time}` `{activity_end_time}`, and the number of the VC " +
                    "`{n}` `{nato}` (Alpha, Bravo...) `{roman}`, which also keep the VCs sorted by number.",
                "default_locked_name" to
                    "Name the VC takes when it is locked, same placeholders as `default_name`. Null to keep the name when locking.",
                "default_hidden_name" to
                    "Name the VC takes when it is hidden, same placeholders as `default_name`. Null to keep the name when hiding.",
                "default_status" to "Not used by the bot at the moment, setting it has no effect.",
                "user_limit" to "User limit of the temporary VCs, 0 to 99. Null or 0 for no limit.",
                "bitrate" to "Bitrate of the temporary VCs in bps, capped to what the guild allows. Null or 0 for 64000.",
                "category" to "Id of the category where temporary VCs are created. Null for the category of the generator.",
                "permissions_inherited" to
                    "Where the permission overrides of the temporary VCs come from: GENERATOR copies those of the generator " +
                    "channel, CATEGORY syncs with the category, NONE starts without overrides.",
                "permissions_target_role" to
                    "Id of the role that locking and hiding apply to (they deny it connect or view). Null for @everyone.",
                "permissions_immune_role" to
                    "Id of a moderator role: it can always see, join and speak in the temporary VCs and their private chats, and " +
                    "owners can't ban or kick its members. Null for none.",
                "owner_permissions" to "Deprecated, computed from `owner_permission_ids`, don't set it.",
                "owner_permission_ids" to
                    "Discord permissions the owner gets on their temporary VC, as JDA Permission names like `VOICE_MOVE_OTHERS` or " +
                    "`MANAGE_CHANNEL`. Invalid names are dropped. Empty for the default: VOICE_MOVE_OTHERS, VOICE_CONNECT, " +
                    "VIEW_CHANNEL.",
                "owner_role" to
                    "Id of a role given to the owner of a temporary VC while they own it, it moves to the new owner when the " +
                    "ownership changes. Null for none. Premium.",
                "initial_state" to
                    "State of new temporary VCs, applied to `permissions_target_role`: UNLOCKED, LOCKED (can't join), HIDDEN " +
                    "(can't see) or UNHIDDEN. LOCKED and HIDDEN use `default_locked_name` or `default_hidden_name`.",
                "initial_position" to
                    "Where new temporary VCs are placed: BEFORE (above the generator), AFTER (below it) or BOTTOM (end of the " +
                    "category). Ignored when `category` is not the category of the generator.",
                "rename_conditions" to
                    "When Astro renames a temporary VC automatically to keep its name up to date. Renames are limited by Discord " +
                    "to 2 every 10 minutes per channel.",
                "commands_settings" to "Limits of what owners can set with the /limit and /bitrate commands.",
                "auto_chat" to
                    "When true, every temporary VC gets its own private text chat, visible only to the members in the VC. Owners " +
                    "can still create one with /chat when false. Premium.",
                "auto_waiting" to
                    "When true, every temporary VC gets a waiting room VC, where members wait to be moved in by the owner. Owners " +
                    "can still create one with /waiting-room create when false. Premium.",
                "chat_category" to "Id of the category of the private chats. Null for no category.",
                "chat_topic" to "Topic of the private chats, plain text without placeholders. Null for none.",
                "chat_nsfw" to "Marks the private chats as age restricted.",
                "chat_slowmode" to "Slowmode of the private chats in seconds. Null or 0 for none.",
                "chat_permissions_inherited" to
                    "Where the permissions of the private chats come from: GENERATOR copies those of the generator channel, " +
                    "CATEGORY syncs with `chat_category`, NONE hides it from @everyone. Members in the VC can always see it.",
                "default_chat_name" to
                    "Name of the private chats (2 to 500 characters), same placeholders as `default_name` except `{n}` `{nato}` " +
                    "`{roman}`.",
                "default_chat_text" to
                    "Message Astro sends when a temporary VC is created, in its private chat or else in the text chat of the VC. " +
                    "Same placeholders as `default_chat_name`. Ignored when `chat_interface` is set. Null for none. Premium.",
                "default_chat_text_embed" to "When true, `default_chat_text` is sent in a styled box instead of as plain text.",
                "chat_interface" to
                    "Index in the guild `interfaces` of an interface Astro posts when a temporary VC is created, in its private " +
                    "chat or else in the text chat of the VC, instead of `default_chat_text`. Null for none. Premium.",
                "waiting_category" to "Id of the category of the waiting rooms. Null for no category.",
                "waiting_permissions_inherited" to
                    "Where the permissions of the waiting rooms come from: GENERATOR copies those of the generator channel, " +
                    "CATEGORY syncs with `waiting_category`, NONE has no overrides so everyone can join.",
                "default_waiting_name" to
                    "Name of the waiting rooms (2 to 500 characters), same placeholders as `default_name`.",
                "waiting_bitrate" to "Bitrate of the waiting rooms in bps. Null or 0 for 64000.",
                "waiting_position" to
                    "Where waiting rooms are placed: BEFORE (above their VC), AFTER (below it) or BOTTOM (end of the category).",
                "waiting_user_limit" to "User limit of the waiting rooms, 0 to 99. Null or 0 for no limit.",
            ),
        "CommandsSettings" to
            mapOf(
                "max_user_limit" to "Highest user limit owners can set, 0 to 99. Null for 99.",
                "min_user_limit" to "Lowest user limit owners can set, 0 to 99. Null for 0.",
                "max_bitrate" to "Highest bitrate owners can set in bps, 8000 to 384000. Null for the guild maximum.",
                "min_bitrate" to "Lowest bitrate owners can set in bps, 8000 to 384000. Null for 8000.",
            ),
        "RenameConditions" to
            mapOf(
                "state_change" to
                    "Rename on lock, hide, unlock and unhide (with `default_locked_name` or `default_hidden_name`), and on claim " +
                    "and transfer.",
                "owner_change" to "Rename the VC, its chat and waiting room when the owner changes.",
                "renamed" to "When false, a VC its owner renamed is not renamed automatically again until the owner changes.",
                "activity_change" to "Rename when the activity of the owner changes, for the `{activity_*}` placeholders. Premium.",
            ),
    )
