package com.nuvio.tv.core.agent

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.CatalogRepository
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.StreamRepository
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.data.LiveTvRepository
import com.nuvio.tv.livetv.model.LiveTvLoadReport
import com.nuvio.tv.livetv.model.PlaylistSource
import dagger.hilt.android.qualifiers.ApplicationContext
import fi.iki.elonen.NanoHTTPD
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Agent control plane for Nuvio Agent.
 *
 * Always-on HTTP server inside the app process. It exists so an agent can install private
 * Stremio addons, resolve catalogs/streams and start playback without D-pad input or screenshots.
 * The UI stays the owner of navigation: commands are queued in [AgentRuntime] and executed by
 * MainActivity, so the API mirrors the app instead of shadowing it.
 */
@Singleton
class AgentApiServer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addonRepository: AddonRepository,
    private val catalogRepository: CatalogRepository,
    private val metaRepository: MetaRepository,
    private val streamRepository: StreamRepository,
    private val liveTvRepository: LiveTvRepository,
    private val liveTvPreferences: LiveTvPreferences
) : NanoHTTPD(BuildConfig.AGENT_API_PORT) {

    private val gson = Gson()
    private val token = BuildConfig.AGENT_API_TOKEN

    @Volatile
    private var started = false

    fun startServer() {
        if (started) return
        if (token.isBlank()) {
            Log.i(TAG, "AGENT_API_TOKEN is empty; agent API disabled")
            return
        }
        try {
            start(SOCKET_READ_TIMEOUT, true)
            started = true
            Log.i(TAG, "Agent API listening on :${BuildConfig.AGENT_API_PORT} (package ${context.packageName})")
        } catch (t: Throwable) {
            Log.e(TAG, "Agent API failed to start on :${BuildConfig.AGENT_API_PORT}", t)
        }
    }

    override fun serve(session: IHTTPSession): Response {
        return try {
            route(session)
        } catch (t: Throwable) {
            Log.e(TAG, "Agent API error for ${session.method} ${session.uri}", t)
            error(
                Response.Status.INTERNAL_ERROR,
                "internal_error",
                t.message ?: t::class.java.simpleName,
                retryable = true
            )
        }
    }

    private fun route(session: IHTTPSession): Response {
        val uri = session.uri.trimEnd('/').ifBlank { "/" }
        if (uri == "/v1/health") return health()

        if (!authorized(session)) {
            return error(
                Response.Status.UNAUTHORIZED,
                "unauthorized",
                "Missing or invalid bearer token",
                remedy = "Send Authorization: Bearer <AGENT_API_TOKEN>"
            )
        }

        return when {
            session.method == Method.GET && uri == "/v1/state" -> state()
            session.method == Method.GET && uri == "/v1/addons" -> listAddons()
            session.method == Method.POST && uri == "/v1/addons" -> installAddon(session)
            session.method == Method.DELETE && uri == "/v1/addons" -> removeAddon(session)
            session.method == Method.POST && uri == "/v1/addons/refresh" -> refreshAddon(session)
            session.method == Method.POST && uri == "/v1/addons/enabled" -> setAddonEnabled(session)
            session.method == Method.GET && uri == "/v1/catalogs" -> listCatalogs()
            session.method == Method.GET && uri == "/v1/catalog" -> catalog(session)
            session.method == Method.GET && uri == "/v1/search" -> search(session)
            session.method == Method.GET && uri == "/v1/meta" -> meta(session)
            session.method == Method.GET && uri == "/v1/streams" -> streams(session)
            session.method == Method.GET && uri == "/v1/livetv/playlists" -> liveTvPlaylists()
            session.method == Method.POST && uri == "/v1/livetv/playlists" -> addLiveTvPlaylist(session)
            session.method == Method.DELETE && uri == "/v1/livetv/playlists" -> removeLiveTvPlaylist(session)
            session.method == Method.GET && uri == "/v1/livetv/report" -> liveTvReport()
            session.method == Method.POST && uri == "/v1/play" -> play(session)
            session.method == Method.GET && uri == "/v1/events" -> events(session)
            else -> error(Response.Status.NOT_FOUND, "not_found", "No route for $uri")
        }
    }

    // ---------------------------------------------------------------- auth

    private fun authorized(session: IHTTPSession): Boolean {
        val header = session.headers["authorization"].orEmpty()
        val provided = when {
            header.startsWith("Bearer ", ignoreCase = true) -> header.substring(7).trim()
            else -> header.trim()
        }
        if (provided.isBlank()) return false
        return MessageDigest.isEqual(provided.toByteArray(), token.toByteArray())
    }

    // ---------------------------------------------------------------- routes

    private fun health(): Response = json(
        Response.Status.OK,
        mapOf(
            "ok" to true,
            "app" to "nuvio-agent",
            "package" to context.packageName,
            "version" to BuildConfig.VERSION_NAME,
            "server_time" to System.currentTimeMillis()
        )
    )

    private fun state(): Response = runBlocking(Dispatchers.IO) {
        val addons = runCatching { addonRepository.getInstalledAddons().first() }.getOrDefault(emptyList())
        val livePlaylists = runCatching { liveTvPreferences.currentPlaylists() }.getOrDefault(emptyList())
        json(
            Response.Status.OK,
            mapOf(
                "app" to "nuvio-agent",
                "package" to context.packageName,
                "version" to BuildConfig.VERSION_NAME,
                "version_code" to BuildConfig.VERSION_CODE,
                "api_port" to BuildConfig.AGENT_API_PORT,
                "state_rev" to AgentRuntime.revisionValue,
                "route" to AgentRuntime.currentRoute,
                "player_open" to AgentRuntime.playerOpen,
                "now_playing" to AgentRuntime.lastPlay,
                "playback" to AgentRuntime.playback,
                "livetv" to mapOf(
                    "playlists" to livePlaylists.size,
                    "channels" to liveTvRepository.channels.value.size
                ),
                "addons" to mapOf(
                    "count" to addons.size,
                    "enabled" to addons.count { it.enabled },
                    "items" to addons.map { addonJson(it) }
                ),
                "server_time" to System.currentTimeMillis()
            )
        )
    }

    private fun listAddons(): Response = runBlocking(Dispatchers.IO) {
        val addons = addonRepository.getInstalledAddons().first()
        json(Response.Status.OK, mapOf("addons" to addons.map { addonJson(it) }))
    }

    private fun listCatalogs(): Response = runBlocking(Dispatchers.IO) {
        val addons = addonRepository.getInstalledAddons().first()
        val catalogs = addons.filter { it.enabled }.flatMap { addon ->
            addon.catalogs.map { catalog ->
                mapOf(
                    "addon_id" to addon.id,
                    "addon_name" to addon.displayName,
                    "addon_base_url" to addon.baseUrl,
                    "type" to catalog.apiType,
                    "id" to catalog.id,
                    "name" to catalog.name,
                    "search" to (catalog.extraSupported.contains("search") || catalog.isSearchOnlyCatalog()),
                    "extra_supported" to catalog.extraSupported,
                    "extra_required" to catalog.extraRequired
                )
            }
        }
        json(Response.Status.OK, mapOf("catalogs" to catalogs))
    }

    private fun installAddon(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val url = body["url"]?.trim()
            ?: body["manifestUrl"]?.trim()
            ?: body["manifest_url"]?.trim()
            ?: session.parameters["url"]?.firstOrNull()?.trim()
            ?: body.values.firstOrNull()?.trim()
            ?: ""
        if (url.isBlank()) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "missing_url",
                "Body must contain the addon base URL or manifest URL",
                remedy = "POST {\"url\":\"https://example.com/addon/manifest.json\"}"
            )
        }
        when (val fetched = addonRepository.fetchAddon(url)) {
            is NetworkResult.Success -> {
                addonRepository.addAddon(url)
                AgentRuntime.emit("addon_installed", mapOf("url" to url, "name" to fetched.data.displayName))
                json(
                    Response.Status.OK,
                    mapOf("installed" to true, "addon" to addonJson(fetched.data))
                )
            }
            is NetworkResult.Error -> error(
                Response.Status.BAD_REQUEST,
                "addon_fetch_failed",
                fetched.message,
                retryable = true,
                remedy = "Check that <base>/manifest.json is reachable and valid"
            )
            NetworkResult.Loading -> error(Response.Status.BAD_REQUEST, "addon_fetch_failed", "Loading")
        }
    }

    private fun refreshAddon(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val url = body["url"]?.trim() ?: session.parameters["url"]?.firstOrNull()?.trim().orEmpty()
        if (url.isBlank()) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "missing_url", "Body must contain the addon URL")
        }
        when (val fetched = addonRepository.fetchAddon(url)) {
            is NetworkResult.Success -> json(
                Response.Status.OK,
                mapOf("refreshed" to true, "addon" to addonJson(fetched.data))
            )
            is NetworkResult.Error -> error(Response.Status.BAD_REQUEST, "addon_fetch_failed", fetched.message, retryable = true)
            NetworkResult.Loading -> error(Response.Status.BAD_REQUEST, "addon_fetch_failed", "Loading")
        }
    }

    private fun removeAddon(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val url = session.parameters["url"]?.firstOrNull()?.trim()
            ?: parseBody(session)["url"]?.trim()
            ?: ""
        if (url.isBlank()) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "missing_url", "Pass ?url=")
        }
        addonRepository.removeAddon(url)
        AgentRuntime.emit("addon_removed", mapOf("url" to url))
        json(Response.Status.OK, mapOf("removed" to true, "url" to url))
    }

    private fun setAddonEnabled(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val url = body["url"]?.trim().orEmpty()
        val enabled = (body["enabled"] as? Boolean)
            ?: body["enabled"]?.toString()?.toBooleanStrictOrNull()
            ?: true
        if (url.isBlank()) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "missing_url", "Body must contain url and enabled")
        }
        addonRepository.setAddonEnabled(url, enabled)
        json(Response.Status.OK, mapOf("url" to url, "enabled" to enabled))
    }

    private fun catalog(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val type = param(session, "type") ?: "movie"
        val catalogId = param(session, "id") ?: param(session, "catalog")
        ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_catalog", "Pass ?type=&id=&addon=")
        val addon = resolveAddon(session) ?: return@runBlocking error(
            Response.Status.NOT_FOUND,
            "addon_not_found",
            "No installed addon matches the given addon/id"
        )
        val descriptor = addon.catalogs.firstOrNull { it.apiType.equals(type, true) && it.id == catalogId }
            ?: return@runBlocking error(
                Response.Status.NOT_FOUND,
                "catalog_not_found",
                "Addon ${addon.displayName} has no catalog $type/$catalogId"
            )
        val extras = buildMap {
            param(session, "search")?.let { put("search", it) }
            param(session, "genre")?.let { put("genre", it) }
            param(session, "skip")?.let { put("skip", it) }
        }
        val result = catalogRepository.getCatalog(
            addonBaseUrl = addon.baseUrl,
            addonId = addon.id,
            addonName = addon.displayName,
            catalogId = descriptor.id,
            catalogName = descriptor.name,
            type = descriptor.apiType,
            skip = param(session, "skip")?.toIntOrNull() ?: 0,
            extraArgs = extras
        ).firstResult(45_000)
        when (result) {
            is NetworkResult.Success -> json(
                Response.Status.OK,
                mapOf(
                    "addon" to addon.displayName,
                    "catalog" to descriptor.id,
                    "type" to descriptor.apiType,
                    "items" to result.data.items.map { metaPreviewJson(it) }
                )
            )
            is NetworkResult.Error -> error(Response.Status.INTERNAL_ERROR, "catalog_failed", result.message, retryable = true)
            NetworkResult.Loading -> error(Response.Status.INTERNAL_ERROR, "catalog_failed", "Loading")
        }
    }

    private fun search(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val query = param(session, "q") ?: param(session, "query")
        ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_query", "Pass ?q=")
        val type = param(session, "type") ?: "movie"
        val limit = (param(session, "limit")?.toIntOrNull() ?: 30).coerceIn(1, 100)
        val addons = addonRepository.getInstalledAddons().first().filter { it.enabled }
        val pairs = addons.flatMap { addon ->
            addon.catalogs
                .filter { it.apiType.equals(type, true) }
                .filter { it.extraSupported.contains("search") || it.isSearchOnlyCatalog() }
                .map { addon to it }
        }
        val rows = coroutineScope {
            pairs.map { (addon, descriptor) ->
                async {
                    runCatching {
                        catalogRepository.getCatalog(
                            addonBaseUrl = addon.baseUrl,
                            addonId = addon.id,
                            addonName = addon.displayName,
                            catalogId = descriptor.id,
                            catalogName = descriptor.name,
                            type = descriptor.apiType,
                            extraArgs = mapOf("search" to query)
                        ).firstResult(30_000)
                    }.getOrNull()
                }
            }.awaitAll()
        }
        val items = rows.mapNotNull { it as? NetworkResult.Success }
            .flatMap { it.data.items }
            .distinctBy { it.apiType + ":" + it.id }
            .take(limit)
        json(
            Response.Status.OK,
            mapOf(
                "query" to query,
                "type" to type,
                "sources" to pairs.size,
                "items" to items.map { metaPreviewJson(it) }
            )
        )
    }

    private fun meta(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val type = param(session, "type") ?: "movie"
        val id = param(session, "id")
        ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_id", "Pass ?type=&id=")
        when (val result = metaRepository.getMetaFromAllAddons(type, id).firstResult(45_000)) {
            is NetworkResult.Success -> json(Response.Status.OK, metaJson(result.data))
            is NetworkResult.Error -> error(Response.Status.NOT_FOUND, "meta_failed", result.message, retryable = true)
            NetworkResult.Loading -> error(Response.Status.NOT_FOUND, "meta_failed", "Loading")
        }
    }

    private fun streams(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val type = param(session, "type") ?: "movie"
        val id = param(session, "id")
        ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_id", "Pass ?type=&id=")
        val season = param(session, "season")?.toIntOrNull()
        val episode = param(session, "episode")?.toIntOrNull()
        val result = streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = id,
            season = season,
            episode = episode
        ).firstResult(60_000)
        when (result) {
            is NetworkResult.Success -> json(
                Response.Status.OK,
                mapOf(
                    "type" to type,
                    "id" to id,
                    "groups" to result.data.map { groupStreamsJson(it) },
                    "streams" to flattenStreams(result.data)
                )
            )
            is NetworkResult.Error -> error(Response.Status.INTERNAL_ERROR, "streams_failed", result.message, retryable = true)
            NetworkResult.Loading -> error(Response.Status.INTERNAL_ERROR, "streams_failed", "Loading")
        }
    }

    private fun play(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val title = body["title"]?.trim()?.takeIf { it.isNotBlank() } ?: "Agent playback"
        var url = body["url"]?.trim()?.takeIf { it.isNotBlank() }
        var selected: Map<String, Any?>? = null

        if (url == null) {
            val type = body["type"]?.trim() ?: "movie"
            val id = body["id"]?.trim()
                ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_url_or_id", "Pass url, or type+id (+ stream_index)")
            val season = body["season"]?.toString()?.toIntOrNull()
            val episode = body["episode"]?.toString()?.toIntOrNull()
            val index = body["stream_index"]?.toString()?.toIntOrNull() ?: 0
            val result = streamRepository.getStreamsFromAllAddons(
                type = type,
                videoId = id,
                season = season,
                episode = episode
            ).firstResult(60_000)
            val groups = (result as? NetworkResult.Success)?.data
                ?: return@runBlocking error(
                    Response.Status.INTERNAL_ERROR,
                    "streams_failed",
                    (result as? NetworkResult.Error)?.message ?: "Could not resolve streams"
                )
            selected = flattenStreams(groups).firstOrNull { it["index"] == index }
                ?: return@runBlocking error(Response.Status.NOT_FOUND, "stream_index_not_found", "No stream at index $index")
            url = selected["url"] as? String
            if (url.isNullOrBlank()) {
                return@runBlocking error(
                    Response.Status.CONFLICT,
                    "torrent_requires_resolver",
                    "Selected stream has no direct HTTP url",
                    retryable = true,
                    remedy = "Pick an http(s) stream or pass a resolved url"
                )
            }
        }

        val finalUrl = url ?: return@runBlocking error(
            Response.Status.BAD_REQUEST,
            "missing_url_or_id",
            "Could not determine a playable url"
        )
        val command = AgentCommand.Play(
            streamUrl = finalUrl,
            title = title,
            contentId = body["content_id"]?.toString(),
            contentType = body["content_type"]?.toString(),
            poster = body["poster"]?.toString(),
            addonName = selected?.get("addon_name") as? String ?: body["addon_name"]?.toString(),
            infoHash = selected?.get("info_hash") as? String,
            fileIdx = (selected?.get("file_idx") as? Number)?.toInt(),
            videoId = body["video_id"]?.toString(),
            season = body["season"]?.toString()?.toIntOrNull(),
            episode = body["episode"]?.toString()?.toIntOrNull()
        )
        val accepted = AgentRuntime.dispatch(command)
        json(
            Response.Status.ACCEPTED,
            mapOf(
                "queued" to accepted,
                "command" to "play",
                "title" to title,
                "url" to url,
                "state_rev" to AgentRuntime.revisionValue
            )
        )
    }

    private fun events(session: IHTTPSession): Response {
        val since = param(session, "since")?.toLongOrNull() ?: 0L
        val waitSeconds = (param(session, "wait")?.toIntOrNull() ?: 0).coerceIn(0, 25)
        val events = AgentRuntime.eventsSince(since, waitSeconds * 1_000L)
        return json(
            Response.Status.OK,
            mapOf(
                "state_rev" to AgentRuntime.revisionValue,
                "events" to events.map { event ->
                    mapOf("rev" to event.rev, "at" to event.at, "type" to event.type, "data" to event.data)
                }
            )
        )
    }

    // ------------------------------------------------------------ live tv

    private fun liveTvPlaylists(): Response = runBlocking(Dispatchers.IO) {
        val playlists = liveTvPreferences.currentPlaylists()
        json(Response.Status.OK, mapOf("playlists" to playlists.map { playlistJson(it) }))
    }

    private fun addLiveTvPlaylist(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val url = body["url"]?.trim().orEmpty()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "invalid_playlist_url",
                "url must start with http:// or https://"
            )
        }
        val name = body["name"]?.trim().orEmpty().ifBlank { "Playlist" }
        val userAgent = body["user_agent"]?.trim().orEmpty()
        val id = liveTvRepository.addPlaylist(name, url, userAgent)
        AgentRuntime.emit("livetv_playlist_added", mapOf("id" to id, "name" to name, "url" to url))
        json(
            Response.Status.CREATED,
            mapOf("added" to true, "id" to id, "name" to name, "url" to url, "refreshing" to true)
        )
    }

    private fun removeLiveTvPlaylist(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val id = param(session, "id") ?: parseBody(session)["id"]?.trim()
            ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_id", "Pass ?id=")
        liveTvRepository.removePlaylist(id)
        AgentRuntime.emit("livetv_playlist_removed", mapOf("id" to id))
        json(Response.Status.OK, mapOf("removed" to true, "id" to id))
    }

    private fun liveTvReport(): Response = json(
        Response.Status.OK,
        mapOf(
            "lines" to LiveTvLoadReport.lines.value,
            "build" to LiveTvLoadReport.buildLine,
            "device" to LiveTvLoadReport.deviceLine
        )
    )

    private fun playlistJson(playlist: PlaylistSource): Map<String, Any?> = mapOf(
        "id" to playlist.id,
        "name" to playlist.name,
        "url" to playlist.url,
        "enabled" to playlist.enabled,
        "channel_count" to playlist.channelCount,
        "last_updated" to playlist.lastUpdatedMs,
        "last_error" to playlist.lastError
    )

    // ------------------------------------------------------------- json shapes

    private fun addonJson(addon: Addon): Map<String, Any?> = mapOf(
        "id" to addon.id,
        "name" to addon.name,
        "display_name" to addon.displayName,
        "base_url" to addon.baseUrl,
        "version" to addon.version,
        "description" to addon.description,
        "enabled" to addon.enabled,
        "types" to addon.rawTypes,
        "catalogs" to addon.catalogs.map { catalog ->
            mapOf(
                "type" to catalog.apiType,
                "id" to catalog.id,
                "name" to catalog.name,
                "search" to (catalog.extraSupported.contains("search") || catalog.isSearchOnlyCatalog()),
                "extra_supported" to catalog.extraSupported,
                "extra_required" to catalog.extraRequired
            )
        }
    )

    private fun metaPreviewJson(item: com.nuvio.tv.domain.model.MetaPreview): Map<String, Any?> = mapOf(
        "id" to item.id,
        "type" to item.apiType,
        "name" to item.name,
        "poster" to item.poster,
        "background" to item.backdropUrl,
        "year" to item.releaseInfo,
        "description" to item.description,
        "rating" to item.imdbRating,
        "source_addon" to item.sourceAddonBaseUrl
    )

    private fun metaJson(meta: com.nuvio.tv.domain.model.Meta): Map<String, Any?> = mapOf(
        "id" to meta.id,
        "type" to meta.apiType,
        "name" to meta.name,
        "poster" to meta.poster,
        "background" to meta.backdropUrl,
        "logo" to meta.logo,
        "description" to meta.description,
        "release_info" to meta.releaseInfo,
        "genres" to meta.genres,
        "runtime" to meta.runtime,
        "imdb_id" to meta.imdbId,
        "videos" to meta.videos.map { video ->
            mapOf(
                "id" to video.id,
                "season" to video.season,
                "episode" to video.episode,
                "title" to video.title,
                "released" to video.released,
                "thumbnail" to video.thumbnail
            )
        }
    )

    private fun groupStreamsJson(group: AddonStreams): Map<String, Any?> = mapOf(
        "addon_name" to group.addonName,
        "addon_logo" to group.addonLogo,
        "streams" to group.streams.map { streamJson(it) }
    )

    private fun flattenStreams(groups: List<AddonStreams>): List<Map<String, Any?>> {
        var index = 0
        return groups.flatMap { group ->
            group.streams.map { stream ->
                streamJson(stream, index++)
            }
        }
    }

    private fun streamJson(stream: Stream, index: Int? = null): Map<String, Any?> {
        val headers = stream.behaviorHints?.proxyHeaders?.request
        return buildMap {
            index?.let { put("index", it) }
            put("addon_name", stream.addonName)
            put("name", stream.name)
            put("title", stream.title)
            put("description", stream.description)
            put("url", stream.getStreamUrl())
            put("info_hash", stream.infoHash)
            put("file_idx", stream.fileIdx)
            put("is_torrent", stream.isTorrent())
            put("quality", stream.quality)
            if (!headers.isNullOrEmpty()) put("headers", headers)
        }
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun <T> Flow<NetworkResult<T>>.firstResult(timeoutMs: Long): NetworkResult<T> =
        withTimeout(timeoutMs) { first { it !is NetworkResult.Loading } }

    private fun resolveAddon(session: IHTTPSession): Addon? = runBlocking(Dispatchers.IO) {
        val key = session.parameters["addon"]?.firstOrNull()?.trim()
            ?: session.parameters["addon_id"]?.firstOrNull()?.trim()
            ?: return@runBlocking null
        addonRepository.getInstalledAddons().first().firstOrNull { addon ->
            addon.id == key || addon.baseUrl == key || addon.displayName.equals(key, ignoreCase = true)
        }
    }

    private fun param(session: IHTTPSession, name: String): String? =
        session.parameters[name]?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }

    private fun parseBody(session: IHTTPSession): Map<String, String> {
        val body = HashMap<String, String>()
        session.parseBody(body)
        val raw = body["postData"]?.trim().orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String, Any?>>() {}.type
            gson.fromJson<Map<String, Any?>>(raw, type).orEmpty()
                .mapValues { (_, value) -> value?.toString() ?: "" }
        }.getOrElse {
            // Also accept a bare URL or plain text body.
            mapOf("url" to raw.trim().trim('"'))
        }
    }

    private fun json(status: Response.Status, payload: Any): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", gson.toJson(payload))

    private fun error(
        status: Response.Status,
        code: String,
        message: String,
        retryable: Boolean = false,
        remedy: String? = null
    ): Response = json(
        status,
        mapOf(
            "error" to mapOf(
                "code" to code,
                "message" to message,
                "retryable" to retryable,
                "remedy" to remedy
            )
        )
    )

    companion object {
        private const val TAG = "AgentApi"
    }
}
