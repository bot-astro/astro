package space.astro.bot.sharding

import io.github.oshai.kotlinlogging.KotlinLogging
import net.dv8tion.jda.api.sharding.ShardManager
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.TimeUnit

private val log = KotlinLogging.logger { }

/**
 * Shuts the shards down before the datastores close, otherwise the events received in the meantime are handled
 * against closed Redis and Mongo connections.
 * Redis stops with the Lettuce connection factory lifecycle (phase 0) and Mongo when the beans are destroyed,
 * which happens after every lifecycle stopped.
 *
 * The shards are logged in when the application is ready, [start] only marks the lifecycle as running
 */
@Component
class ShardManagerLifecycle(
    private val shardManager: ShardManager,
) : SmartLifecycle {
    private companion object {
        // stops after the web server (SmartLifecycle.DEFAULT_PHASE - 2048), its requests can still use the shards
        const val PHASE = SmartLifecycle.DEFAULT_PHASE - 4096
        val SHUTDOWN_TIMEOUT: Duration = Duration.ofSeconds(10)
    }

    @Volatile
    private var running = false

    override fun start() {
        running = true
    }

    override fun stop() {
        shardManager.shutdown()

        val deadline = System.currentTimeMillis() + SHUTDOWN_TIMEOUT.toMillis()
        val notShutDown =
            shardManager.shards.count { shard ->
                // a timeout of 0 would wait forever
                !shard.awaitShutdown((deadline - System.currentTimeMillis()).coerceAtLeast(1), TimeUnit.MILLISECONDS)
            }

        if (notShutDown > 0) {
            log.warn { "$notShutDown shards did not shut down within $SHUTDOWN_TIMEOUT" }
        }

        running = false
    }

    override fun isRunning() = running

    override fun getPhase() = PHASE
}
