package com.pantech.stonemanager

import android.app.Application

class StoneApplication : Application() {
    val stoneManager: StoneManager by lazy { StoneManager(this) }
}
