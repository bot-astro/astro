package space.astro.bot.interactions

/**
 * Result of an interaction run, used as the `outcome` tag of the `astro.interactions` metric
 */
enum class InteractionOutcome {
    OK,
    OUTSIDE_GUILD,
    USER_ERROR,
    CONFIG_ERROR,
    NO_PERMISSION,
    FAILED,

    /** Discord no longer accepted a response, the interaction expired before being acknowledged */
    EXPIRED,
    ;

    val tag = name.lowercase()
}
