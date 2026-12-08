# AstrBot 4.30.3 — Android chat HTTP/SSE contract

**Base** `http://host:6185/api/v1` (`dashboard/api/router.py:34-38`). JSON envelope: `{"status":"ok","message":null,"data":…}` / `{"status":"error","message":"…"}` (`responses.py:14-22`). Service errors are **HTTP 200 + `status:"error"`**; only auth/routing errors use 401/403/500 (`api/app.py:166-200`). **Auth carriers**: `X-API-Key: k`, `Authorization: ApiKey k`, `?api_key=`/`?key=`; `Authorization: Bearer k` is parsed as JWT first, API key fallback (`api/auth.py:66-80,190-196`).

## 1. Session list — in v1, but not in `chat.py`
`GET /api/v1/chat/sessions`, scope `chat`, implemented in `api/open_api.py:192-229`. `data` shape depends on caller (`open_api.py:200-227`):

| caller | `data` |
|---|---|
| API key | wrapper `{sessions,page,page_size,total}`; `username` **required** (`open_api_service.py:646-650`) |
| JWT + `page`/`page_size` | same wrapper |
| JWT, no paging params | **bare array**, ≤100 items (`chat_service.py:1702-1725`) |

`?username=alice&page=1&page_size=20[&platform_id=webchat]`; `page_size` clamped 1–100, `updated_at` desc, ChatUI-project sessions excluded (`open_api_service.py:598-614`, `db/sqlite.py:2380-2386`):
```json
{"status":"ok","message":null,"data":{
  "sessions":[{"session_id":"9b1e4d0e-2f6a-4c1e-9a77-3b0f9d1c2e44","platform_id":"webchat","creator":"alice",
    "display_name":null,"is_group":0,"created_at":"2026-07-06T04:00:00+00:00","updated_at":"2026-07-06T04:05:11+00:00"}],
  "page":1,"page_size":20,"total":3}}
```
Item = exactly those 7 fields: no message count, no last message, no avatar. Missing `username` with an API key → `{"status":"error","message":"Missing key: username"}` (`tests/test_api_key_open_api.py:417-423`).
Legacy `GET /api/chat/sessions?platform_id=` is **JWT only** (`chat.py:629-637`); `data` = the same bare array.

## 2. Session detail
`GET /api/v1/chat/sessions/{session_id}?page=1&page_size=1000` (`chat.py:427-442`, scope `chat`, `page`≥1, `page_size` 1–1000, default 1000; out-of-range → HTTP 422, not the envelope). `data` keys: `session, history, total, page, page_size, has_more, threads, is_running, active_runs` + optional `project` (`chat_service.py:1872-1896`):
```json
{"status":"ok","message":null,"data":{
  "session":{"session_id":"9b1e…","platform_id":"webchat","creator":"alice","display_name":"Trip",
    "is_group":0,"created_at":"2026-07-06T04:00:00+00:00","updated_at":"2026-07-06T04:05:11+00:00"},
  "history":[{"id":812,"platform_id":"webchat","user_id":"9b1e…","sender_id":"alice","sender_name":"alice",
    "content":{"type":"user","message":[{"type":"plain","text":"hi"}]},
    "turn_id":"7c1d…","context_event_id":null,"is_active":true,"created_at":"2026-07-06T04:00:00+00:00",
    "updated_at":"2026-07-06T04:00:00+00:00",
    "can_fork":false,"fork_unavailable_reason":"unsupported_message",
    "can_edit":true,"edit_unavailable_reason":null,"can_retry":false,"retry_unavailable_reason":"context_unavailable"}],
  "total":42,"page":1,"page_size":1000,"has_more":false,
  "threads":[{"thread_id":"0f2a…","parent_session_id":"9b1e…","parent_message_id":812,"base_event_id":"…","selected_text":"…","created_at":"…","updated_at":"…"}],
  "is_running":false,
  "active_runs":[{"run_id":"2d9f…","session_id":"9b1e…","turn_id":"…","status":"running","revision":7,"content":{"type":"bot","message":[{"type":"plain","text":"partial"}],"reasoning":"…"}}],
  "project":{"project_id":"p1","title":"Trip","emoji":"✈️"}}}
```
Message item = `PlatformMessageHistory.model_dump()` with ISO `+00:00` timestamps (`chat_service.py:452-466`). There is **no** top-level `role`/`reasoning`/`tool_calls`/`attachments`: `role` is `content.type` (`user`|`bot`); bot `content` = `{"type":"bot","message":[…],"reasoning"?:str,"agent_stats"?:{},"refs"?:{}}` (`chat_service.py:161-177`).
`content.message[]` part types: `plain{text}`, `think{think}` (= reasoning), `tool_call{tool_calls:[{id,name,args,ts,result?,finished_ts?,phase?}]}`, `image|record|file|video{attachment_id,filename,stored_filename?}`, `error{code,message}`, `view`, `actionrow`, `reply`; legacy rows may use `{"type":"text"}`.
Pagination: page 1 = newest rows, ascending inside the page; `has_more` from `(page-1)*page_size+len<total` (`db/sqlite.py:1084-1098`, `platform_message_history_mgr.py:122`).

