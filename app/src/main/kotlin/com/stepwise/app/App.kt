package com.stepwise.app

import android.app.Application
import com.stepwise.app.phone.Phone
import com.stepwise.app.widget.updateWidgets
import com.stepwise.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Creates the few objects that live as long as the process. */
class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val model: AppModel by lazy { AppModel(Store.open(this), scope).also { it.start() } }

    val phone: Phone by lazy { Phone(this, model, onChange = { updateWidgets(this) }) }

    override fun onCreate() {
        super.onCreate()
        phone.start(scope)
    }
}
