package id.dudi.liveaudio.commands

enum class LiveRole { HOST, MODERATOR, DFAN, VIEWER }
enum class LiveCommand { PLAY, PAUSE, NEXT, PREVIOUS, STOP, PLAYLIST }

data class IncomingCommand(
    val userId: String,
    val role: LiveRole,
    val text: String,
    val atMs: Long
)

data class AcceptedCommand(
    val command: LiveCommand,
    val role: LiveRole,
    val userId: String,
    val atMs: Long
)

/**
 * Authorization and queue policy for commands received from a future/connected
 * LIVE comment adapter. This class does not connect to TikTok or read comments.
 */
data class CommandPolicy(
    val permissions: Map<LiveCommand, Set<LiveRole>> = mapOf(
        LiveCommand.PLAY to LiveRole.entries.toSet(),
        LiveCommand.NEXT to LiveRole.entries.toSet(),
        LiveCommand.PAUSE to setOf(LiveRole.HOST, LiveRole.MODERATOR),
        LiveCommand.PREVIOUS to setOf(LiveRole.HOST, LiveRole.MODERATOR),
        LiveCommand.STOP to setOf(LiveRole.HOST),
        LiveCommand.PLAYLIST to setOf(LiveRole.HOST, LiveRole.MODERATOR)
    ),
    val userCooldownMs: Long = 3_000,
    val globalCooldownMs: Long = 700,
    val maxQueue: Int = 32
) {
    init {
        require(userCooldownMs >= 0) { "userCooldownMs must not be negative" }
        require(globalCooldownMs >= 0) { "globalCooldownMs must not be negative" }
        require(maxQueue > 0) { "maxQueue must be greater than zero" }
    }
}

class CommandGate(private val policy: CommandPolicy = CommandPolicy()) {
    private val queue = ArrayDeque<AcceptedCommand>()
    private val userTimes = mutableMapOf<String, Long>()
    private var globalAt: Long? = null

    @Synchronized
    fun accept(input: IncomingCommand): Boolean {
        val command = parse(input.text) ?: return false
        if (input.userId.isBlank()) return false
        if (input.role !in policy.permissions[command].orEmpty()) return false

        val previousUserTime = userTimes[input.userId]
        if (previousUserTime != null &&
            input.atMs - previousUserTime < policy.userCooldownMs
        ) return false

        val previousGlobalTime = globalAt
        if (previousGlobalTime != null &&
            input.atMs - previousGlobalTime < policy.globalCooldownMs
        ) return false

        if (command == LiveCommand.STOP && input.role == LiveRole.HOST) {
            queue.clear()
        }

        if (queue.size >= policy.maxQueue) queue.removeFirst()

        val accepted = AcceptedCommand(command, input.role, input.userId, input.atMs)
        if (input.role == LiveRole.HOST) queue.addFirst(accepted) else queue.addLast(accepted)

        userTimes[input.userId] = input.atMs
        globalAt = input.atMs
        return true
    }

    @Synchronized
    fun poll(): AcceptedCommand? = if (queue.isEmpty()) null else queue.removeFirst()

    @Synchronized
    fun queuedCount(): Int = queue.size

    private fun parse(text: String): LiveCommand? = when (text.trim().lowercase()) {
        "!play" -> LiveCommand.PLAY
        "!pause" -> LiveCommand.PAUSE
        "!next" -> LiveCommand.NEXT
        "!prev" -> LiveCommand.PREVIOUS
        "!stop" -> LiveCommand.STOP
        "!playlist" -> LiveCommand.PLAYLIST
        else -> null
    }
}
