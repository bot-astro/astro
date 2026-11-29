package space.astro.api.central.components

/**
 * Descriptions of the generator settings properties, by schema name and snake_case property name.
 * They live here and not as `@Schema` annotations because the models are in shared/core, which has no swagger dependency.
 * The MCP tools are generated from them, so agents know what each setting is for without guessing from its name.
 */
internal val GENERATOR_SETTINGS_DESCRIPTIONS: Map<String, Map<String, String>> =
    mapOf(
        "GeneratorSettings" to
            mapOf(
                "id" to "Id of the generator voice channel. Members who join it get their own temporary VC.",
                "fallback_id" to
                    "Id of another generator, in a different category, where members are sent when `category` is full. Only used " +
                    "when `category` is set. Premium.",
                "queue_mode" to
                    "When true, members who join are put into an existing temporary VC of this generator with free room, if " +
                    "there is one.",
                "default_name" to
                    "Name of the temporary VCs. Supports placeholders: owner (`{nickname}`, `{username}`), VC (`{vc_users}`, " +
                    "`{vc_userlimit}`, `{vc_bitrate}`), and with premium the owner's activity (`{activity_name}`...) and the VC " +
                    "number (`{n}`, `{nato}`, `{roman}`). Placeholders are filled in when the name is set, they don't update live.",
                "default_locked_name" to "Name the VC takes when it is locked, same placeholders as `default_name`. Null keeps the name.",
                "default_hidden_name" to "Name the VC takes when it is hidden, same placeholders as `default_name`. Null keeps the name.",
                "default_status" to
                    "Voice channel status set on the temporary VCs when they are created, with the owner, activity and VC " +
                    "placeholders of `default_name`. Null for none.",
                "user_limit" to "User limit of the temporary VCs, 0 to 99. Null or 0 for no limit.",
                "bitrate" to "Bitrate of the temporary VCs in bps. Null for the Discord default.",
                "category" to "Id of the category where temporary VCs are created. Null for the category of the generator.",
                "permissions_inherited" to
                    "Where the temporary VCs get their permissions from: GENERATOR (copied from the generator channel), " +
                    "CATEGORY (synced with `category`, or copied from the generator when it is null) or NONE (no overrides).",
                "permissions_target_role" to "Id of the role that locking and hiding a VC apply to. Null for @everyone.",
                "permissions_immune_role" to
                    "Id of a moderator role that can always see and join the temporary VCs, can't be banned from them and can " +
                    "claim them. Null for none.",
                "owner_permissions" to "Deprecated, computed from `owner_permission_ids`, don't set it.",
                "owner_permission_ids" to
                    "Discord permissions the owner gets on their temporary VC, as permission names like `VOICE_MOVE_OTHERS`. " +
                    "Empty for the default ones.",
                "owner_role" to "Id of a role given to the owner of a temporary VC for as long as they own it. Premium.",
                "initial_state" to
                    "State of new temporary VCs: UNLOCKED, LOCKED (others can't join), HIDDEN (others can't see it) or UNHIDDEN.",
                "initial_position" to
                    "Where new temporary VCs are placed: BEFORE or AFTER the generator, or BOTTOM of the category. BEFORE and " +
                    "AFTER only apply when `category` is set to the category of the generator.",
                "rename_conditions" to "When Astro renames temporary VCs automatically to keep their name up to date.",
                "commands_settings" to "Limits on what owners can set with the /limit and /bitrate commands.",
                "auto_chat" to
                    "When true, every temporary VC gets a private text chat for the members in it. Without it, owners can still " +
                    "create one with /chat. Premium.",
                "auto_waiting" to
                    "When true, every temporary VC gets a waiting room, a VC where members wait for the owner to let them in. " +
                    "Without it, owners can still create one with /waiting-room. Premium.",
                "chat_category" to "Id of the category of the private chats. Null for no category.",
                "chat_topic" to "Topic of the private chats. Null for none.",
                "chat_nsfw" to "Marks the private chats as age restricted.",
                "chat_slowmode" to "Slowmode of the private chats in seconds. Null or 0 for none.",
                "chat_permissions_inherited" to
                    "Where the private chats get their permissions from: GENERATOR, CATEGORY (their category) or NONE (hidden " +
                    "from everyone). Members in the VC can always see the chat. CATEGORY needs `chat_category`.",
                "default_chat_name" to
                    "Name of the private chats, with the owner, activity and VC placeholders of `default_name`, plus `{vc_name}`.",
                "default_chat_text" to
                    "Message Astro sends when a temporary VC is created, in its private chat or else in the VC text chat. Supports " +
                    "the owner, activity and VC placeholders of `default_name`. Null for none. Premium.",
                "default_chat_text_embed" to "When true, `default_chat_text` is sent in a styled box instead of as plain text.",
                "chat_interface" to
                    "Index in the guild `interfaces` of an interface to post when a temporary VC is created, sent instead of " +
                    "`default_chat_text`. Null for none. Premium.",
                "waiting_category" to "Id of the category of the waiting rooms. Null for no category.",
                "waiting_permissions_inherited" to
                    "Where the waiting rooms get their permissions from: GENERATOR, CATEGORY (their category) or NONE (anyone can " +
                    "join). CATEGORY needs `waiting_category`.",
                "default_waiting_name" to
                    "Name of the waiting rooms, same placeholders as `default_name` plus `{vc_name}`. The VC number placeholders " +
                    "only work when `default_name` uses them too.",
                "waiting_bitrate" to "Bitrate of the waiting rooms in bps. Null for the Discord default.",
                "waiting_position" to "Where waiting rooms are placed: BEFORE or AFTER their VC, or BOTTOM of the category.",
                "waiting_user_limit" to "User limit of the waiting rooms, 0 to 99. Null or 0 for no limit.",
            ),
        "CommandsSettings" to
            mapOf(
                "max_user_limit" to "Highest user limit owners can set. Null for no restriction.",
                "min_user_limit" to "Lowest user limit owners can set. Null for no restriction.",
                "max_bitrate" to "Highest bitrate owners can set, in bps. Null for no restriction.",
                "min_bitrate" to "Lowest bitrate owners can set, in bps. Null for no restriction.",
            ),
        "RenameConditions" to
            mapOf(
                "state_change" to "Rename when the VC is locked, hidden, unlocked or unhidden, and on /transfer and /claim.",
                "owner_change" to "Rename when the owner leaves and the VC passes to someone else.",
                "renamed" to "Keep renaming a VC automatically after its owner renamed it by hand.",
                "activity_change" to "Rename when the activity of the owner changes, for the activity placeholders. Premium.",
            ),
    )
