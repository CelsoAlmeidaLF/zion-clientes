package com.systekna.zion.clientes.ui.envio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.AppWhatsApp
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.ui.componentes.AnexoImagem
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * Escolha do modelo (ou "Mensagem livre") e edição do texto.
 *
 * - Individual ([modoFila] = false): o campo mostra o texto FINAL já com os dados do [exemplo]; o usuário edita à vontade.
 * - Fila ([modoFila] = true): o campo mostra o modelo com as variáveis; abaixo, a prévia com o 1º cliente.
 *   Cada cliente recebe o texto renderizado com os próprios dados.
 *
 * Imagem opcional: a do modelo escolhido vem pré-anexada e pode ser trocada ou removida só neste envio.
 * [onConfirmar] recebe o texto e o caminho da imagem (ou null).
 */
@Composable
fun EscolherMensagemDialog(
    modelos: List<ModeloMensagem>,
    exemplo: Cliente?,
    modoFila: Boolean,
    total: Int,
    modeloInicialId: String?,
    envio: EnvioViewModel,
    onConfirmar: (String, String?) -> Unit,
    onCancelar: () -> Unit,
) {
    val whatsApp by envio.whatsApp.collectAsState()
    // null = Mensagem livre. Estados salvos: sobrevivem à rotação.
    var escolhido by rememberSaveable { mutableStateOf<String?>(null) }
    var texto by rememberSaveable { mutableStateOf("") }
    var inicialAplicado by rememberSaveable { mutableStateOf(modeloInicialId == null) }
    var imagem by rememberSaveable { mutableStateOf<String?>(null) }
    // Depois que o usuário trocou ou removeu a imagem, escolher outro modelo não mexe mais nela.
    var imagemManual by rememberSaveable { mutableStateOf(false) }

    fun aplicar(m: ModeloMensagem?) {
        escolhido = m?.id
        texto = when {
            m == null -> ""
            modoFila || exemplo == null -> m.corpo
            else -> Mensagem.renderizar(m.corpo, exemplo)
        }.take(Mensagem.LIMITE)
        if (!imagemManual) imagem = m?.imagem
    }

    // Os modelos chegam do banco depois da 1ª composição: aplica o pré-selecionado uma única vez.
    LaunchedEffect(modelos) {
        if (!inicialAplicado) {
            modelos.firstOrNull { it.id == modeloInicialId }?.let { aplicar(it); inicialAplicado = true }
        }
    }

    AlertDialog(
        onDismissRequest = onCancelar,
        shape = RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = {
            Text(
                if (modoFila) "Enviar para $total ${if (total == 1) "cliente" else "clientes"}" else "Mensagem no WhatsApp",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text(
                    if (modoFila) "O WhatsApp abre um cliente por vez, com o texto pronto. Quem envia é você, tocando em Enviar."
                    else "O WhatsApp abre com o texto pronto. Quem envia é você, tocando em Enviar.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
                Text("Modelo", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.padding(top = Dimens.Space2))
                OpcaoModelo("Mensagem livre", escolhido == null) { aplicar(null) }
                modelos.forEach { m -> OpcaoModelo(m.titulo, escolhido == m.id) { aplicar(m) } }
                OutlinedTextField(
                    value = texto, onValueChange = { texto = it.take(Mensagem.LIMITE) },
                    supportingText = {
                        Text(
                            if (texto.length >= Mensagem.LIMITE) "Limite de ${Mensagem.LIMITE} caracteres atingido" else "${texto.length}/${Mensagem.LIMITE}",
                            color = if (texto.length >= Mensagem.LIMITE) DangerText else TextMuted,
                        )
                    },
                    label = { Text(if (modoFila) "Texto do modelo" else "Mensagem") },
                    minLines = 4, maxLines = 10,
                    modifier = Modifier.fillMaxWidth().padding(top = Dimens.Space2),
                    shape = RadiusMd, textStyle = MaterialTheme.typography.bodyMedium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Action, unfocusedBorderColor = BorderCard,
                        focusedContainerColor = Surface0, unfocusedContainerColor = Surface0,
                    ),
                )
                AnexoImagem(
                    imagem = imagem, copiar = envio::copiarEscolhida,
                    onAlterar = { imagem = it; imagemManual = true },
                    onRemover = { imagem = null; imagemManual = true },
                    versao = escolhido,
                )
                if (imagem != null) {
                    Text(
                        if (modoFila) "Com imagem, o app tenta abrir direto a conversa de cada cliente. Se o WhatsApp pedir para escolher o contato, escolha o cliente indicado na tela da fila."
                        else "O app tenta abrir direto a conversa de ${exemplo?.nome ?: "o cliente"}. Se o WhatsApp pedir para escolher o contato, escolha-o e toque em Enviar.",
                        style = MaterialTheme.typography.bodySmall, color = TextMuted,
                    )
                    if (whatsApp.doisInstalados) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Abrir com: ${whatsApp.preferido?.rotulo ?: "o app pergunta ao abrir"}",
                                style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = envio::trocarWhatsApp, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                                Text(if (whatsApp.preferido == null) "Escolher" else "Trocar", color = Action, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (modoFila) {
                    Text("Variáveis: {nome}, {primeiro_nome}, {aniversario}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    if (exemplo != null && texto.isNotBlank()) {
                        Text("Prévia (${exemplo.nome})", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.padding(top = Dimens.Space2))
                        Text(
                            Mensagem.renderizar(texto, exemplo), style = MaterialTheme.typography.bodyMedium, color = TextPrimary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            val pronto = texto.isNotBlank() || imagem != null
            TextButton(onClick = { onConfirmar(texto, imagem) }, enabled = pronto) {
                Text(if (modoFila) "Começar" else "Abrir WhatsApp", color = if (pronto) Action else TextMuted, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
private fun OpcaoModelo(rotulo: String, marcado: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin).clickable(role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = marcado, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Action), modifier = Modifier.padding(horizontal = Dimens.Space2))
        Text(rotulo, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

/** Aviso simples (WhatsApp não instalado, falha ao abrir). */
@Composable
fun AvisoDialog(mensagem: String, onFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFechar,
        shape = RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Não foi possível abrir", style = MaterialTheme.typography.titleLarge) },
        text = { Text(mensagem, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onFechar) { Text("OK", color = Action, style = MaterialTheme.typography.labelLarge) } },
    )
}

/** Diálogos do envio (aviso e escolha do WhatsApp), reunidos para as telas só chamarem um. */
@Composable
fun EnvioDialogos(envio: EnvioViewModel) {
    val aviso by envio.aviso.collectAsState()
    val escolhendo by envio.escolhendoWhatsApp.collectAsState()
    val whatsApp by envio.whatsApp.collectAsState()
    aviso?.let { AvisoDialog(it, envio::dispensarAviso) }
    if (escolhendo) EscolherWhatsAppDialog(whatsApp, envio::escolherWhatsApp, envio::cancelarEscolhaWhatsApp)
}

/** "Abrir com qual WhatsApp?": a escolha fica salva e pode ser trocada pelo link "Trocar" do envio com imagem. */
@Composable
fun EscolherWhatsAppDialog(estado: EstadoWhatsApp, onEscolher: (AppWhatsApp) -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Abrir com qual WhatsApp?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    "Os dois estão instalados. Para enviar imagem, o app precisa abrir um deles direto. A escolha fica salva; você pode trocá-la depois em Configurações (Mensagens) ou no envio com imagem.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
                estado.instalados.forEach { app ->
                    OpcaoModelo(app.rotulo, estado.preferido == app) { onEscolher(app) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
    )
}
