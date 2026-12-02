package com.systekna.zion.clientes.ui.seguranca

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.application.ResultadoPin
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Tela de desbloqueio com teclado numérico integrado (0–9, apagar e atalho de impressão digital — sem reconhecimento
 * de rosto). Opaca e consome toques; o voltar manda o app para o fundo (não navega por baixo). A navegação e a fila
 * de envio ficam intactas por baixo. O PIN digitado fica só em estado de composição (nunca em estado salvo).
 */
@Composable
fun TelaDesbloqueio(vm: BloqueioViewModel, activity: FragmentActivity, bio: BiometriaAndroid) {
    val estado by vm.estado.collectAsState()
    val espera by vm.esperaMs.collectAsState()
    val escopo = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var visivel by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var esqueci by remember { mutableStateOf(false) }
    var promptAberto by remember { mutableStateOf(false) }

    BackHandler { activity.moveTaskToBack(true) }

    fun biometria() {
        if (promptAberto || !estado.biometriaAtiva) return
        promptAberto = true
        pedirBiometria(activity, bio, "Desbloquear o ZION Clientes", "Use sua impressão digital ou digite o PIN") { r ->
            promptAberto = false
            when (r) {
                ResultadoBiometria.Ok -> if (!vm.desbloquearComBiometria()) mensagem = "A impressão digital não está ligada. Use o PIN."
                ResultadoBiometria.Cancelado -> Unit
                ResultadoBiometria.Invalidada -> {
                    vm.desativarBiometria()
                    mensagem = "A impressão digital do aparelho mudou. Por segurança, entre com o PIN e ligue a digital de novo em Configurações."
                }
                is ResultadoBiometria.Erro -> mensagem = r.mensagem
            }
        }
    }

    // Ao aparecer (e ao voltar do segundo plano ainda trancado), oferece a impressão digital uma vez; a tecla fica sempre no teclado.
    LifecycleResumeEffect(estado.biometriaAtiva) {
        if (estado.biometriaAtiva) biometria()
        onPauseOrDispose { }
    }

    fun enviar(valor: String) {
        if (ocupado || valor.length != PoliticaPin.TAMANHO || espera > 0) return
        val digitado = valor.toCharArray()
        pin = ""
        ocupado = true
        escopo.launch {
            val r = vm.desbloquear(digitado)
            mensagem = mensagemDoResultado(r)
            ocupado = false
        }
    }

    fun digitar(d: Char) {
        if (ocupado || espera > 0 || pin.length >= PoliticaPin.TAMANHO) return
        if (mensagem != null) mensagem = null
        val novo = pin + d
        pin = novo
        if (novo.length == PoliticaPin.TAMANHO) enviar(novo)
    }

    fun apagarUltimo() {
        if (ocupado || espera > 0 || pin.isEmpty()) return
        pin = pin.dropLast(1)
    }

    fun limparTudo() {
        if (ocupado || espera > 0 || pin.isEmpty()) return
        pin = ""
    }

    val tecladoAtivo = !ocupado && espera <= 0

    Column(
        Modifier.fillMaxSize().background(Surface1).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.Space6, vertical = Dimens.Space5),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4, Alignment.CenterVertically),
    ) {
        ZIcon(R.drawable.ic_lock, null, tint = Brand, size = 36.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
            Text(
                "ZION Clientes está trancado",
                style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                if (estado.biometriaAtiva) "Digite o PIN de 6 números ou toque na digital." else "Digite o PIN de 6 números.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center,
            )
        }

        // Indicadores dos 6 dígitos + botão vetorial de olho (48dp) para alternar visibilidade.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            modifier = Modifier.semantics(mergeDescendants = false) {
                contentDescription = "${pin.length} de ${PoliticaPin.TAMANHO} números digitados"
            },
        ) {
            Box(Modifier.size(Dimens.TouchMin)) // simetria com o botão de olho à direita
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), verticalAlignment = Alignment.CenterVertically) {
                repeat(PoliticaPin.TAMANHO) { i ->
                    val preenchido = i < pin.length
                    Box(
                        Modifier
                            .size(if (visivel) 32.dp else 18.dp)
                            .clip(if (visivel) RadiusMd else CircleShape)
                            .background(
                                when {
                                    visivel -> Surface0
                                    preenchido -> Brand
                                    else -> Surface0
                                },
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (preenchido) Brand else BorderCard,
                                shape = if (visivel) RadiusMd else CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (visivel && preenchido) {
                            Text(pin[i].toString(), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                    }
                }
            }
            IconButton(onClick = { visivel = !visivel }, Modifier.size(Dimens.TouchMin)) {
                ZIcon(
                    if (visivel) R.drawable.ic_eye_off else R.drawable.ic_eye,
                    if (visivel) "Ocultar o PIN" else "Mostrar o PIN",
                    tint = TextSecondary,
                )
            }
        }

        // Aviso de conferência, erro ou espera crescente.
        val aviso = when {
            ocupado -> "Conferindo..."
            espera > 0 -> "Muitas tentativas seguidas. Aguarde ${formatarEspera(espera)} para tentar de novo."
            else -> mensagem
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
            if (aviso != null) {
                Text(
                    aviso,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ocupado) TextSecondary else DangerText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        // Teclado numérico próprio 3x4: 1-9, [Digital] 0 [Apagar].
        TecladoPin(
            habilitado = tecladoAtivo,
            podeApagar = tecladoAtivo && pin.isNotEmpty(),
            mostrarDigital = estado.biometriaAtiva,
            onDigito = ::digitar,
            onApagar = ::apagarUltimo,
            onLimpar = ::limparTudo,
            onDigital = ::biometria,
        )

        TextButton(onClick = { esqueci = true }, Modifier.heightIn(min = Dimens.TouchMin)) {
            Text("Esqueci o PIN", style = MaterialTheme.typography.labelLarge, color = Action)
        }
    }

    if (esqueci) {
        EsqueciPinDialog(
            onCancelar = { esqueci = false },
            onApagar = {
                if (!vm.apagarTudo()) {
                    esqueci = false
                    mensagem = "O Android não aceitou apagar por aqui. Abra Configurações do Android > Apps > ZION Clientes > Armazenamento > Limpar dados."
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TecladoPin(
    habilitado: Boolean,
    podeApagar: Boolean,
    mostrarDigital: Boolean,
    onDigito: (Char) -> Unit,
    onApagar: () -> Unit,
    onLimpar: () -> Unit,
    onDigital: () -> Unit,
) {
    val linhas = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    val tamanhoTecla = 68.dp

    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3), horizontalAlignment = Alignment.CenterHorizontally) {
        linhas.forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space5)) {
                linha.forEach { d ->
                    TeclaNumero(d, habilitado, tamanhoTecla) { onDigito(d) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space5), verticalAlignment = Alignment.CenterVertically) {
            if (mostrarDigital) {
                Box(
                    Modifier
                        .size(tamanhoTecla)
                        .clip(CircleShape)
                        .background(Surface0)
                        .border(1.5.dp, Brand, CircleShape)
                        .clickable(enabled = habilitado, role = Role.Button, onClickLabel = "Desbloquear com impressão digital", onClick = onDigital)
                        .semantics { contentDescription = "Desbloquear com impressão digital" },
                    contentAlignment = Alignment.Center,
                ) {
                    ZIcon(R.drawable.ic_fingerprint, null, tint = if (habilitado) Brand else TextMuted, size = 30.dp)
                }
            } else {
                Box(Modifier.size(tamanhoTecla))
            }

            TeclaNumero('0', habilitado, tamanhoTecla) { onDigito('0') }

            Box(
                Modifier
                    .size(tamanhoTecla)
                    .clip(CircleShape)
                    .background(if (podeApagar) Surface2 else Surface1)
                    .combinedClickable(
                        enabled = podeApagar,
                        role = Role.Button,
                        onClickLabel = "Apagar último número",
                        onLongClickLabel = "Limpar todos os números",
                        onClick = onApagar,
                        onLongClick = onLimpar,
                    )
                    .semantics { contentDescription = "Apagar último número" },
                contentAlignment = Alignment.Center,
            ) {
                ZIcon(R.drawable.ic_delete, null, tint = if (podeApagar) TextPrimary else TextMuted, size = 26.dp)
            }
        }
    }
}

@Composable
private fun TeclaNumero(digito: Char, habilitado: Boolean, tamanho: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(tamanho)
            .clip(CircleShape)
            .background(if (habilitado) Surface0 else Surface2)
            .border(1.5.dp, BorderCard, CircleShape)
            .clickable(enabled = habilitado, role = Role.Button, onClickLabel = "Digitar $digito", onClick = onClick)
            .semantics { contentDescription = digito.toString() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            digito.toString(),
            style = MaterialTheme.typography.headlineMedium,
            color = if (habilitado) TextPrimary else TextMuted,
        )
    }
}

/** "Esqueci o PIN": sem recuperação. O único caminho é apagar tudo; exige a caixa de ciência e digitar APAGAR. */
@Composable
fun EsqueciPinDialog(onCancelar: () -> Unit, onApagar: () -> Unit) {
    var ciente by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf("") }
    val pronto = ciente && texto.trim().equals("APAGAR", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Surface0,
        title = { Text("Esqueci o PIN", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                Text(
                    "O PIN não tem recuperação, nem pela Systekna. O único caminho é apagar tudo deste aparelho: clientes, modelos de " +
                        "mensagem, imagens e o próprio PIN. O app volta como recém-instalado.",
                    style = MaterialTheme.typography.bodyMedium, color = TextPrimary,
                )
                Text(
                    "Os contatos do celular continuam na agenda e podem ser importados de novo. Clientes cadastrados só no app e modelos " +
                        "criados por você serão perdidos. Isso é o mesmo que Limpar dados do app nas Configurações do Android.",
                    style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin).toggleable(ciente, role = Role.Checkbox, onValueChange = { ciente = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = ciente, onCheckedChange = null)
                    Text("Entendi: vou perder os dados deste aparelho e não dá para desfazer.", Modifier.padding(start = Dimens.Space3), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
                OutlinedTextField(
                    value = texto, onValueChange = { texto = it.take(10) }, label = { Text("Digite APAGAR para confirmar") },
                    singleLine = true, shape = RadiusMd, modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.Field),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onApagar, enabled = pronto, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                Text("Apagar tudo", style = MaterialTheme.typography.labelLarge, color = if (pronto) DangerText else TextSecondary)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Cancelar", style = MaterialTheme.typography.labelLarge) } },
    )
}

/** Mensagem de erro para um resultado que não é Ok (usado pelos diálogos de PIN atual). */
fun erroDe(r: ResultadoPin): String? = mensagemDoResultado(r)
