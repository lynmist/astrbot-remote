package app.lingyun.astrbot.remote

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.lingyun.astrbot.remote.core.notify.AppForegroundState
import dagger.hilt.android.HiltAndroidApp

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
    }
}
