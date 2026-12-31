@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.rotadagestao.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.data.SupportImage
import br.com.rotadagestao.data.SupportService
import br.com.rotadagestao.data.TicketRecord
import br.com.rotadagestao.data.TicketStatus
import br.com.rotadagestao.domain.Support
import br.com.rotadagestao.domain.SupportCategory
import br.com.rotadagestao.domain.SupportOutcome
import br.com.rotadagestao.domain.SupportTicket
import br.com.rotadagestao.ui.AppViewModel
import br.com.rotadagestao.ui.components.Badge
import br.com.rotadagestao.ui.components.FormColumn
import br.com.rotadagestao.ui.components.PrimaryButton
import br.com.rotadagestao.ui.components.RCard
import br.com.rotadagestao.ui.components.ScreenScaffold
import br.com.rotadagestao.ui.components.SectionTitle
import br.com.rotadagestao.ui.theme.LocalExtra
import kotlinx.coroutines.launch

private sealed class SendUi {
    object Editing : SendUi()
    object Sending : SendUi()
    data class Delivered(val id: String) : SendUi()
    data class OpenedEmail(val id: String) : SendUi()
    data class Failed(val reason: String, val retryable: Boolean) : SendUi()
}

@Composable
fun SupportScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ext = LocalExtra.current
    val scope = rememberCoroutineScope()
    val history by SupportService.history.collectAsStateWithLifecycle()

    var category by remember { mutableStateOf<SupportCategory?>(null) }
    var description by remember { mutableStateOf("") }
    var image by remember { mutableStateOf<SupportImage?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var loadingImage by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }
    var ui by remember { mutableStateOf<SendUi>(SendUi.Editing) }
    // chamado em andamento (mantém o MESMO identificador nas novas tentativas)
    var current by remember { mutableStateOf<SupportTicket?>(null) }

    LaunchedEffect(Unit) { SupportService.load(ctx) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            loadingImage = true; imageError = null
            scope.launch {
                SupportService.prepareImage(ctx, uri)
                    .onSuccess { image = it }
                    .onFailure { imageError = it.message ?: "Não foi possível usar esta imagem." }
                loadingImage = false
            }
        }
    }

    val errors = Support.validate(category, description)

    fun submit(ticket: SupportTicket, img: SupportImage?) {
        current = ticket
        if (!SupportService.integrated) {
            // Alternativa sem servidor: abre o app de e-mail já preenchido.
            try {
                ctx.startActivity(SupportService.emailIntent(ctx, ticket, img))
                SupportService.record(ctx, ticket, img, TicketStatus.EMAIL_APP)
                ui = SendUi.OpenedEmail(ticket.id)
            } catch (e: Exception) {
                SupportService.record(ctx, ticket, img, TicketStatus.FAILED, "Nenhum app de e-mail encontrado")
                ui = SendUi.Failed("Nenhum app de e-mail foi encontrado no celular. Instale o Gmail ou outro app de e-mail e tente novamente.", true)
            }
            return
        }
        ui = SendUi.Sending
        scope.launch {
            when (val out = SupportService.send(ctx, ticket, img)) {
                is SupportOutcome.Delivered -> {
                    SupportService.record(ctx, ticket, img, TicketStatus.DELIVERED)
                    ui = SendUi.Delivered(out.ticketId)
                }
                is SupportOutcome.Failed -> {
                    SupportService.record(ctx, ticket, img, TicketStatus.FAILED, out.reason)
                    ui = SendUi.Failed(out.reason, out.retryable)
                }
            }
        }
    }

    fun reset() {
        category = null; description = ""; image = null; imageError = null; showErrors = false; current = null; ui = SendUi.Editing
    }

    ScreenScaffold(title = "Central de Suporte", onBack = onBack) { pad ->
        FormColumn(pad) {
            RCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.HeadsetMic, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Fale com a equipe", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Precisa de ajuda ou tem alguma sugestão? Entre em contato com nossa equipe. Estamos sempre trabalhando para melhorar sua experiência com o Rota da Gestão.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (val s = ui) {
                is SendUi.Delivered -> {
                    ResultCard(Icons.Default.CheckCircle, ext.positive, "Chamado enviado com sucesso!",
                        "Obrigado por ajudar a melhorar o Rota da Gestão. Sua solicitação foi encaminhada para nossa equipe.", s.id)
                    PrimaryButton("Abrir novo chamado", onClick = { reset() })
                }
                is SendUi.OpenedEmail -> {
                    ResultCard(Icons.Default.MarkEmailRead, MaterialTheme.colorScheme.primary, "Confirme o envio no seu app de e-mail",
                        "O e-mail já foi preenchido com o destinatário, o assunto, a descrição" + (if (image != null) " e a imagem" else "") +
                            ". Toque em Enviar no app de e-mail para concluir. Por este caminho o Rota da Gestão não consegue confirmar o recebimento.", s.id)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { current?.let { submit(it, image) } }) { Text("Abrir o e-mail de novo") }
                        TextButton(onClick = { reset() }) { Text("Novo chamado") }
                    }
                }
                is SendUi.Failed -> {
                    ResultCard(Icons.Default.ErrorOutline, ext.negative, "Não foi possível enviar o chamado", s.reason, current?.id)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.retryable) PrimaryButton("Tentar novamente", onClick = { current?.let { submit(it, image) } }, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { ui = SendUi.Editing }, modifier = Modifier.height(54.dp)) { Text("Editar") }
                    }
                    // Plano B: se o serviço de envio estiver fora do ar, o chamado pode sair pelo app de e-mail.
                    if (SupportService.integrated) OutlinedButton(
                        onClick = {
                            val t = current ?: return@OutlinedButton
                            try {
                                ctx.startActivity(SupportService.emailIntent(ctx, t, image))
                                SupportService.record(ctx, t, image, TicketStatus.EMAIL_APP)
                                ui = SendUi.OpenedEmail(t.id)
                            } catch (e: Exception) {
                                vm.toast("Nenhum app de e-mail foi encontrado no celular.")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = MaterialTheme.shapes.medium
                    ) { Text("Enviar pelo app de e-mail") }
                }
                else -> {
                    val sending = s is SendUi.Sending
                    SectionTitle("Assunto")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CategoryCard(Icons.Default.Lightbulb, SupportCategory.SUGGESTION.label, category == SupportCategory.SUGGESTION, Modifier.weight(1f)) {
                            category = SupportCategory.SUGGESTION
                        }
                        CategoryCard(Icons.Default.BugReport, SupportCategory.PROBLEM.label, category == SupportCategory.PROBLEM, Modifier.weight(1f)) {
                            category = SupportCategory.PROBLEM
                        }
                    }
                    if (showErrors && category == null) Text("Escolha uma das opções.", color = ext.negative, style = MaterialTheme.typography.bodySmall)

                    SectionTitle("Descrição")
                    OutlinedTextField(
                        value = description,
                        onValueChange = { if (it.length <= Support.MAX_DESCRIPTION) description = it },
                        placeholder = { Text("Descreva sua sugestão ou o problema encontrado...") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                        minLines = 6,
                        isError = showErrors && errors.any { it.contains("Descreva") || it.contains("pouco mais") },
                        supportingText = { Text("${description.length}/${Support.MAX_DESCRIPTION}") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = MaterialTheme.shapes.medium,
                        enabled = !sending
                    )

                    SectionTitle("Imagem (opcional)")
                    val img = image
                    if (img != null) {
                        val bmp = remember(img) {
                            val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                            BitmapFactory.decodeByteArray(img.bytes, 0, img.bytes.size, o)?.asImageBitmap()
                        }
                        RCard {
                            if (bmp != null) Image(bmp, "Prévia da imagem anexada", Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(MaterialTheme.shapes.medium),
                                contentScale = ContentScale.Fit)
                            Text(img.name + " · " + (img.bytes.size / 1024) + " KB", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(enabled = !sending, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Substituir") }
                                TextButton(enabled = !sending, onClick = { image = null }) { Text("Remover", color = ext.negative) }
                            }
                        }
                    } else {
                        OutlinedButton(
                            enabled = !sending && !loadingImage,
                            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.fillMaxWidth().height(54.dp), shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp))
                            Text(if (loadingImage) "Carregando imagem…" else "Anexar imagem da galeria")
                        }
                        Text("JPG, JPEG ou PNG, até 10 MB. Fotos grandes são reduzidas para envio.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    imageError?.let { Text(it, color = ext.negative, style = MaterialTheme.typography.bodySmall) }

                    if (showErrors && errors.isNotEmpty()) errors.forEach { Text("• $it", color = ext.negative, style = MaterialTheme.typography.bodySmall) }
                    if (sending) {
                        Text("Enviando chamado…", style = MaterialTheme.typography.titleSmall)
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                    }
                    PrimaryButton(if (sending) "Enviando…" else "Enviar chamado", enabled = !sending && !loadingImage, icon = Icons.Default.Send, onClick = {
                        showErrors = true
                        val cat = category
                        if (errors.isNotEmpty() || cat == null) return@PrimaryButton
                        submit(SupportService.newTicket(cat, description), image)
                    })
                    Text(
                        if (SupportService.integrated) "O chamado é enviado para a equipe do Rota da Gestão (${Support.EMAIL}). É preciso estar conectado à internet."
                        else "O app de e-mail do celular vai abrir com tudo preenchido para ${Support.EMAIL}. É preciso estar conectado à internet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (history.isNotEmpty()) {
                SectionTitle("Meus chamados")
                history.take(10).forEach { r -> HistoryRow(r, onRetry = {
                    val (t, img) = SupportService.restore(r)
                    category = t.category; description = t.description; image = img
                    submit(t, img)
                }) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CategoryCard(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Card(
        modifier = modifier.height(96.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = if (selected) primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) primary else LocalExtra.current.cardBorder)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) primary else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ResultCard(icon: ImageVector, color: androidx.compose.ui.graphics.Color, title: String, text: String, id: String?) {
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).border(1.dp, color.copy(alpha = 0.5f), MaterialTheme.shapes.large)
        .background(color.copy(alpha = 0.08f)).padding(18.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, null, tint = color, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (id != null) {
                Spacer(Modifier.height(10.dp))
                Text("Identificador do chamado: $id", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryRow(r: TicketRecord, onRetry: () -> Unit) {
    val ext = LocalExtra.current
    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.category.label, style = MaterialTheme.typography.titleSmall)
                Text(r.id + " · " + r.createdAt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Badge(r.status.label, when (r.status) {
                TicketStatus.DELIVERED -> ext.positive
                TicketStatus.EMAIL_APP -> MaterialTheme.colorScheme.primary
                TicketStatus.FAILED -> ext.negative
            })
        }
        Text(r.description.take(120) + if (r.description.length > 120) "…" else "", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp))
        if (r.status == TicketStatus.FAILED) {
            r.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ext.negative) }
            TextButton(onClick = onRetry) { Text("Tentar enviar novamente") }
        }
    }
}
