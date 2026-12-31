@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import br.com.rotadagestao.data.AutoBackup
import br.com.rotadagestao.data.BackupFile
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.BuildConfig
import br.com.rotadagestao.R
import br.com.rotadagestao.data.BackupContent
import br.com.rotadagestao.data.ThemeMode
import br.com.rotadagestao.data.TruckEntity
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.ChoiceChips
import br.com.rotadagestao.ui.components.ConfirmDialog
import br.com.rotadagestao.ui.components.DeleteAction
import br.com.rotadagestao.ui.components.EmptyState
import br.com.rotadagestao.ui.components.Field
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.KeyValue
import br.com.rotadagestao.ui.components.NumberField
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.components.SwitchRow
import br.com.rotadagestao.ui.theme.LocalExtra
import br.com.rotadagestao.work.Notifications
import java.time.LocalDate

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, onTrucks: () -> Unit, onBackup: () -> Unit, onReports: () -> Unit, onPrivacy: () -> Unit, onAbout: () -> Unit, onUpdates: () -> Unit, onSupport: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setAskedNotificationPermission()
        if (granted) vm.setNotifications(true)
        else {
            vm.toast("Permissão negada. Abra as configurações do Android para liberar as notificações.")
            runCatching {
                ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
        }
    }

    ScreenScaffold(title = "Ajustes") { pad ->
        FormColumn(pad) {
            RCard {
                NavRow(Icons.Default.HeadsetMic, "Central de Suporte", "Envie uma sugestão ou relate um problema", onSupport)
            }
            SectionTitle("Frota")
            RCard {
                NavRow(Icons.Default.LocalShipping, "Caminhões", "${data.trucks.size} cadastrado(s)", onTrucks)
            }
            SectionTitle("Preferências")
            RCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Text("Tema visual", style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(8.dp))
                ChoiceChips(ThemeMode.entries.toList(), settings.theme, { it.label }, { vm.setTheme(it) })
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    "Notificação de fechamento mensal",
                    settings.notifications && Notifications.canNotify(ctx),
                    { on ->
                        if (on && Build.VERSION.SDK_INT >= 33 && !Notifications.canNotify(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else vm.setNotifications(on)
                    },
                    "Todo dia 1º, resumo do mês anterior (funciona sem internet)"
                )
            }
            SectionTitle("Dados")
            RCard {
                val auto by AutoBackup.state.collectAsStateWithLifecycle()
                NavRow(Icons.Default.Backup, "Backup e restauração",
                    if (auto.enabled) "Automático ligado · " + (auto.folderName ?: "pasta escolhida") else "Backup automático desligado — toque para configurar", onBackup)
                NavRow(Icons.Default.PictureAsPdf, "Exportar relatórios em PDF", "Escolha o período em Relatórios", onReports)
            }
            SectionTitle("Sobre")
            RCard {
                // Na versão da Play Store, as atualizações são feitas pela própria loja.
                if (BuildConfig.UPDATER_ENABLED) NavRow(Icons.Default.SystemUpdate, "Atualizações", "Versão " + BuildConfig.VERSION_NAME + " · verificar novas versões", onUpdates)
                NavRow(Icons.Default.Info, "Informações do aplicativo", "Versão " + BuildConfig.VERSION_NAME, onAbout)
                NavRow(Icons.Default.PrivacyTip, "Política de privacidade", null, onPrivacy)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Caminhões
// =====================================================================

@Composable
fun TrucksScreen(vm: AppViewModel, onBack: () -> Unit, onNew: () -> Unit, onOpen: (Long) -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    ScreenScaffold(
        title = "Caminhões", onBack = onBack,
        floating = {
            ExtendedFloatingActionButton(onClick = onNew, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Caminhão") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (data.loaded && data.trucks.isEmpty()) item {
                EmptyState(Icons.Default.LocalShipping, "Nenhum caminhão", "Cadastre seus caminhões. Cada um tem histórico e resultados próprios.", "Cadastrar", onNew)
            }
            items(data.trucks, key = { it.id }) { t ->
                val trips = data.trips.count { it.truckId == t.id }
                RCard(onClick = { onOpen(t.id) }) {
                    Text(t.name, style = MaterialTheme.typography.titleMedium)
                    Text(listOf(t.brand, t.model, t.year?.toString() ?: "", t.plate).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$trips viagens" + (t.currentKm?.let { " · " + Formats.km(it) } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun TruckFormScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val existing = data.truck(id.takeIf { it > 0 })
    if (id > 0 && existing == null) { LoadingOrMissing(data.loaded, onBack); return }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var brand by remember { mutableStateOf(existing?.brand ?: if (existing == null) "Volkswagen" else "") }
    var model by remember { mutableStateOf(existing?.model ?: if (existing == null) "Constellation" else "") }
    var year by remember { mutableStateOf(existing?.year?.toString() ?: "") }
    var plate by remember { mutableStateOf(existing?.plate ?: "") }
    var km by remember { mutableStateOf(existing?.currentKm?.let { Formats.decimal(it) } ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showErrors by remember { mutableStateOf(false) }

    val y = year.toIntOrNull()
    val errName = if (name.isBlank()) "Dê um nome (ex.: Constellation Azul)" else null
    val errYear = if (year.isNotBlank() && (y == null || y < 1950 || y > LocalDate.now().year + 1)) "Ano inválido" else null
    val errKm = if (km.isNotBlank() && Formats.parseDecimal(km) == null) "Km inválida" else null

    ScreenScaffold(
        title = if (existing != null) "Editar caminhão" else "Novo caminhão",
        onBack = onBack,
        actions = {
            if (existing != null) DeleteAction("este caminhão e TODO o seu histórico (viagens, abastecimentos, despesas e manutenções)") {
                vm.deleteTruck(existing); onBack()
            }
        }
    ) { pad ->
        FormColumn(pad) {
            Field("Nome ou identificação", name, { name = it }, error = if (showErrors) errName else null)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Marca", brand, { brand = it }, Modifier.weight(1f))
                Field("Modelo", model, { model = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Ano", year, { year = it.filter { c -> c.isDigit() }.take(4) }, Modifier.weight(1f), keyboard = KeyboardType.Number, error = errYear)
                Field("Placa", plate, { plate = it.uppercase().take(8) }, Modifier.weight(1f), capitalize = false)
            }
            NumberField("Quilometragem atual", km, { km = it }, suffix = "km", error = errKm)
            Field("Observações", notes, { notes = it }, singleLine = false)
            if (existing != null) Text("Cadastrado em " + Formats.date(existing.createdDay), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton("Salvar caminhão", icon = Icons.Default.Save, onClick = {
                showErrors = true
                if (errName != null || errYear != null || errKm != null) return@PrimaryButton
                vm.saveTruck(
                    TruckEntity(
                        id = existing?.id ?: 0L, name = name.trim(), brand = brand.trim(), model = model.trim(), year = y,
                        plate = plate.trim(), currentKm = Formats.parseDecimal(km),
                        createdDay = existing?.createdDay ?: LocalDate.now().toEpochDay(), notes = notes.trim()
                    )
                ) { vm.toast("Caminhão salvo"); onBack() }
            })
            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================
// Backup
// =====================================================================

@Composable
fun BackupScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by vm.data.collectAsStateWithLifecycle()
    val auto by AutoBackup.state.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<BackupContent?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<BackupFile>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    fun reloadFiles() { scope.launch { files = AutoBackup.list(ctx) } }
    LaunchedEffect(auto.folderUri) { AutoBackup.refresh(ctx); files = AutoBackup.list(ctx) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(uri) { content, err -> pending = content; error = err }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            AutoBackup.setFolder(ctx, uri)
            scope.launch {
                busy = true
                val msg = AutoBackup.run(ctx, force = true)
                files = AutoBackup.list(ctx)
                busy = false
                vm.toast(msg)
            }
        }
    }

    ScreenScaffold(title = "Backup e restauração", onBack = onBack) { pad ->
        FormColumn(pad) {
            RCard {
                Text("Seus dados ficam salvos neste celular", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Cada caminhão, viagem, abastecimento, pedágio, despesa e manutenção é gravado no banco do aparelho no momento em que você toca em Salvar. " +
                        "As atualizações do app preservam esses dados. Mas, se o app for desinstalado, o Android apaga tudo — por isso use o backup automático numa pasta sua.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Hoje: ${data.trucks.size} caminhões, ${data.trips.size} viagens, ${data.fuelings.size} abastecimentos, " +
                        "${data.tolls.size} pedágios, ${data.expenses.size} despesas, ${data.maintenances.size} manutenções.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            SectionTitle("Backup automático")
            RCard {
                if (auto.folderUri == null) {
                    Text("Escolha uma pasta (por exemplo Documentos, Download ou um cartão de memória). Ela continua existindo mesmo se o app for desinstalado.",
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Escolher pasta de backup", icon = Icons.Default.Backup, onClick = { folderLauncher.launch(null) })
                } else {
                    KeyValue("Pasta", auto.folderName ?: "pasta escolhida", bold = true)
                    KeyValue("Último backup", if (auto.lastAt > 0) Formats.date(Math.floorDiv(auto.lastAt, 86_400_000L)) + " às " +
                        java.time.Instant.ofEpochMilli(auto.lastAt).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) else "ainda não feito")
                    auto.lastMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (auto.lastOk) MaterialTheme.colorScheme.onSurfaceVariant else LocalExtra.current.negative) }
                    SwitchRow("Backup automático ligado", auto.enabled, { AutoBackup.setEnabled(ctx, it) },
                        "Após cada alteração (1 min depois), periodicamente e antes de cada atualização. Mantém os 15 últimos dias.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !busy, onClick = {
                            scope.launch { busy = true; vm.toast(AutoBackup.run(ctx, force = true)); files = AutoBackup.list(ctx); busy = false }
                        }) { Text(if (busy) "Salvando…" else "Fazer backup agora") }
                        TextButton(onClick = { folderLauncher.launch(null) }) { Text("Trocar pasta") }
                    }
                }
            }

            if (files.isNotEmpty()) {
                SectionTitle("Backups na pasta", trailing = { TextButton(onClick = { reloadFiles() }) { Text("Atualizar") } })
                RCard {
                    files.take(8).forEach { f ->
                        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .clickable { vm.readBackup(f.uri) { content, err -> pending = content; error = err } }
                            .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.name, style = MaterialTheme.typography.bodyMedium)
                                Text(Formats.decimal(f.size / 1024.0, 0) + " KB · toque para restaurar", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            SectionTitle("Manual")
            PrimaryButton("Exportar arquivo de backup", icon = Icons.Default.CloudUpload, onClick = {
                exportLauncher.launch("rota-da-gestao-backup-" + LocalDate.now().toString() + ".json")
            })
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Default.CloudDownload, null); Spacer(Modifier.width(8.dp)); Text("Importar e restaurar um arquivo")
            }
            Text(
                "Antes de restaurar, o app confere a integridade do arquivo (SHA-256 e relacionamentos entre os registros) e pede sua confirmação. " +
                    "Os dados atuais ganham uma cópia de segurança antes de serem substituídos. Se algo der errado, nada é alterado.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (error != null) {
                RCard {
                    Text("Backup recusado", style = MaterialTheme.typography.titleSmall, color = LocalExtra.current.negative)
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val p = pending
    if (p != null) {
        val hasData = data.trucks.isNotEmpty() || !data.isEmpty
        ConfirmDialog(
            title = "Restaurar backup?",
            text = "Arquivo válido de " + (if (p.createdAt > 0) Formats.date(Math.floorDiv(p.createdAt, 86_400_000L)) else "data desconhecida") +
                ".\n\nContém: " + p.summary + "." +
                (if (hasData) "\n\nOs dados atuais deste celular serão SUBSTITUÍDOS (uma cópia de segurança deles será guardada antes)." else ""),
            confirm = "Restaurar",
            onConfirm = { vm.restoreBackup(p); pending = null },
            onDismiss = { pending = null }
        )
    }
}

// =====================================================================
// Privacidade / Sobre
// =====================================================================

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "Política de privacidade", onBack = onBack) { pad ->
        FormColumn(pad) {
            val sections = listOf(
                "Onde ficam seus dados" to "Todas as informações (caminhões, viagens, abastecimentos, despesas, manutenções e relatórios) ficam salvas apenas no seu celular, em um banco de dados local. O Rota da Gestão não possui servidor próprio e não envia seus dados financeiros para a internet.",
                "Cálculo de rota" to "Ao tocar em \"Calcular rota\", o app envia somente as coordenadas das cidades de origem e destino ao serviço público de rotas OSRM (router.project-osrm.org) para obter a distância pela estrada. Nenhum valor financeiro, nome ou dado do caminhão é enviado. O resultado fica salvo no aparelho. Todo o resto do app funciona sem internet.",
                "Localização (GPS)" to "A localização só é usada quando você escolhe medir a distância de uma viagem pelo GPS. Enquanto mede, o app mostra uma notificação fixa. A distância é calculada no aparelho e nenhuma posição é enviada para fora dele.",
                "Notificações" to "Usadas apenas para o fechamento mensal (todo dia 1º) e para indicar que o GPS está medindo. Você pode desativá-las em Ajustes.",
                "Backup e PDF" to "Os arquivos de backup e os relatórios em PDF são gerados no aparelho. O backup automático grava apenas na pasta que você escolher. Nada sai do celular sem que você escolha.",
                "Central de Suporte" to "Quando você envia um chamado, a categoria, a descrição, a imagem anexada (se houver), a versão do app e o modelo do celular são enviados por e-mail à equipe do Rota da Gestão. Nenhum dado financeiro, viagem ou caminhão é incluído.",
                "Atualizações" to (if (BuildConfig.UPDATER_ENABLED)
                    "Esta versão de testes consulta o GitHub (repositório oficial do Rota da Gestão) para saber se há versão nova. Nessa consulta nenhum dado seu é enviado. O APK baixado só é instalado depois de conferido e com a sua confirmação no instalador do Android."
                else "As atualizações são entregues pela Google Play. O app não baixa nem instala nada por conta própria."),
                "Versão completa desta política" to "Disponível em: tailsbr13-cmd.github.io/Rota-da-Gest-o/privacidade",
                "Exclusão" to "Você pode excluir qualquer registro a qualquer momento. Ao desinstalar o aplicativo, todos os dados salvos nele são apagados do aparelho — faça um backup antes.",
                "Contato" to "Dúvidas sobre privacidade podem ser enviadas ao desenvolvedor pelo canal informado na página do aplicativo na Google Play."
            )
            sections.forEach { (t, b) ->
                RCard {
                    Text(t, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(b, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    ScreenScaffold(title = "Sobre", onBack = onBack) { pad ->
        FormColumn(pad) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painterResource(R.drawable.logo_rota_gestao), "Logo Rota da Gestão",
                    Modifier.size(180.dp).clip(RoundedCornerShape(28.dp))
                )
                Spacer(Modifier.height(16.dp))
                Text("ROTA DA GESTÃO", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text("Sua estrada, suas conquistas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Versão " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")", style = MaterialTheme.typography.bodySmall)
            }
            RCard {
                Text("Gestão financeira para caminhoneiros autônomos e pequenas frotas: fretes recebidos e pendentes, combustível e média km/L, despesas, manutenções e o resultado real de cada mês.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
                Spacer(Modifier.height(8.dp))
                Text("Funciona offline (só o cálculo de rota usa internet). Seus dados ficam no seu celular.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
