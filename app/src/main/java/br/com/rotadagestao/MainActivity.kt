package br.com.rotadagestao

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.RotaApp
import br.com.rotadagestao.work.Notifications

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !vm.data.value.loaded }
        enableEdgeToEdge()
        handleIntent(intent)
        setContent { RotaApp(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val period = intent?.getStringExtra(Notifications.EXTRA_OPEN_PERIOD) ?: return
        vm.openReportPeriod(period)
        intent.removeExtra(Notifications.EXTRA_OPEN_PERIOD)
    }
}
