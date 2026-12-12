# Agent API

An optional HTTP API inside the app, so a script or an assistant on your network can drive the TV. It reuses the app's own repositories and navigation, so whatever it does is exactly what the remote would do.

## Turning it on

The API is **off by default**. On the TV, open **Settings → Integrations → Agent API** and turn on **Allow control from your network**. The TV makes its own random key and shows it with the address and a QR code.

Scan the code with a phone on the same network to open a page where you can copy the details and, if you like, paste a TMDB key instead of typing it with the remote. The key is in the part of the link after `#`, which browsers don't send, and the page removes it from the address bar.

Every request except `GET /v1/health` and `GET /pair` needs `Authorization: Bearer <key>`:

```bash
curl -s -H "Authorization: Bearer $NUVIO_AGENT_KEY" http://<tv-ip>:8899/v1/state
```

Treat the key like a password: anyone on your network who has it can control the app. Requests, including provider logins (Xtream, Stalker) and the key, travel over plain HTTP, so only use the API on a network you trust. **Make a new key** locks out everything that used the old one, and turning the switch off stops the server.

### Setting it at build time

If you build the app yourself, you can also set a token in `local.properties`. The API then starts turned on and accepts that token as well as the TV's own key. The token is compiled into the APK, so don't share an APK built this way.

```properties
AGENT_API_TOKEN=<a long random value, e.g. from `openssl rand -hex 24`>
AGENT_API_PORT=8899
```

## Routes

| Route | Purpose |
|---|---|
| `GET /v1/health` | no auth; liveness, package and version |
| `GET /v1/state` | version, current route, `player_open`, `now_playing`, installed addons, `state_rev` |
| `GET /v1/addons` | installed addons with types and catalogs |
| `POST /v1/addons` | `{"url": "https://…/manifest.json"}`: validates the manifest, then installs |
| `POST /v1/addons/refresh` | refetch a manifest |
| `POST /v1/addons/enabled` | `{"url": "...", "enabled": false}` |
| `DELETE /v1/addons?url=...` | remove an addon |
| `GET /v1/catalogs` | flattened catalog list across enabled addons |
| `GET /v1/catalog` | `?addon=&type=&id=&search=&genre=&skip=` |
| `GET /v1/search` | `?q=&type=movie`: every search-capable catalog |
| `GET /v1/meta` | `?type=&id=` |
| `GET /v1/streams` | `?type=&id=&season=&episode=`: grouped, and flattened with an `index` |
| `GET /v1/livetv/playlists` | M3U playlists with channel counts and last error |
| `POST /v1/livetv/playlists` | adds a source and starts loading it. M3U: `{"name","url","user_agent"}`. Xtream: `{"type":"xtream","name","server","username","password","import_live","import_vod"}`. Stalker: `{"type":"stalker","name","portal","mac"}` |
| `DELETE /v1/livetv/playlists?id=` | remove a playlist |
| `GET /v1/livetv/epgs` | XMLTV guides |
| `POST /v1/livetv/epgs` | `{"name","url"}`: adds a guide and starts loading it |
| `DELETE /v1/livetv/epgs?id=` | remove a guide |
| `GET /v1/livetv/settings` | guide days, catch-up window and refresh intervals |
| `POST /v1/livetv/settings` | any of `epg_future_days` (1, 2, 3, 5, 7, 10, 14), `epg_past_hours` (6, 12, 24, 48, 72, 168), `epg_refresh_hours`, `playlist_refresh_hours` (3, 6, 12, 24, 48, 72, 168) |
| `GET /v1/livetv/report` | the Live TV start-up report (guide and channel load diagnostics) |
| `GET /v1/livetv/name-editor` | channel-name cleanup settings |
| `POST /v1/livetv/name-editor` | `{"prefixes":["US","UK"],"suffixes":["HD"]}`; an empty list turns it off |
| `GET /v1/tmdb` | whether there is a TMDB key and where it came from (`tv`, `build` or `none`); never the key itself |
| `POST /v1/tmdb` | `{"key":"<TMDB API key>"}`: checks it with TMDB, saves it and turns TMDB on |
| `DELETE /v1/tmdb` | remove the key added on this TV |
| `POST /v1/play` | `{"url": "..."}` or `{"type","id","stream_index"}`: queues playback, answers `202 Accepted` |
| `GET /v1/events` | `?since=N&wait=25`: long-poll on `state_rev` |

Send JSON bodies with `Content-Type: application/json`.

Errors are `{"error": {"code", "message", "retryable", "remedy"}}`.

The server is `app/src/main/java/com/nuvio/tv/core/agent/AgentApiServer.kt`.
