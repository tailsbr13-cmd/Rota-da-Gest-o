package br.com.rotadagestao.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.rotadagestao.data.AppData
import br.com.rotadagestao.data.AutoBackup
import br.com.rotadagestao.data.Backup
import br.com.rotadagestao.data.BackupContent
import br.com.rotadagestao.data.ExpenseEntity
import br.com.rotadagestao.data.FuelingEntity
import br.com.rotadagestao.data.MaintenanceEntity
import br.com.rotadagestao.data.RecurringExpenseEntity
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.data.Settings
import br.com.rotadagestao.data.SettingsState
import br.com.rotadagestao.data.ThemeMode
import br.com.rotadagestao.data.TripEntity
import br.com.rotadagestao.data.TruckEntity
import br.com.rotadagestao.domain.Period
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

/** Filtro do dashboard. truckId null = toda a frota. */
data class DashboardFilter(val period: Period = Period.CurrentMonth, val truckId: Long? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository.get(app)
    private val settingsStore = Settings.get(app)

    val data: StateFlow<AppData> = repo.data.stateIn(viewModelScope, SharingStarted.Eagerly, AppData())
    val settings: StateFlow<SettingsState> = settingsStore.state

    private val _filter = MutableStateFlow(DashboardFilter())
    val filter: StateFlow<DashboardFilter> = _filter.asStateFlow()

    /** Mês aberto a partir da notificação de fechamento ("AAAA-MM"). */
    private val _openReport = MutableStateFlow<YearMonth?>(null)
    val openReport: StateFlow<YearMonth?> = _openReport.asStateFlow()

    /** Pedido para abrir a tela de atualização (vindo da notificação). */
    private val _openUpdates = MutableStateFlow(false)
    val openUpdates: StateFlow<Boolean> = _openUpdates.asStateFlow()
    fun requestOpenUpdates() { _openUpdates.value = true }
    fun updatesOpened() { _openUpdates.value = false }

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun toast(msg: String) { _message.value = msg }
    fun messageShown() { _message.value = null }

    fun setFilter(f: DashboardFilter) { _filter.value = f }

    fun openReportPeriod(key: String) {
        runCatching {
            val (y, m) = key.split("-").map { it.toInt() }
            _openReport.value = YearMonth.of(y, m)
        }
    }
    fun reportOpened() { _openReport.value = null }

    // -------- Preferências --------
    fun setTheme(t: ThemeMode) = settingsStore.setTheme(t)
    fun setNotifications(on: Boolean) = settingsStore.setNotifications(on)
    fun setAskedNotificationPermission() = settingsStore.setAskedNotificationPermission()

    // -------- Gravações (sempre fora da thread principal) --------
    private fun io(onDone: (Long) -> Unit = {}, block: suspend () -> Long) {
        viewModelScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { block() }
                // Registro já gravado no banco local; agenda o backup automático na pasta externa.
                AutoBackup.scheduleAfterChange(getApplication())
                onDone(id)
            } catch (e: Exception) {
                _message.value = "Não foi possível salvar: " + (e.message ?: "erro desconhecido")
            }
        }
    }

    fun saveTruck(t: TruckEntity, onDone: (Long) -> Unit = {}) = io(onDone) { repo.saveTruck(t).also { settingsStore.setLastTruck(it) } }
    fun deleteTruck(t: TruckEntity) = io { repo.deleteTruck(t); 0L }

    /** [tolls] = valores dos pedágios em centavos (null = não mexer nos pedágios já gravados). */
    fun saveTrip(t: TripEntity, tolls: List<Long>? = null, onDone: (Long) -> Unit = {}) =
        io(onDone) { settingsStore.setLastTruck(t.truckId); repo.saveTrip(t, tolls) }
    fun deleteTrip(t: TripEntity) = io { repo.deleteTrip(t); 0L }

    fun saveFueling(f: FuelingEntity, onDone: (Long) -> Unit = {}) = io(onDone) { repo.saveFueling(f) }
    fun deleteFueling(f: FuelingEntity) = io { repo.deleteFueling(f); 0L }

    fun saveExpense(e: ExpenseEntity, onDone: (Long) -> Unit = {}) = io(onDone) { repo.saveExpense(e) }
    fun deleteExpense(e: ExpenseEntity) = io { repo.deleteExpense(e); 0L }

    fun saveMaintenance(m: MaintenanceEntity, onDone: (Long) -> Unit = {}) = io(onDone) { repo.saveMaintenance(m) }
    fun deleteMaintenance(m: MaintenanceEntity) = io { repo.deleteMaintenance(m); 0L }

    fun saveRecurring(r: RecurringExpenseEntity, onDone: (Long) -> Unit = {}) = io(onDone) { repo.saveRecurring(r) }
    fun deleteRecurring(r: RecurringExpenseEntity) = io { repo.deleteRecurring(r); 0L }

    // -------- Backup --------
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val json = Backup.export(repo.snapshot(), settingsStore.toMap())
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("não foi possível abrir o arquivo")
                    out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                _message.value = "Backup salvo com sucesso."
            } catch (e: Exception) {
                _message.value = "Erro ao gerar backup: " + (e.message ?: "")
            }
        }
    }

    /** Lê e valida o arquivo. Nada é alterado até o usuário confirmar. */
    fun readBackup(uri: Uri, onResult: (BackupContent?, String?) -> Unit) {
        viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("não foi possível ler o arquivo")
                    Backup.parseAndValidate(text)
                }
                onResult(content, null)
            } catch (e: Exception) {
                onResult(null, e.message ?: "Arquivo inválido.")
            }
        }
    }

    fun restoreBackup(content: BackupContent) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // Cópia de segurança dos dados atuais antes de substituir (permite desfazer).
                    if (!repo.snapshot().isEmpty || repo.snapshot().trucks.isNotEmpty()) AutoBackup.safetyCopy(getApplication(), "antes-da-restauracao")
                    repo.replaceAll(Backup.sanitize(content.data))
                    settingsStore.restore(content.settings)
                }
                _message.value = "Dados restaurados: " + content.summary
            } catch (e: Exception) {
                _message.value = "A restauração falhou e nenhum dado foi alterado: " + (e.message ?: "")
            }
        }
    }
}
