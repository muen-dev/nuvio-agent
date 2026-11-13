package com.nuvio.tv.core.agent

import kotlinx.coroutines.flow.MutableSharedFlow

/** A command the agent API asks the UI/navigation layer to execute. */
sealed interface AgentCommand {
    data class Play(
        val streamUrl: String,
        val title: String,
        val headers: Map<String, String>? = null,
        val contentId: String? = null,
        val contentType: String? = null,
        val poster: String? = null,
        val addonName: String? = null,
        val infoHash: String? = null,
        val fileIdx: Int? = null,
        val videoId: String? = null,
        val season: Int? = null,
        val episode: Int? = null
    ) : AgentCommand
}

/**
 * Process-local state shared by the HTTP control plane and the Compose UI.
 *
 * The server runs outside the navigation graph, so it records what it asked for here and the
 * activity performs the navigation. Everything is guarded because NanoHTTPD serves on its own
 * threads while the UI lives on the main thread.
 */
object AgentRuntime {
    data class Event(
        val rev: Long,
        val at: Long,
        val type: String,
        val data: Map<String, Any?>
    )

    private const val MAX_EVENTS = 128
    private val lock = Object()
    private var revision = 0L
    private val events = ArrayDeque<Event>()

    @Volatile
    var currentRoute: String? = null
        private set

    @Volatile
    var playerOpen: Boolean = false
        private set

    @Volatile
    var lastPlay: Map<String, Any?>? = null
        private set

    /** What the player is actually doing (updated from PlayerScreen's timeline). */
    @Volatile
    var playback: Map<String, Any?>? = null
        private set

    /** Collected by MainActivity; no replay, so a command sent while the UI is gone is dropped. */
    val commands = MutableSharedFlow<AgentCommand>(extraBufferCapacity = 8, replay = 0)

    val revisionValue: Long
        get() = synchronized(lock) { revision }

    fun emit(type: String, data: Map<String, Any?>): Event = synchronized(lock) {
        revision += 1
        val event = Event(revision, System.currentTimeMillis(), type, data)
        events.addLast(event)
        while (events.size > MAX_EVENTS) events.removeFirst()
        lock.notifyAll()
        event
    }

    fun eventsSince(since: Long, waitMillis: Long): List<Event> {
        val deadline = System.currentTimeMillis() + waitMillis.coerceIn(0L, 30_000L)
        synchronized(lock) {
            while (revision <= since) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                try {
                    lock.wait(remaining)
                } catch (_: InterruptedException) {
                    break
                }
            }
            return events.filter { it.rev > since }
        }
    }

    fun recordRoute(route: String?) {
        if (route == currentRoute) return
        currentRoute = route
        emit("route", mapOf("route" to route))
    }

    fun recordPlayerOpen(open: Boolean) {
        if (open == playerOpen) return
        playerOpen = open
        emit("player", mapOf("open" to open))
    }

    private var lastPlaybackAt = 0L

    fun recordPlayback(
        videoId: String?,
        title: String?,
        positionMs: Long,
        durationMs: Long,
        bufferedMs: Long,
        isLive: Boolean
    ) {
        // The player emits several updates per second; /v1/state only needs one.
        val now = System.currentTimeMillis()
        if (now - lastPlaybackAt < 1_000L) return
        lastPlaybackAt = now
        playback = mapOf(
            "video_id" to videoId,
            "title" to title,
            "position_ms" to positionMs,
            "duration_ms" to durationMs,
            "buffered_ms" to bufferedMs,
            "is_live" to isLive,
            "at" to System.currentTimeMillis()
        )
    }

    fun clearPlayback() {
        playback = null
    }

    fun dispatch(command: AgentCommand): Boolean {
        if (command is AgentCommand.Play) {
            lastPlay = mapOf(
                "title" to command.title,
                "url" to command.streamUrl,
                "addon" to command.addonName,
                "content_id" to command.contentId,
                "content_type" to command.contentType,
                "requested_at" to System.currentTimeMillis()
            )
        }
        val accepted = commands.tryEmit(command)
        emit(
            "command",
            mapOf(
                "kind" to command::class.simpleName,
                "accepted" to accepted,
                "title" to (command as? AgentCommand.Play)?.title
            )
        )
        return accepted
    }
}
