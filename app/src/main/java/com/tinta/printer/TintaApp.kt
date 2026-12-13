package com.tinta.printer

import android.app.Application

class TintaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
