package com.nuvio.tv.core.agent

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbKey
import com.nuvio.tv.core.tmdb.TmdbKeyManager
import com.nuvio.tv.core.tmdb.TmdbKeyResult
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.CatalogRepository
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.StreamRepository
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.data.LiveTvRepository
import com.nuvio.tv.livetv.model.ChannelNameEditor
import com.nuvio.tv.livetv.model.LiveTvLoadReport
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.model.PlaylistSource
import dagger.hilt.android.qualifiers.ApplicationContext
import fi.iki.elonen.NanoHTTPD
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

enum class AgentApiStatus { OFF, LISTENING, FAILED }

/**
 * Agent control plane for Nuvio Agent.
 *
 * HTTP server inside the app process, running only while the owner has it turned on in Settings
 * (see [AgentAccess]). It exists so an agent can install private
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
    private val liveTvPreferences: LiveTvPreferences,
    private val access: AgentAccess,
    private val tmdbKeys: TmdbKeyManager,
    private val tmdbSettings: TmdbSettingsDataStore
) : NanoHTTPD(BuildConfig.AGENT_API_PORT) {

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _status = MutableStateFlow(AgentApiStatus.OFF)
    val status: StateFlow<AgentApiStatus> = _status.asStateFlow()

    @Volatile
    private var started = false

    /** Follows the owner's switch in Settings from now on. Called once when the app starts. */
    fun startServer() {
        if (started) return
        started = true
        scope.launch {
            access.state.map { it.enabled }.distinctUntilChanged().collect { on -> if (on) listen() else close() }
        }
    }

    private fun close() {
        if (_status.value == AgentApiStatus.OFF) return
        stop()
        _status.value = AgentApiStatus.OFF
        Log.i(TAG, "Agent API off")
    }

    private fun listen() {
        try {
            start(SOCKET_READ_TIMEOUT, true)
            _status.value = AgentApiStatus.LISTENING
            Log.i(TAG, "Agent API listening on :${BuildConfig.AGENT_API_PORT} (package ${context.packageName})")
        } catch (t: Throwable) {
            Log.e(TAG, "Agent API failed to start on :${BuildConfig.AGENT_API_PORT}", t)
            _status.value = AgentApiStatus.FAILED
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
        if (uri == "/pair" && session.method == Method.GET) return pairPage()

        if (!authorized(session)) {
            return error(
                Response.Status.UNAUTHORIZED,
                "unauthorized",
                "Missing or invalid bearer token",
                remedy = "Send Authorization: Bearer <key>. The key is on the TV under Settings > Integrations > Agent API"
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
            session.method == Method.GET && uri == "/v1/livetv/epgs" -> liveTvEpgs()
            session.method == Method.POST && uri == "/v1/livetv/epgs" -> addLiveTvEpg(session)
            session.method == Method.DELETE && uri == "/v1/livetv/epgs" -> removeLiveTvEpg(session)
            session.method == Method.GET && uri == "/v1/livetv/settings" -> liveTvSettingsJson()
            session.method == Method.POST && uri == "/v1/livetv/settings" -> setLiveTvSettings(session)
            session.method == Method.GET && uri == "/v1/livetv/report" -> liveTvReport()
            session.method == Method.GET && uri == "/v1/livetv/name-editor" -> liveTvNameEditor()
            session.method == Method.POST && uri == "/v1/livetv/name-editor" -> setLiveTvNameEditor(session)
            session.method == Method.GET && uri == "/v1/tmdb" -> tmdbStatus()
            session.method == Method.POST && uri == "/v1/tmdb" -> setTmdbKey(session)
            session.method == Method.DELETE && uri == "/v1/tmdb" -> removeTmdbKey()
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
        return access.accepts(provided)
    }

    // ---------------------------------------------------------------- routes
    //
    // Live TV channel-name cleanup (the prefix/suffix terms that hide "US |", "UK |", "HD" and
    // so on). Auth is the usual bearer token; errors are the usual JSON error object.
    //   GET  /v1/livetv/name-editor
    //        -> {"name_removals","terms","clean_group_names","default","is_default","cleared"}
    //   POST /v1/livetv/name-editor
    //        {"name_removals":"US, UK, HD"}  or  {"prefixes":["US","UK"],"suffixes":["HD"]},
    //        optionally "clean_group_names": true. An empty list turns cleaning off on purpose
    //        and stays off (blank is not replaced by the default list). Replies with the new
    //        settings in the same shape as the GET.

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

    private fun pairPage(): Response =
        newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", AgentPairPage.HTML).apply {
            addHeader("Content-Security-Policy", AgentPairPage.CSP)
            addHeader("Cache-Control", "no-store")
            addHeader("Referrer-Policy", "no-referrer")
        }

    // The key itself is never sent back: only whether there is one and where it came from.
    private fun tmdbStatus(): Response = json(
        Response.Status.OK,
        mapOf(
            "configured" to TmdbKey.current.isNotBlank(),
            "source" to when {
                TmdbKey.added.value.isNotBlank() -> "tv"
                TmdbKey.isBuiltIn -> "build"
                else -> "none"
            },
            "enabled" to tmdbSettings.settings.value.enabled
        )
    )

    private fun setTmdbKey(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val key = parseBody(session)["key"]?.trim().orEmpty()
        if (key.isBlank()) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "missing_key", "Enter a TMDB API key", remedy = "POST {\"key\":\"<TMDB API key>\"}")
        }
        when (tmdbKeys.save(key)) {
            TmdbKeyResult.SAVED -> json(Response.Status.OK, mapOf("saved" to true))
            TmdbKeyResult.REJECTED -> error(Response.Status.BAD_REQUEST, "invalid_tmdb_key", context.getString(R.string.tmdb_key_rejected))
            TmdbKeyResult.READ_TOKEN -> error(Response.Status.BAD_REQUEST, "tmdb_read_token", context.getString(R.string.tmdb_key_read_token))
            TmdbKeyResult.UNREACHABLE -> error(Response.Status.INTERNAL_ERROR, "tmdb_unreachable", context.getString(R.string.tmdb_key_unreachable), retryable = true)
        }
    }

    private fun removeTmdbKey(): Response {
        tmdbKeys.remove()
        return json(Response.Status.OK, mapOf("removed" to true))
    }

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
        val name = body["name"]?.trim().orEmpty()
        // One endpoint, three source kinds; "m3u" stays the default so old callers are unaffected.
        val type = body["type"]?.trim()?.lowercase().orEmpty().ifBlank { "m3u" }
        val importVod = when (body["import_vod"]?.trim()?.lowercase()) {
            null, "", "true", "1", "yes" -> true
            else -> false
        }
        val importLive = when (body["import_live"]?.trim()?.lowercase()) {
            null, "", "true", "1", "yes" -> true
            else -> false
        }
        when (type) {
            "xtream" -> {
                val server = (body["server"] ?: body["url"]).orEmpty().trim()
                val user = body["username"].orEmpty().trim()
                val pass = body["password"].orEmpty().trim()
                if (server.isBlank() || user.isBlank() || pass.isBlank()) {
                    return@runBlocking error(
                        Response.Status.BAD_REQUEST,
                        "invalid_xtream_login",
                        "type=xtream needs server, username and password (a pasted get_m3u_plus link also works as server)"
                    )
                }
                val id = liveTvRepository.addXtream(name, server, user, pass, importVod, importLive)
                AgentRuntime.emit("livetv_playlist_added", mapOf("id" to id, "name" to name.ifBlank { "Xtream" }, "type" to "xtream"))
                return@runBlocking json(
                    Response.Status.CREATED,
                    mapOf("added" to true, "id" to id, "name" to name.ifBlank { "Xtream" }, "type" to "xtream", "refreshing" to true)
                )
            }
            "stalker" -> {
                val portal = (body["portal"] ?: body["portal_url"] ?: body["url"]).orEmpty().trim()
                val mac = body["mac"].orEmpty().trim()
                if (portal.isBlank() || mac.isBlank()) {
                    return@runBlocking error(
                        Response.Status.BAD_REQUEST,
                        "invalid_stalker_portal",
                        "type=stalker needs portal and mac"
                    )
                }
                val config = com.nuvio.stalker.StalkerConfig(
                    portalUrl = portal,
                    mac = mac,
                    username = body["username"].orEmpty().trim(),
                    password = body["password"].orEmpty().trim(),
                    serialNumber = body["serial"].orEmpty().trim(),
                    deviceId = body["device_id"].orEmpty().trim()
                )
                val id = liveTvRepository.addStalker(name, config, importVod, importLive)
                AgentRuntime.emit("livetv_playlist_added", mapOf("id" to id, "name" to name.ifBlank { "Stalker" }, "type" to "stalker"))
                return@runBlocking json(
                    Response.Status.CREATED,
                    mapOf("added" to true, "id" to id, "name" to name.ifBlank { "Stalker" }, "type" to "stalker", "refreshing" to true)
                )
            }
            "m3u" -> Unit
            else -> return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "unknown_playlist_type",
                "type must be m3u, xtream or stalker"
            )
        }
        val url = body["url"]?.trim().orEmpty()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "invalid_playlist_url",
                "url must start with http:// or https://"
            )
        }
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

    // EPG guides follow the same shape as playlists: list, add (name + url), remove (id).
    private fun liveTvEpgs(): Response = runBlocking(Dispatchers.IO) {
        val epgs = liveTvPreferences.currentEpgSources()
        json(Response.Status.OK, mapOf("epgs" to epgs.map { e ->
            mapOf(
                "id" to e.id,
                "name" to e.name,
                "url" to e.url,
                "enabled" to e.enabled,
                "program_count" to e.programCount,
                "last_updated" to e.lastUpdatedMs,
                "last_error" to e.lastError
            )
        }))
    }

    private fun addLiveTvEpg(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = parseBody(session)
        val url = body["url"]?.trim().orEmpty()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "invalid_epg_url",
                "url must start with http:// or https://"
            )
        }
        val name = body["name"]?.trim().orEmpty().ifBlank { "EPG" }
        val id = liveTvRepository.addEpg(name, url)
        AgentRuntime.emit("livetv_epg_added", mapOf("id" to id, "name" to name, "url" to url))
        json(
            Response.Status.CREATED,
            mapOf("added" to true, "id" to id, "name" to name, "url" to url, "refreshing" to true)
        )
    }

    private fun removeLiveTvEpg(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val id = param(session, "id") ?: parseBody(session)["id"]?.trim()
            ?: return@runBlocking error(Response.Status.BAD_REQUEST, "missing_id", "Pass ?id=")
        liveTvRepository.removeEpg(id)
        AgentRuntime.emit("livetv_epg_removed", mapOf("id" to id))
        json(Response.Status.OK, mapOf("removed" to true, "id" to id))
    }

    /** The guide-window knobs an agent needs to script (a 7-day source with a 3-day window
     *  silently loses days). Only the listed keys are writable; unknown ones are refused. */
    private fun liveTvSettingsJson(): Response = runBlocking(Dispatchers.IO) {
        val s = liveTvPreferences.currentSettings()
        json(
            Response.Status.OK,
            mapOf(
                "epg_future_days" to s.epgFutureDays,
                "epg_past_hours" to s.epgPastHours,
                "epg_refresh_hours" to s.epgRefreshHours,
                "playlist_refresh_hours" to s.playlistRefreshHours
            )
        )
    }

    private fun setLiveTvSettings(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        // parseBody stringifies JSON numbers through Gson ("7.0"), which toIntOrNull rejects;
        // this endpoint takes plain integers, so read the raw object instead.
        val json = jsonObjectBody(session)
        fun intOf(key: String) = json?.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.toIntOrNull()
        val future = intOf("epg_future_days")
        val past = intOf("epg_past_hours")
        val epgRefresh = intOf("epg_refresh_hours")
        val plRefresh = intOf("playlist_refresh_hours")
        if (future == null && past == null && epgRefresh == null && plRefresh == null) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "nothing_to_change",
                "body needs any of epg_future_days (1,2,3,5,7,10,14), epg_past_hours (6,12,24,48,72,168), epg_refresh_hours / playlist_refresh_hours (3,6,12,24,48,72,168)"
            )
        }
        if (future != null && future !in listOf(1, 2, 3, 5, 7, 10, 14)) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "invalid_epg_future_days", "allowed: 1,2,3,5,7,10,14")
        }
        if (past != null && past !in listOf(6, 12, 24, 48, 72, 168)) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "invalid_epg_past_hours", "allowed: 6,12,24,48,72,168")
        }
        val refreshAllowed = listOf(3, 6, 12, 24, 48, 72, 168)
        if (epgRefresh != null && epgRefresh !in refreshAllowed) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "invalid_epg_refresh_hours", "allowed: 3,6,12,24,48,72,168")
        }
        if (plRefresh != null && plRefresh !in refreshAllowed) {
            return@runBlocking error(Response.Status.BAD_REQUEST, "invalid_playlist_refresh_hours", "allowed: 3,6,12,24,48,72,168")
        }
        liveTvPreferences.updateSettings { cur ->
            cur.copy(
                epgFutureDays = future ?: cur.epgFutureDays,
                epgPastHours = past ?: cur.epgPastHours,
                epgRefreshHours = epgRefresh ?: cur.epgRefreshHours,
                playlistRefreshHours = plRefresh ?: cur.playlistRefreshHours
            )
        }
        // Rebuild the stored listings under the new window right away.
        liveTvRepository.refreshAll(force = true)
        val s = liveTvPreferences.currentSettings()
        AgentRuntime.emit(
            "livetv_settings_changed",
            mapOf("epg_future_days" to s.epgFutureDays, "epg_past_hours" to s.epgPastHours, "epg_refresh_hours" to s.epgRefreshHours)
        )
        json(
            Response.Status.OK,
            mapOf(
                "epg_future_days" to s.epgFutureDays,
                "epg_past_hours" to s.epgPastHours,
                "epg_refresh_hours" to s.epgRefreshHours,
                "playlist_refresh_hours" to s.playlistRefreshHours,
                "refreshing" to true
            )
        )
    }

    private fun liveTvReport(): Response = json(
        Response.Status.OK,
        mapOf(
            "lines" to LiveTvLoadReport.lines.value,
            "build" to LiveTvLoadReport.buildLine,
            "device" to LiveTvLoadReport.deviceLine
        )
    )

    // ------------------------------------------------- live TV name editor

    private fun liveTvNameEditor(): Response = runBlocking(Dispatchers.IO) {
        json(Response.Status.OK, nameEditorJson(liveTvPreferences.currentSettings()))
    }

    private fun setLiveTvNameEditor(session: IHTTPSession): Response = runBlocking(Dispatchers.IO) {
        val body = jsonObjectBody(session) ?: return@runBlocking error(
            Response.Status.BAD_REQUEST,
            "invalid_json",
            "Body must be a JSON object",
            remedy = "POST {\"prefixes\":[\"US\",\"UK\"],\"suffixes\":[\"HD\"]}"
        )
        val nameRemovals = body.stringList("name_removals")
        val prefixes = body.stringList("prefixes")
        val suffixes = body.stringList("suffixes")
        val cleanGroups = body.booleanOrNull("clean_group_names")
        val removalsProvided = nameRemovals != null || prefixes != null || suffixes != null
        if (!removalsProvided && cleanGroups == null) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "missing_fields",
                "Send name_removals, prefixes/suffixes, or clean_group_names",
                remedy = "{\"prefixes\":[\"US\",\"UK\"],\"suffixes\":[\"HD\"]}"
            )
        }
        val terms = if (removalsProvided) {
            (if (prefixes != null || suffixes != null) prefixes.orEmpty() + suffixes.orEmpty() else nameRemovals.orEmpty())
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        } else {
            emptyList()
        }
        if (terms.size > 200) {
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "too_many_terms",
                "At most 200 prefix/suffix terms"
            )
        }
        terms.firstOrNull { it.length > 40 }?.let { term ->
            return@runBlocking error(
                Response.Status.BAD_REQUEST,
                "invalid_term",
                "Term is longer than 40 characters: $term"
            )
        }
        val cleaned = terms.joinToString(", ")
        liveTvPreferences.updateSettings { s ->
            s.copy(
                nameRemovals = if (removalsProvided) cleaned else s.nameRemovals,
                cleanGroupNames = cleanGroups ?: s.cleanGroupNames
            )
        }
        json(Response.Status.OK, nameEditorJson(liveTvPreferences.currentSettings()))
    }

    private fun nameEditorJson(s: LiveTvSettings): Map<String, Any?> = mapOf(
        "name_removals" to s.nameRemovals,
        "terms" to ChannelNameEditor.terms(s.nameRemovals),
        "clean_group_names" to s.cleanGroupNames,
        "default" to ChannelNameEditor.DEFAULT,
        "is_default" to (s.nameRemovals == ChannelNameEditor.DEFAULT),
        "cleared" to s.nameRemovals.isBlank()
    )

    private fun playlistJson(playlist: PlaylistSource): Map<String, Any?> = mapOf(
        "id" to playlist.id,
        "name" to playlist.name,
        "url" to playlist.url,
        // The kind only; server/user/password stay inside the app's storage, never over HTTP.
        "type" to when {
            playlist.isStalker -> "stalker"
            playlist.isXtream -> "xtream"
            else -> "m3u"
        },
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

    /** The request body as a JSON object, or null when it isn't one. */
    private fun jsonObjectBody(session: IHTTPSession): JsonObject? {
        val body = HashMap<String, String>()
        session.parseBody(body)
        val raw = body["postData"]?.trim().orEmpty()
        if (raw.isBlank()) return null
        return runCatching { gson.fromJson(raw, JsonObject::class.java) }.getOrNull()
    }

    /** A string, or a list of strings, from a JSON field; commas inside strings are split too. */
    private fun JsonObject.stringList(name: String): List<String>? {
        val el = get(name) ?: return null
        if (el.isJsonNull) return null
        val parts = when {
            el.isJsonArray -> el.asJsonArray.mapNotNull { item ->
                if (item.isJsonPrimitive) item.asString else null
            }
            el.isJsonPrimitive -> listOf(el.asString)
            else -> return null
        }
        return parts.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun JsonObject.booleanOrNull(name: String): Boolean? {
        val el = get(name) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return when {
            el.asJsonPrimitive.isBoolean -> el.asBoolean
            el.asString.equals("true", ignoreCase = true) -> true
            el.asString.equals("false", ignoreCase = true) -> false
            else -> null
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
