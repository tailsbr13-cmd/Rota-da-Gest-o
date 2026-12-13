@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import br.com.rotadagestao.BuildConfig
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.domain.ReleaseInfo
import br.com.rotadagestao.domain.UpdateDecision
import br.com.rotadagestao.domain.UpdatePolicy
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.ConfirmDialog
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.KeyValue
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.components.SwitchRow
import br.com.rotadagestao.ui.theme.LocalExtra
import br.com.rotadagestao.update.CheckState
import br.com.rotadagestao.update.UpdateDownloadWorker
import br.com.rotadagestao.update.UpdateManager
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ext = LocalExtra.current
    val scope = rememberCoroutineScope()
    val check by UpdateManager.check.collectAsStateWithLifecycle()
    val health by UpdateManager.health.collectAsStateWithLifecycle()
    val works by remember { WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(UpdateDownloadWorker.NAME) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val work = works.firstOrNull()
    val installed = remember { UpdateManager.installedVersionCode(ctx) }
    var auto by remember { mutableStateOf(UpdateManager.autoCheckEnabled(ctx)) }
    var askPermission by remember { mutableStateOf(false) }
    var pendingApk by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        vm.updatesOpened()
        if (BuildConfig.UPDATER_ENABLED && check !is CheckState.Done) UpdateManager.checkNow(ctx)
    }

    fun launchInstall(f: File) {
        if (!UpdateManager.canInstall(ctx)) { pendingApk = f; askPermission = true; return }
        try { ctx.startActivity(UpdateManager.installIntent(ctx, f)) }
        catch (e: Exception) { vm.toast("Não foi possível abrir o instalador do Android: " + (e.message ?: "")) }
    }

    // Volta das configurações de "instalar apps desconhecidos": instala se a permissão foi dada.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val f = pendingApk
        if (f != null && UpdateManager.canInstall(ctx)) launchInstall(f)
        else if (f != null) vm.toast("Permissão não concedida. Sem ela o Android não deixa instalar a atualização.")
    }

    ScreenScaffold(title = "Atualizações", onBack = onBack) { pad ->
        FormColumn(pad) {
            health?.let { h ->
                RCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (h.ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null, tint = if (h.ok) ext.positive else ext.negative)
                        Spacer(Modifier.width(8.dp))
                        Text(if (h.ok) "Dados preservados na última atualização" else "Atenção após a atualização", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(h.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }

            RCard {
                KeyValue("Versão instalada", BuildConfig.VERSION_NAME + " (build " + installed + ")", bold = true)
                val last = UpdateManager.lastCheckAt(ctx)
                if (last > 0) KeyValue("Última verificação", Formats.date(Math.floorDiv(last, 86_400_000L)))
                if (BuildConfig.UPDATER_ENABLED) {
                    SwitchRow("Verificar automaticamente", auto, { auto = it; UpdateManager.setAutoCheck(ctx, it) },
                        "A cada 12 horas, quando houver internet. Avisa por notificação.")
                }
            }

            if (!BuildConfig.UPDATER_ENABLED) {
                Text("Nesta versão as atualizações chegam pela Google Play Store.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@FormColumn
            }

            val running = work?.state == WorkInfo.State.RUNNING || work?.state == WorkInfo.State.ENQUEUED
            val downloaded = work?.takeIf { it.state == WorkInfo.State.SUCCEEDED }?.outputData?.getString(UpdateDownloadWorker.K_PATH)
                ?.let { File(it) }?.takeIf { it.exists() }
            val failedMsg = work?.takeIf { it.state == WorkInfo.State.FAILED }?.outputData?.getString(UpdateDownloadWorker.K_ERROR)

            when (val c = check) {
                is CheckState.Checking -> RCard {
                    Text("Procurando atualizações…", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                }
                is CheckState.Error -> RCard {
                    Text("Não foi possível verificar", style = MaterialTheme.typography.titleSmall, color = ext.negative)
                    Text(c.message, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { scope.launch { UpdateManager.checkNow(ctx) } }) { Text("Tentar novamente") }
                }
                is CheckState.Done -> {
                    val r = c.release
                    if (c.decision == UpdateDecision.AVAILABLE && r != null) {
                        ReleaseCard(r)
                        when {
                            running -> DownloadProgress(work) { UpdateDownloadWorker.cancel(ctx) }
                            downloaded != null -> RCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = ext.positive)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Download concluído e verificado", style = MaterialTheme.typography.titleSmall)
                                }
                                Text("Integridade (SHA-256), assinatura digital e versão conferidas. Seus dados já têm backup de segurança.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(10.dp))
                                PrimaryButton("Instalar atualização", icon = Icons.Default.SystemUpdate, onClick = { launchInstall(downloaded) })
                                Text("O Android vai pedir para confirmar. A nova versão é instalada por cima, sem apagar os dados.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp))
                            }
                            else -> {
                                if (failedMsg != null) RCard {
                                    Text("A atualização não foi concluída", style = MaterialTheme.typography.titleSmall, color = ext.negative)
                                    Text(failedMsg, style = MaterialTheme.typography.bodySmall)
                                    Text("Seus dados não foram alterados.", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                PrimaryButton(if (failedMsg != null) "Tentar novamente" else "Atualizar agora", icon = Icons.Default.SystemUpdate,
                                    onClick = { UpdateDownloadWorker.start(ctx, r) })
                                Text("Antes de baixar, o app salva tudo e faz um backup de segurança. O download continua mesmo se você sair desta tela.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        RCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (c.decision == UpdateDecision.UP_TO_DATE) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null,
                                    tint = if (c.decision == UpdateDecision.UP_TO_DATE) ext.positive else ext.warning)
                                Spacer(Modifier.width(8.dp))
                                Text(c.decision.message, style = MaterialTheme.typography.titleSmall)
                            }
                            if (c.decision == UpdateDecision.INVALID) Text("A versão publicada ainda não tem as informações de atualização automática.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { scope.launch { UpdateManager.checkNow(ctx) } }) { Text("Verificar novamente") }
                        }
                    }
                }
                is CheckState.Idle -> PrimaryButton("Verificar atualizações", onClick = { scope.launch { UpdateManager.checkNow(ctx) } })
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (askPermission) {
        ConfirmDialog(
            title = "Permitir instalação",
            text = "Para instalar a atualização, o Android precisa que você permita que o Rota da Gestão instale apps. " +
                "Na próxima tela, ative \"Permitir desta fonte\" e volte.",
            confirm = "Abrir configuração",
            danger = false,
            onConfirm = { askPermission = false; permissionLauncher.launch(UpdateManager.unknownSourcesSettings(ctx)) },
            onDismiss = { askPermission = false }
        )
    }
}

@Composable
private fun ReleaseCard(r: ReleaseInfo) {
    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Nova atualização disponível!", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        KeyValue("Nova versão", r.versionName + " (build " + r.versionCode + ")", bold = true)
        if (r.publishedAt.isNotBlank()) KeyValue("Publicada em", UpdatePolicy.displayDate(r.publishedAt))
        KeyValue("Tamanho do download", UpdatePolicy.displaySize(r.sizeBytes))
        if (r.notes.isNotBlank()) {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            SectionTitle("Novidades")
            Text(r.notes.trim(), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DownloadProgress(work: WorkInfo?, onCancel: () -> Unit) {
    val p = work?.progress
    val stage = p?.getString(UpdateDownloadWorker.K_STAGE) ?: "Preparando…"
    val pct = p?.getInt(UpdateDownloadWorker.K_PCT, -1) ?: -1
    val done = p?.getLong(UpdateDownloadWorker.K_DONE, 0L) ?: 0L
    val total = p?.getLong(UpdateDownloadWorker.K_TOTAL, 0L) ?: 0L
    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stage, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (pct >= 0) Text("$pct%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        if (pct >= 0) LinearProgressIndicator(
            progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
            strokeCap = StrokeCap.Round, drawStopIndicator = {}
        ) else LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
        if (total > 0) Text(
            UpdatePolicy.displaySize(done) + " de " + UpdatePolicy.displaySize(total),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onCancel) { Text("Cancelar") }
        }
    }
}
