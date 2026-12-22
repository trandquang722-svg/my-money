package vn.mymoney

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import vn.mymoney.data.MoneyDatabase
import vn.mymoney.service.Keeper
import vn.mymoney.data.Recorder

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db by lazy { MoneyDatabase.open(this) }
    val recorder by lazy { Recorder(db) }
    val keeper by lazy { Keeper(this, db) }
}
