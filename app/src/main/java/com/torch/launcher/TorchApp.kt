package com.torch.launcher

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.tencent.mmkv.MMKV
import com.torch.launcher.core.AppGraph
import com.torch.launcher.core.compat.Migrate
import java.lang.ref.WeakReference

class TorchApp : Application() {

    override fun onCreate() {
        super.onCreate()
        MMKV.initialize(this)
        instance = this
        AppGraph.init(this)
        Migrate.runOnce(this, AppGraph.paths)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                current = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) {
                if (current?.get() === activity) current = null
            }

            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    companion object {
        lateinit var instance: TorchApp
            private set

        private var current: WeakReference<Activity>? = null

        fun activity(): Activity? = current?.get()
    }
}
