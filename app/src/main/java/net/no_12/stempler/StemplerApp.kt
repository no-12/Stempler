package net.no_12.stempler

import android.app.Application
import android.content.Context
import androidx.work.Configuration

class StemplerApp : Application(), Configuration.Provider {
    val container by lazy { AppContainer(this) }

    override val workManagerConfiguration get() = Configuration.Builder().build()
}

val Context.appContainer: AppContainer get() = (applicationContext as StemplerApp).container
