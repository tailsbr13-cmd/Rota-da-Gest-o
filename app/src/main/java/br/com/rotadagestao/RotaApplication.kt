package br.com.rotadagestao

import android.app.Application
import br.com.rotadagestao.data.AutoBackup
import br.com.rotadagestao.data.CityDatabase
import br.com.rotadagestao.update.UpdateCheckWorker
import br.com.rotadagestao.update.UpdateManager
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
        // Base de municípios (offline) carregada em segundo plano para as sugestões de cidade.
        appScope.launch { runCatching { CityDatabase.load(this@RotaApplication) } }
        // Backup automático e atualizações
        AutoBackup.refresh(this)
        UpdateManager.createChannel(this)
        UpdateCheckWorker.schedule(this)
        // Depois de uma atualização: confere se o banco continua íntegro e se nada sumiu.
        appScope.launch { runCatching { UpdateManager.afterStartup(this@RotaApplication) } }
    }
}
