package com.monopolytracker

import android.app.Application

class MonopolyApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