## 3. New session
`GET /api/v1/chat/sessions/new?platform_id=webchat` → `{"status":"ok","message":null,"data":{"session_id":"e2c7…","platform_id":"webchat"}}` (`chat_service.py:1684-1693`); `platform_id` defaults to `webchat` (`chat.py:408`). The DB row is created **during the GET** (`create_platform_session`) — a retry leaks an empty session. Client only needs the returned `session_id` for `POST /api/v1/chat`; nothing else to call.

## 4. Threads
`POST /api/v1/chat/threads` (`chat.py:554-562`), body `{"session_id":"9b1e…","parent_message_id":812,"selected_text":"…"}` (`schemas.py:169-172`) → `data` (`chat_service.py:438-449`):
```json
{"thread_id":"0f2a…","parent_session_id":"9b1e…","parent_message_id":812,"base_event_id":"c31b…",
 "selected_text":"…","created_at":"…","updated_at":"…"}
```
Only a **bot** `parent_message_id` that has `context_event_id` may be forked; a context fork is created; identical `(parent, selected_text)` returns the existing thread (`chat_service.py:1941-1976`). A thread is a side conversation: its `thread_id` is used as `session_id` with history bucket `webchat_thread` (`chat_service.py:2023-2051`), so it never appears in `GET /chat/sessions`.
`GET /api/v1/chat/threads/{thread_id}` → `{"thread":{…},"history":[…],"is_running":false,"active_runs":[…]}` — no `total/page/page_size/has_more`, fixed page 1 / 1000 (`chat_service.py:1985-2012`).

## 5. Sending a message
There is **no** `POST /api/v1/chat/sessions/{id}/messages`. Two SSE routes:
- `POST /api/v1/chat` — session send (the WebUI path; `api/open_api.py:174-189`, `dashboard/src/api/v1.ts:818-822`), scope `chat`, sensitive subscope `chat:admin` only for admin `username`s (`open_api.py:176`).
- `POST /api/v1/chat/threads/{thread_id}/messages` — thread send (`chat.py:583-603`).
```json
{"message":"hi","session_id":"9b1e…","username":"alice","config_id":"default",
 "selected_provider":"openai","selected_model":"gpt-4o-mini","locale":"en-US",
 "flags":{"enable_streaming":true,"enable_reasoning":true,"enable_inline_genui":true,"enable_default_system_prompt":true}}
```
`POST /api/v1/chat` (`schemas.py:237-253`): `message` string or parts array (or `files`), `conversation_id` deprecated alias, `selected_provider`, `selected_model`, `locale`, `enable_streaming` (deprecated), `flags`; API-key callers must send `username` = session owner, and omitting `session_id` makes the server mint a UUID (`open_api_service.py:150-187`); `config_id`/`config_name` rewrites that session's config route (`:313-340`).
Thread body (`schemas.py:175-181`): `message`, `locale?`, `selected_provider?`, `selected_model?`, `enable_streaming?`, `flags?` — **no** `session_id` (derived from the thread) and **no** `config_profile_id` (no such field in the codebase; use `config_id` on `POST /api/v1/chat`). Attachments are not a body field: they are parts inside `message`.
`_send_chat` returns SSE, yes — `chat.py:375-383`:
```python
return StreamingResponse(stream, media_type="text/event-stream",
    headers={"Cache-Control": "no-cache", "Transfer-Encoding": "chunked", "Connection": "keep-alive"})
```
Wire format `data: <json>\n\n`, one JSON per line, no `event:`/`id:` lines, plus a `: heartbeat\n\n` comment every 1 s idle (`chat_service.py:50`). Generator (`chat_service.py:1083-1096`) yields:
```python
while True:
    if subscriber not in run.subscribers and subscriber.empty(): break
    try: item = await asyncio.wait_for(subscriber.get(), timeout=1)
    except TimeoutError: yield SSE_HEARTBEAT; continue
    if item is None: break
    revision, payload = item
    if include_snapshot and revision <= snapshot_revision: continue
    yield f"data: {json.dumps(payload, ensure_ascii=False)}\n\n"
```
Object fields: `type`, `data`, `streaming`, `chain_type` (producer frames), `message_id`. **No `run_id`/`event_id` field**: the run id is `data.run_id` of `run_started` and `message_id` of `end` (`webchat_event.py:264-276`, `chat_service.py:1134-1139`). Order: `session_id` → `user_message_saved` → live frames → `end` (`tests/test_chat_route.py:320-321`).
`type` values: `session_id`, `user_message_saved`, `run_started`, `plain`, `complete`, `image`, `record`, `file`, `actionrow`, `view`, `ui_action_result`, `follow_up_captured`, `agent_stats`, `attachment_saved`, `message_saved`, `audio_chunk`, `error`, `end` (+ `run_snapshot` on resume only). Text, reasoning and tool traffic all arrive as `plain` — switch on `chain_type`:
```json
{"type":"plain","data":"Hello","streaming":true,"chain_type":"llm","message_id":"2d9f…"}
{"type":"plain","data":"weighing options…","streaming":true,"chain_type":"reasoning","message_id":"2d9f…"}
{"type":"plain","data":"{\"id\":\"call_1\",\"name\":\"web_search\",\"args\":{},\"ts\":1789000000.1}","streaming":false,"chain_type":"tool_call","message_id":"2d9f…"}
{"type":"error","data":{"code":"agent_error","message":"…"},"streaming":false,"message_id":"2d9f…"}
{"type":"end","data":"","streaming":false,"message_id":"2d9f…"}
```
Tool payloads are JSON **strings** inside `data` (`webchat_event.py:97-112`, `agent_output.py:287-337`); `complete` adds `reasoning` (`webchat_event.py:338-347`); `attachment_saved` is `{"type":"attachment_saved","data":{"id":"5e2c…","type":"image"}}` (`chat_service.py:1274-1280`).

