package com.gamevault.android

import android.app.Application

class GameVaultApplication : Application() {
    val database by lazy { GameDatabase.get(this) }
    val rawg by lazy { RawgClient(BuildConfig.RAWG_API_KEY) }
}
