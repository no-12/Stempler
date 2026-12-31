package net.no_12.stempler

import android.app.Application
import android.content.Context

class StemplerApp : Application() {
    val container by lazy { AppContainer(this) }
}

val Context.appContainer: AppContainer get() = (applicationContext as StemplerApp).container