## 6. Run stream
`GET /api/v1/chat/runs/{run_id}/stream` (`chat.py:479-498`, scope `chat`) — same frames afterwards, but the first frame is a snapshot instead of `session_id`/`user_message_saved` (`chat_service.py:1043-1062`):
```json
{"type":"run_snapshot","data":{"run_id":"2d9f…","session_id":"9b1e…","turn_id":"…","status":"running",
  "revision":7,"content":{"type":"bot","message":[{"type":"plain","text":"partial"}],"reasoning":"…"}}}
```
Drop frames with `revision` ≤ snapshot (`chat_service.py:1094-1095`); unknown/foreign run → HTTP 200 `{"status":"error","message":"Chat run is unavailable"}` (`chat.py:487-488`). Get `run_id` from `data.active_runs[].run_id` or the `run_started`/`end` frames.

## 7. Stop
`POST /api/v1/chat/sessions/{session_id}/stop`, no body (`chat.py:470-476`) → `{"status":"ok","message":null,"data":{"stopped_count":1}}`. Effect: `active_event_registry.request_agent_stop_all(umo)` for that webchat session only (`chat_service.py:1519-1528`); the SSE stream is not closed by this call — the run then emits `end`. No thread stop exists: a thread's umo is `webchat!creator!thread_id` (`chat_service.py:434-435`), so stopping the parent session does not stop a thread run.

## 8. Attachments
Upload with scope `file`, then reference the id in `message`:
- `POST /api/v1/files`, multipart field `file` (`api/files.py:83-89`) → `data {"attachment_id":"5e2c…","filename":"cat.png","stored_filename":"20260706040511123_ab12_cat.png","type":"image"}` (`chat_service.py:781-786`); `type` = image/record/video/file from the MIME prefix (`:732-739`); 512 MB cap (`:53-54`).
- Chunked: `POST /files/upload/init` `{"filename","total_size","content_type"}` → `{upload_id,chunk_size,total_chunks}`; `POST /files/upload/chunk` multipart `upload_id`,`chunk_index`,`chunk`; `POST /files/upload/complete` `{"upload_id"}` → same 4-field result (`files.py:92-133`, `chat_service.py:793-880`).
- `POST /api/v1/file`, multipart `file`, same result (`open_api.py:240-254`).
Render/download: `GET /api/v1/files/{attachment_id}` or `…/content`, scope `file` (`files.py:175-186`). Send as a part (`attachment_id` is a **string**):
```json
{"message":[{"type":"plain","text":"what is this?"},{"type":"image","attachment_id":"5e2c…"}],"session_id":"9b1e…"}
```
Accepted parts: `plain{text}`, `reply{message_id,selected_text}`, `button_interaction{callback_data}`, `image|record|file|video{attachment_id,filename?}`; any other type — including `"text"` and `"audio"` from the generated enum — is **silently dropped** (`message_parts_helper.py:120,313-411` called with `strict=False`, `chat_service.py:590-595`).

