package space.astro.bot.utils.discord

import dev.minn.jda.ktx.coroutines.await
import net.dv8tion.jda.api.entities.Invite
import net.dv8tion.jda.api.entities.channel.attribute.IInviteContainer
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import net.dv8tion.jda.api.requests.RestAction

/**
 * Awaits a channel deletion, a channel that is already deleted counts as a success
 */
suspend fun RestAction<*>.awaitChannelDeletion() {
    try {
        await()
    } catch (e: ErrorResponseException) {
        if (e.errorResponse != ErrorResponse.UNKNOWN_CHANNEL) {
            throw e
        }
    }
}

/**
 * Whether the request failed because of Discord (5xx response) or of the connection to it (e.g. a timeout),
 * [ErrorResponseException.isServerError] can't be used for this because JDA also maps unknown error codes to it
 */
val ErrorResponseException.isServerOrNetworkError: Boolean
    get() = response.code >= 500 || response.isError

/**
 * Retrieves an invite of the channel or creates one if it has none
 *
 * @return null if the guild reached the maximum number of invites allowed by Discord
 */
suspend fun IInviteContainer.retrieveOrCreateInvite(reason: String): Invite? =
    retrieveInvites().await().firstOrNull()
        ?: try {
            createInvite().reason(reason).await()
        } catch (e: ErrorResponseException) {
            if (e.errorResponse != ErrorResponse.MAX_INVITES) {
                throw e
            }

            null
        }
