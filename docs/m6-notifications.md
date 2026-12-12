# 通知（M6 初步）

范围是「手机上能收到的、不依赖服务器推送的提醒」。目前支持三类：

1. **定时任务失败**（`GET /api/v1/cron/jobs`）
2. **备份导出/导入任务完成或失败**（`GET /api/v1/backups/tasks/{id}`）
3. **聊天会话有新消息**（`GET /api/v1/chat/sessions` 的 `updated_at` 变化）

## 行为

- 开关：关于与设置 → 通知 → 「后台通知」。默认关。
- 打开时如果系统是 Android 13+，先请求 `POST_NOTIFICATIONS`；拒绝就不打开，开关回到关。
- 打开后注册 WorkManager 唯一周期任务 `astrbot-cron-notify`：**最短 15 分钟**一轮、需要网络。
  应用启动时还会按已保存的开关状态 `sync` 一次，WorkManager 数据丢了也能补回来。
- 每轮读 `GET /api/v1/cron/jobs`（`system` scope），筛选「有 `last_error` 且有 `last_run_at`」的任务。
- 去重键：`job_id@last_run_at`，存在 DataStore 的 `notify_cron_failures` 里；
  同一轮失败只提醒一次，任务修好后键消失，下次再失败会重新提醒。
- 备份页提交导出/导入任务时把 `profile_id|task_id` 写进 `notify_backup_tasks`；Worker 只查当前连接的
  任务，`status` 变成 `completed`/`failed` 就提醒并移除（前台也提醒：用户可能已经离开备份页）。
  任务在服务端被清理（404）时也会移除，避免永远轮询。
- 聊天新消息：Worker 读会话列表，把 `session_id@updated_at` 存进 `notify_chat_seen`；只有**之前见过**且
  `updated_at` 变了的会话才提醒，第一次见到的会话只记基线。App 在前台时 Worker 直接跳过且**不推进基线**，
  等退到后台再提醒；聊天页打开/刷新时 `ChatViewModel` 会把已读会话合并进基线。
- 通知点开回到 App 主界面；通道 `astrbot_cron` / `astrbot_tasks` / `astrbot_chat`，importance default。
- 关闭开关会 `cancelUniqueWork` 并保留已有通知。

## 不满足条件时静默跳过

- 通知开关关着
- 没有通知权限
- 没有可用连接（`ActiveConnection.session` 返回 null）
- API Key / JWT 没有 `system` scope，或网络失败

## 实现

| 文件 | 作用 |
|---|---|
| `core/notify/NotifyPrefs.kt` | 开关、已提醒失败集合、待完成备份任务、会话基线，复用现有 DataStore/`StringStore` |
| `core/notify/AppForegroundState.kt` | `ProcessLifecycleOwner` 维护的前后台标记 |
| `core/notify/CronFailureDiff.kt` | 纯函数：失败 token、当前失败集合、新失败列表 |
| `core/notify/ChatNotifyDiff.kt` | 纯函数：哪些会话的 `updated_at` 变了 |
| `core/notify/NotifyWorker.kt` | `CoroutineWorker`；依赖用 Hilt `EntryPoint` 取，不引 `hilt-work` |
| `core/notify/NotifyScheduler.kt` | 开关 → 注册/取消周期任务 |
| `ui/AboutViewModel.kt` / `AboutScreen.kt` | 开关状态、权限请求、界面 |
| `res/drawable/ic_notify.xml` | 通知小图标 |

Worker 用默认工厂按 `(Context, WorkerParameters)` 反射创建，依赖从 `EntryPointAccessors.fromApplication` 拿，
所以不需要 `Configuration.Provider` 或 `@HiltWorker`。

## 限制 / 下一步

1. **不是实时**：WorkManager 最短 15 分钟，Doze 和厂商省电还会推迟；聊天新消息最多晚约 15 分钟，且 App 在前台时不发。
2. **没有 FCM/WebSocket**：App 不常驻连接，服务端也没有推送通道；`docs/m4-gaps.md` 里明确不引入常驻 WebSocket。
3. **覆盖有限**：会话只取服务端默认的第一页（50 条）；更新等其它长任务、SSE 断线还没接。
4. **权限被永久拒绝**后只能去系统设置里开；App 内不重复弹。
