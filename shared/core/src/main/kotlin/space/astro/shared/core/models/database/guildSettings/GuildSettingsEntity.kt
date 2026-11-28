package space.astro.shared.core.models.database.guildSettings

import com.fasterxml.jackson.annotation.JsonIgnore
import org.bson.types.ObjectId
import org.springframework.data.annotation.Id
import org.springframework.data.mongodb.core.index.Indexed
import org.springframework.data.mongodb.core.mapping.Document
import java.util.*

@Document(collection = "guilds")
data class GuildSettingsEntity(
    // the Mongo id means nothing to API clients, guildID identifies the settings
    @Id
    @get:JsonIgnore
    val id: ObjectId = ObjectId.get(),
    // named like the index that already exists in production (Spring would otherwise name it `guildID` and conflict)
    @Indexed(name = "guildID_1")
    val guildID: String,
    var nickname: String? = null,
    var bio: String? = null,
    var avatarUrl: String? = null,
    var bannerUrl: String? = null,
    /**
     * Language + region
     */
    var locale: String = "en-US",
    var allowMissingAdminPerm: Boolean = false,
    var upgradedByUserID: String? = null,
    val entitlements: MutableList<GuildEntitlementData> = mutableListOf(),
    val templates: MutableList<TemplateData> = mutableListOf(),
    val connections: MutableList<ConnectionData> = mutableListOf(),
    val generators: MutableList<GeneratorSettings> = mutableListOf(),
    var interfaces: MutableList<InterfaceData> = mutableListOf(),
    /**
     * Not serialized because of the webhook token, the dashboard gets [updatesChannelId] instead
     */
    @get:JsonIgnore
    var updatesChannel: UpdatesChannelData? = null,
) {
    @get:JsonIgnore
    val javaLocale: Locale = Locale.forLanguageTag(locale)

    val updatesChannelId: String?
        get() = updatesChannel?.channelId
}
