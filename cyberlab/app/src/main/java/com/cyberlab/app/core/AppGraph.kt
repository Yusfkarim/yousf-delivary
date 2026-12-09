package com.cyberlab.app.core

import android.content.Context

/** Hand-rolled service locator; small enough that a DI framework would be noise. */
class AppGraph(context: Context) {

    val context: Context = context.applicationContext

    val storage = Storage(this.context)
    val runtime = LinuxRuntime(this.context, storage)
    val sessions = SessionManager(this.context, runtime, storage)
    val reports = ReportExporter(this.context, storage)
    val settings = SettingsStore(this.context)

    init {
        ActionRunner.bind(storage)
    }
}
