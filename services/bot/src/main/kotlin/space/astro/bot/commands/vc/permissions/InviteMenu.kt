package space.astro.bot.commands.vc.permissions

import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent
import org.springframework.stereotype.Component
import space.astro.bot.components.managers.vc.VCPermissionManager
import space.astro.bot.interactions.Ack
import space.astro.bot.interactions.InteractionSettings
import space.astro.bot.interactions.context.VcContextResolverFactory
import space.astro.bot.interactions.context.VcInteractionContext
import space.astro.bot.interactions.handlers.EntitySelectHandler
import space.astro.bot.models.discord.vc.VCOperationCTX
import space.astro.bot.ui.Containers
import space.astro.bot.utils.discord.retrieveOrCreateInvite

@Component
class InviteMenu(
    contextResolverFactory: VcContextResolverFactory,
    private val vcPermissionManager: VCPermissionManager,
) : EntitySelectHandler<VcInteractionContext> {
    companion object {
        const val MENU_ID = "menu/vc/invite"
    }

    override val id = MENU_ID
    override val settings = InteractionSettings(ack = Ack.DEFER_EDIT)
    override val contextResolver =
        contextResolverFactory.create(
            ownershipRequired = true,
            origin = VCOperationCTX.VCOperationOrigin.STATE_CHANGE,
        )

    override suspend fun handle(
        event: EntitySelectInteractionEvent,
        ctx: VcInteractionContext,
    ) {
        val members = event.mentions.members.filter { !it.user.isBot }

        if (members.isEmpty()) {
            ctx.responder.error("vc.invite.no_valid_users")
            return
        }

        val vcCtx = ctx.vcOperationCTX

        val vcInvite = vcCtx.temporaryVC.retrieveOrCreateInvite(ctx.t("reason.vc.invite_created"))

        vcPermissionManager.permitMembers(vcCtx, members)
        vcCtx.queueUpdatedManagers()

        members.forEach { member ->
            member.user.openPrivateChannel().queue({ privateChannel ->
                privateChannel
                    .sendMessageComponents(
                        Containers.default(
                            ctx.t(
                                if (vcInvite != null) "vc.invite.dm" else "vc.invite.dm_no_link",
                                "inviter" to ctx.member.asMention,
                                "guild" to ctx.guild.name,
                                "invite" to vcInvite?.url,
                                "channel" to vcCtx.temporaryVC.asMention,
                            ),
                        ),
                    ).queue(null) { }
            }) { }
        }

        val invited = ctx.t("vc.invite.invited", "users" to members.joinToString(", ") { it.asMention })

        ctx.responder.reply(
            if (vcInvite != null) {
                Containers.default(invited)
            } else {
                Containers.default(invited, Containers.footer(ctx.t("vc.invite.invite_limit")))
            },
        )
    }
}