## 9. Auth
| route | scope |
|---|---|
| `/api/v1/chat/*` (sessions new/detail/stop/patch/delete/threads/runs/configs/workbench/views) | `chat` (`chat.py:45`) |
| `POST /api/v1/chat`, `GET /api/v1/chat/sessions` | `chat` (`open_api.py:29,180,195`) |
| `/api/v1/files*` | `file` (`files.py:36`) |
| `POST /api/v1/chat/transcriptions` | **JWT only** (`require_dashboard_user`, `chat.py:390`) |
| `/api/chat/*` legacy | **JWT only** (`chat.py:606-851`) |

Decisive caveat: an API key's identity is `api_key:<key_id>` (`auth.py:166`), while sessions created by `POST /api/v1/chat` are owned by the `username` you send (`open_api_service.py:150-187`). `get_session`/`stop`/`patch`/`delete`/threads compare `session.creator` with that identity (`chat_service.py:1841-1842,1523-1524`), so under an API key they return `{"status":"error","message":"Permission denied"}` for your own sessions. For the full screen, log in: `POST /api/v1/auth/login` `{"username","password"}` → `data.token` JWT (`auth_service.py:380-389`, cookie also set) and send `Authorization: Bearer <jwt>`; the API key then only covers list + send.

## 10. SSE from OkHttp
No request headers are required: `GZipMiddleware` skips `text/event-stream` (`app.py:98-100`) and the routes set their own cache/transfer headers. Send `Accept: text/event-stream`, `Content-Type: application/json`, `Cache-Control: no-cache`; set `readTimeout(0)` (idle heartbeats ~1/s); response `Content-Type: text/event-stream; charset=utf-8`. Read line-by-line, skip lines starting with `:`, parse only `data: ` payloads, stop on `type:"end"`. To resume after a disconnect use `GET /chat/runs/{run_id}/stream` — never re-POST the message (it would persist a duplicate user turn, `chat_service.py:1424-1432`).

## 11. Chat config profiles
`GET /api/v1/chat/configs` (`chat.py:546-552`, scope `chat`) → `ok(config_profiles.list_profiles())`, and `ConfigService.list_profiles` is just `{"info_list": self.acm.get_conf_list()}` (`config_service.py:623-624`). Item = `ConfInfo` = `{id,name,path}` (`astrbot_config_mgr.py:14-32`); the built-in profile `{id:"default",name:"default",path:<ASTRBOT_CONFIG_PATH>}` is **always appended last**:
```json
{"status":"ok","message":null,"data":{"info_list":[
  {"id":"0b2c…","name":"工作用","path":"data/abconf_0b2c….json"},
  {"id":"default","name":"default","path":"data/cmd_config.json"}]}}
```
Sending with `config_id` rewrites the session's config route (`open_api_service.py:312-341`): a real profile id → `umop_config_router.update_route`, and **`config_id:"default"` → `delete_route`** (i.e. an explicit reset, not a no-op). Omit `config_id` to leave the session's existing route untouched. There is no `config_profile_id` field anywhere — only `config_id`/`config_name` on `POST /api/v1/chat` (`schemas.py:237-249`). Profile CRUD lives at `/api/v1/config-profiles*` (`api/config_profiles.py`) but needs `config` scope and is out of the chat screen's flow.

## 12. IM push
- `GET /api/v1/im/bots` (scope `im`, `open_api.py` around `:318-325`) → `ok(service.get_bots())` = `{"bot_ids":["qq-main","tg"]}` — this reads `astrbot_config["platform"]`, so **offline platforms still appear** (`open_api_service.py:709-722`).
- `POST /api/v1/im/messages` (scope `im`) body `{"umo":"…","message":"hi"}` (`schemas.py:256-259`); either missing key → `{"status":"error","message":"Missing key: …"}`. `message` may be a string or a parts array and is converted by `build_message_chain_from_payload(..., strict=True)` (`open_api_service.py:669-706`), i.e. the same parts as chat (`plain`/`image`/`file`…); a bare string becomes `[{"type":"plain","text":…}]`.
- `umo` = `platform_id:message_type:session_id` with `message_type ∈ {GroupMessage, FriendMessage, OtherMessage}` (`message_session.py:2-31`). The platform must currently be running or the call fails with `Bot not found or not running for platform: <id>`; a bad shape gives `Invalid umo: …`.
- Success: `{"status":"ok","message":null,"data":{}}`.

## 13. Rendering history images
Image/file parts carry `attachment_id` (`message_parts_helper.py:543-560`; storage parts keep `{type,attachment_id,filename,stored_filename?}`). Fetch bytes with `GET /api/v1/files/{attachment_id}/content`, scope `file` (`files.py:175-186`); the response is a **raw file** (`FileResponse` with the attachment MIME), not the JSON envelope, so it must not go through the envelope decoder. Reuse the connection's auth carrier (`X-API-Key` or the JWT cookie) and its pinned-certificate OkHttp client.

