package com.stepwise.app

import android.app.Application
import com.stepwise.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Creates the few objects that live as long as the process. */
class App : Application() {
    val model: AppModel by lazy {
        AppModel(Store.open(this), CoroutineScope(SupervisorJob() + Dispatchers.Default)).also { it.start() }
    }
}
