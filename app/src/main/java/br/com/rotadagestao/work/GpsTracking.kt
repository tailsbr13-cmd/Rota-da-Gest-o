package br.com.rotadagestao.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import br.com.rotadagestao.MainActivity
import br.com.rotadagestao.R
import br.com.rotadagestao.domain.Formats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class GpsState(val running: Boolean = false, val meters: Double = 0.0, val startedAt: Long = 0L, val fixes: Int = 0) {
    val km: Double get() = meters / 1000.0
}

/**
 * Mede a distância pelo GPS do aparelho. É uma ESTIMATIVA: o app mostra o valor separado e o
 * motorista revisa antes de salvar a viagem. O estado fica salvo no aparelho, então o app pode
 * ser fechado durante a viagem.
 */
object GpsTracker {
    private const val PREFS = "rota_gps"
    private val _state = MutableStateFlow(GpsState())
    val state: StateFlow<GpsState> = _state
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = GpsState(
            running = p.getBoolean("running", false),
            meters = p.getFloat("meters", 0f).toDouble(),
            startedAt = p.getLong("startedAt", 0L),
            fixes = p.getInt("fixes", 0)
        )
        loaded = true
    }

    internal fun update(context: Context, s: GpsState) {
        _state.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("running", s.running).putFloat("meters", s.meters.toFloat())
            .putLong("startedAt", s.startedAt).putInt("fixes", s.fixes).apply()
    }

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun start(context: Context) {
        load(context)
        update(context, GpsState(running = true, meters = 0.0, startedAt = System.currentTimeMillis()))
        ContextCompat.startForegroundService(context, Intent(context, GpsTrackingService::class.java))
    }

    fun stop(context: Context) {
        load(context)
        update(context, _state.value.copy(running = false))
        context.stopService(Intent(context, GpsTrackingService::class.java))
    }

    fun reset(context: Context) {
        stop(context)
        update(context, GpsState())
    }
}

class GpsTrackingService : Service(), LocationListener {
    private var last: Location? = null
    private var lm: LocationManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        GpsTracker.load(this)
        Notifications.createChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(GpsTracker.state.value.km), type)
        } catch (e: Exception) {
            GpsTracker.update(this, GpsTracker.state.value.copy(running = false))
            stopSelf()
            return START_NOT_STICKY
        }
        startUpdates()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startUpdates() {
        if (!GpsTracker.hasPermission(this)) { stopSelf(); return }
        if (lm != null) return
        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm = manager
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5_000L, 25f, this, Looper.getMainLooper())
        } catch (e: Exception) {
            stopSelf()
        }
    }

    override fun onLocationChanged(location: Location) {
        if (location.hasAccuracy() && location.accuracy > 50f) return
        val prev = last
        var s = GpsTracker.state.value
        if (!s.running) return
        if (prev != null) {
            val d = prev.distanceTo(location).toDouble()
            val dtSec = ((location.time - prev.time) / 1000.0).coerceAtLeast(1.0)
            val speedKmh = d / dtSec * 3.6
            // descarta saltos impossíveis para um caminhão
            if (speedKmh <= 160.0 && d >= 5.0) s = s.copy(meters = s.meters + d)
        }
        last = location
        s = s.copy(fixes = s.fixes + 1)
        GpsTracker.update(this, s)
        val nm = getSystemService(android.app.NotificationManager::class.java)
        if (Notifications.canNotify(this)) nm?.notify(NOTIF_ID, buildNotification(s.km))
    }

    @Deprecated("Necessário para Android 8 a 10")
    override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    private fun buildNotification(km: Double) = NotificationCompat.Builder(this, Notifications.CHANNEL_GPS)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Medindo a viagem pelo GPS")
        .setContentText("Distância estimada: " + Formats.km(km))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        )
        .build()

    override fun onDestroy() {
        try { lm?.removeUpdates(this) } catch (_: Exception) {}
        lm = null
        super.onDestroy()
    }

    companion object { private const val NOTIF_ID = 4201 }
}
