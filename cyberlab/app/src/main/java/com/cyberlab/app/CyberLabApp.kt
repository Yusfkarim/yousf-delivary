package com.cyberlab.app

import android.app.Application
import com.cyberlab.app.core.AppGraph

class CyberLabApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
