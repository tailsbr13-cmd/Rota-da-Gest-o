package br.com.rotadagestao

import android.app.Application
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.work.DailyWorker
import br.com.rotadagestao.work.GpsTracker
import br.com.rotadagestao.work.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RotaApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        GpsTracker.load(this)
        DailyWorker.schedule(this)
        // Garante recorrências em dia sempre que o app abre (sem depender do agendamento).
        appScope.launch { runCatching { Repository.get(this@RotaApplication).generateRecurring() } }
    }
}
