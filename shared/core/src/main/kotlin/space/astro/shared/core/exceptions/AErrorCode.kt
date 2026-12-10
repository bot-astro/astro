package space.astro.shared.core.exceptions

enum class AErrorCode(
    val description: String,
) {
    UNKNOWN("unexpected server failure."),
    INVALID_REQUEST("malformed or invalid input."),
    UNAUTHENTICATED("no valid session."),
    UNAUTHORIZED("the user is not allowed to do this."),
    NOT_FOUND("the target does not exist."),
    PREMIUM_REQUIRED("the guild needs premium for this."),
    TOO_MANY_REQUESTS("rate limited, see the Retry-After header."),
    SERVICE_UNAVAILABLE("temporarily unavailable, see the Retry-After header."),
    INSUFFICIENT_SCOPE("the access token lacks the guilds:read or guilds:write scope."),
    IDEMPOTENCY_IN_PROGRESS("a request with the same Idempotency-Key is still running."),
    IDEMPOTENCY_KEY_REUSED("the Idempotency-Key was used for a different request."),

    TRANSLATION("unexpected server failure."),
    BOT_NOT_IN_GUILD("Astro is not a member of the guild, the user has to invite it first."),
}
