package com.systekna.zion.clientes.ui.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.ui.envio.EnvioDialogos
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.envio.EscolherMensagemDialog
import com.systekna.zion.clientes.domain.Telefone
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.lista.ConfirmarExclusao
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextPlaceholder
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Máscara (DD) 9XXXX-XXXX sobre o texto em dígitos, com mapeamento de cursor. */
private object MascaraCelular : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digitos = text.text
        val formatado = Telefone.formatar(digitos)
        val mapa = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset <= 0) return 0
                var vistos = 0
                formatado.forEachIndexed { i, ch -> if (ch.isDigit()) { vistos++; if (vistos == offset) return i + 1 } }
                return formatado.length
            }
            override fun transformedToOriginal(offset: Int): Int =
                formatado.take(offset.coerceAtMost(formatado.length)).count { it.isDigit() }
        }
        return TransformedText(AnnotatedString(formatado), mapa)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScreen(vm: FormViewModel, envio: EnvioViewModel, onConcluir: () -> Unit, onVoltar: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmarExclusao by remember { mutableStateOf(false) }
    var mostrarPicker by remember { mutableStateOf(false) }
    var forcarAno by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf(false) }
    val modelos by envio.modelos.collectAsStateWithLifecycle()

    LaunchedEffect(s.concluido) { if (s.concluido) onConcluir() }
    LaunchedEffect(s.naoEncontrado) { if (s.naoEncontrado) onVoltar() }

    val editando = s.id != null
    Column(Modifier.fillMaxSize().imePadding()) {
        ZionAppBar(
            titulo = if (editando) "Editar cliente" else "Novo cliente",
            sobretitulo = "ZION",
            iconeNavegacao = R.drawable.ic_arrow_left,
            onNavegar = onVoltar,
        )
        if (s.carregando) return@Column
        ConteudoResponsivo(Dimens.MaxForm, Modifier.weight(1f)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space5),
        ) {
            // Campos obrigatórios levam a borda da marca (design system).
            OutlinedTextField(
                value = s.nome, onValueChange = vm::alterarNome,
                label = { Text("Nome *") }, singleLine = true, isError = s.erroNome != null,
                supportingText = s.erroNome?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.Field),
                shape = RadiusMd, textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                colors = camposObrigatorios(),
            )
            OutlinedTextField(
                value = s.celular, onValueChange = vm::alterarCelular,
                label = { Text("Celular *") }, singleLine = true, isError = s.erroCelular != null,
                placeholder = { Text("(11) 91234-5678", color = TextPlaceholder, fontStyle = FontStyle.Italic) },
                supportingText = s.erroCelular?.let { { Text(it) } },
                visualTransformation = MascaraCelular,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.Field),
                shape = RadiusMd, textStyle = MaterialTheme.typography.bodyLarge,
                colors = camposObrigatorios(),
            )
            CampoAniversario(
                aniversario = s.aniversario,
                onAbrir = { forcarAno = false; mostrarPicker = true },
                onLimpar = { vm.alterarAniversario(null) },
            )
            s.aniversario?.let { a ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin)
                        .clickable(role = Role.Checkbox) {
                            if (a.ano != null) vm.alterarAniversario(a.copy(ano = null)) else { forcarAno = true; mostrarPicker = true }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = a.ano == null, onCheckedChange = null, modifier = Modifier.padding(horizontal = Dimens.Space2))
                    Text("Guardar sem o ano", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
            if (!editando) {
                // Cadastro novo: depois de salvar no app, abre o app de Contatos já preenchido (quem grava é ele).
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin)
                        .clickable(role = Role.Checkbox) { vm.alterarSalvarNosContatos(!s.salvarNosContatos) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = s.salvarNosContatos, onCheckedChange = null, modifier = Modifier.padding(horizontal = Dimens.Space2))
                    Text("Salvar também nos contatos do celular", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
            BotaoAcao(if (s.salvando) "Salvando..." else "Salvar", vm::salvar, Modifier.fillMaxWidth(), enabled = !s.salvando)
            if (editando) {
                BotaoContorno("Mensagem no WhatsApp", { mensagem = true }, Modifier.fillMaxWidth())
                BotaoContorno("Salvar nos contatos do celular", vm::salvarNosContatosAgora, Modifier.fillMaxWidth(), icone = R.drawable.ic_user_plus)
            }
            if (editando) {
                BotaoContorno("Excluir cliente", { confirmarExclusao = true }, Modifier.fillMaxWidth(), perigo = true)
            }
            Box(Modifier.navigationBarsPadding())
        }
        }
    }

    if (mensagem && s.id != null) {
        // Usa o que está na tela (nome, celular, aniversário); o id é o do cliente salvo.
        val agora = Instant.now().toString()
        val clienteTela = Cliente(s.id!!, s.nome.trim(), s.celular, s.aniversario, agora, agora)
        EscolherMensagemDialog(
            modelos = modelos, exemplo = clienteTela, modoFila = false, total = 1, modeloInicialId = null, envio = envio,
            onConfirmar = { texto, imagem -> envio.abrirIndividual(clienteTela, texto, imagem); mensagem = false },
            onCancelar = { mensagem = false },
        )
    }
    EnvioDialogos(envio)

    s.avisoContatos?.let { aviso ->
        AlertDialog(
            onDismissRequest = vm::dispensarAvisoContatos,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            containerColor = Surface0,
            title = { Text(if (s.salvoComAviso) "Cliente salvo" else "Contatos do celular", style = MaterialTheme.typography.titleLarge) },
            text = { Text(if (s.salvoComAviso) "O cliente foi salvo no app, mas não deu para abrir os contatos. $aviso" else aviso, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = vm::dispensarAvisoContatos, Modifier.heightIn(min = Dimens.TouchMin)) { Text("OK", color = Action, style = MaterialTheme.typography.labelLarge) } },
        )
    }

    if (confirmarExclusao) {
        ConfirmarExclusao(s.nome.ifBlank { "Este cliente" }, onConfirmar = { confirmarExclusao = false; vm.excluir() }, onCancelar = { confirmarExclusao = false })
    }

    if (mostrarPicker) {
        val hoje = LocalDate.now()
        val inicial = s.aniversario?.comoLocalDate(hoje.year) ?: hoje
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = inicial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            yearRange = 1900..hoje.year,
        )
        DatePickerDialog(
            onDismissRequest = { mostrarPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        val semAno = !forcarAno && s.aniversario != null && s.aniversario?.ano == null
                        vm.alterarAniversario(Aniversario(d.dayOfMonth, d.monthValue, if (semAno) null else d.year))
                    }
                    mostrarPicker = false
                }) { Text("OK", color = Action, style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = { TextButton(onClick = { mostrarPicker = false }) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun camposObrigatorios() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Brand, unfocusedBorderColor = Brand,
    focusedLabelColor = Brand, unfocusedLabelColor = TextSecondary,
    cursorColor = Brand,
    errorBorderColor = DangerText, errorLabelColor = DangerText, errorSupportingTextColor = DangerText,
    focusedContainerColor = Surface0, unfocusedContainerColor = Surface0, errorContainerColor = Surface0,
)

/** Campo-seletor de 66dp (borda neutra: o aniversário é opcional). */
@Composable
private fun CampoAniversario(aniversario: Aniversario?, onAbrir: () -> Unit, onLimpar: () -> Unit) {
    Column {
        Text("Data de aniversário", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.padding(bottom = 4.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = Dimens.Field).background(Surface0, RadiusMd)
                .border(BorderStroke(1.5.dp, BorderCard), RadiusMd)
                .clickable(onClickLabel = "Escolher data de aniversário", onClick = onAbrir)
                .padding(start = Dimens.Space5),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZIcon(R.drawable.ic_cake, null, tint = TextMuted)
            Text(
                aniversario?.formatar() ?: "Opcional",
                style = MaterialTheme.typography.bodyLarge,
                fontStyle = if (aniversario == null) FontStyle.Italic else FontStyle.Normal,
                color = if (aniversario == null) TextPlaceholder else TextPrimary,
                modifier = Modifier.weight(1f).padding(horizontal = Dimens.Space3),
            )
            if (aniversario != null) {
                IconButton(onClick = onLimpar, Modifier.size(Dimens.TouchMin)) { ZIcon(R.drawable.ic_x, "Limpar data de aniversário", tint = TextSecondary) }
            } else {
                Box(Modifier.size(Dimens.TouchMin), contentAlignment = Alignment.Center) { ZIcon(R.drawable.ic_calendar, null, tint = Action) }
            }
        }
    }
}

