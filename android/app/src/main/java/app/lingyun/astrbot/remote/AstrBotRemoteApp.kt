package app.lingyun.astrbot.remote

import android.app.Application
import androidx.hilt.EntryPoint
import androidx.hilt.InstallIn
import androidx.hilt.android.EntryPointAccessors
import androidx.hilt.components.SingletonComponent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.lingyun.astrbot.remote.core.notify.AppForegroundState
import app.lingyun.astrbot.remote.core.notify.NotifyPrefs
import app.lingyun.astrbot.remote.core.notify.NotifyScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 应用启动时只取通知偏好，用来把可能丢掉的 WorkManager 周期任务重新排上。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface StartupEntryPoint {
    fun notifyPrefs(): NotifyPrefs
}

@HiltAndroidApp
class AstrBotRemoteApp : Application() {

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    AppForegroundState.foreground = true
                }

                override fun onStop(owner: LifecycleOwner) {
                    AppForegroundState.foreground = false
                }
            },
        )
        val prefs = EntryPointAccessors.fromApplication(this, StartupEntryPoint::class.java).notifyPrefs()
        CoroutineScope(Dispatchers.IO).launch {
            NotifyScheduler.sync(this@AstrBotRemoteApp, prefs.isEnabled())
        }
    }
}
