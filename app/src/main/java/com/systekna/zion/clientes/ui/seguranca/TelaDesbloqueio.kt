package com.systekna.zion.clientes.ui.seguranca

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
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
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Tela de desbloqueio, por cima do NavHost enquanto [BloqueioViewModel.bloqueado]. Opaca e consome toques; o voltar
 * manda o app para o fundo (não navega por baixo). A navegação e a fila de envio ficam intactas por baixo.
 */
@Composable
fun TelaDesbloqueio(vm: BloqueioViewModel, activity: FragmentActivity, bio: BiometriaAndroid) {
    val estado by vm.estado.collectAsState()
    val espera by vm.esperaMs.collectAsState()
    val escopo = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var esqueci by remember { mutableStateOf(false) }
    var promptAberto by remember { mutableStateOf(false) }

    BackHandler { activity.moveTaskToBack(true) }

    fun biometria() {
        if (promptAberto || !estado.biometriaAtiva) return
        promptAberto = true
        pedirBiometria(activity, bio, "Desbloquear o ZION Clientes", "Digital ou rosto, ou use o PIN") { r ->
            promptAberto = false
            when (r) {
                ResultadoBiometria.Ok -> if (!vm.desbloquearComBiometria()) mensagem = "A biometria não está ligada. Use o PIN."
                ResultadoBiometria.Cancelado -> Unit
                ResultadoBiometria.Invalidada -> {
                    vm.desativarBiometria()
                    mensagem = "A biometria do aparelho mudou. Por segurança, entre com o PIN e ligue a biometria de novo em Configurações."
                }
                is ResultadoBiometria.Erro -> mensagem = r.mensagem
            }
        }
    }

    // Ao aparecer (e ao voltar do segundo plano ainda trancado), oferece a biometria uma vez; o botão fica sempre.
    LifecycleResumeEffect(estado.biometriaAtiva) {
        if (estado.biometriaAtiva) biometria()
        onPauseOrDispose { }
    }

    fun enviar() {
        if (ocupado || pin.length != PoliticaPin.TAMANHO || espera > 0) return
        val digitado = pin.toCharArray()
        pin = ""
        ocupado = true
        escopo.launch {
            val r = vm.desbloquear(digitado)
            mensagem = mensagemDoResultado(r)
            ocupado = false
        }
    }

    Column(
        Modifier.fillMaxSize().background(Surface1).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars).imePadding().verticalScroll(rememberScrollState())
            .padding(Dimens.Space7),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Dimens.Space5, Alignment.CenterVertically),
    ) {
        ZIcon(R.drawable.ic_lock, null, tint = Brand, size = 40.dp)
        Text("ZION Clientes está trancado", style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() })
        Text("Digite o PIN de 6 números.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center)

        CampoPin(
            valor = pin, onValor = { pin = it; if (mensagem != null && espera <= 0) mensagem = null },
            rotulo = "PIN", enabled = !ocupado && espera <= 0, onConfirmar = ::enviar, focar = !estado.biometriaAtiva,
        )

        val aviso = if (espera > 0) "Muitas tentativas seguidas. Aguarde ${formatarEspera(espera)} para tentar de novo." else mensagem
        if (aviso != null) {
            Text(aviso, style = MaterialTheme.typography.bodyMedium, color = DangerText, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
        }

        BotaoAcao(if (ocupado) "Conferindo..." else "Desbloquear", onClick = ::enviar, modifier = Modifier.fillMaxWidth(),
            enabled = !ocupado && pin.length == PoliticaPin.TAMANHO && espera <= 0)
        if (estado.biometriaAtiva) {
            BotaoContorno("Usar digital ou rosto", onClick = ::biometria, modifier = Modifier.fillMaxWidth())
        }
        TextButton(onClick = { esqueci = true }, Modifier.heightIn(min = Dimens.TouchMin)) {
            Text("Esqueci o PIN", style = MaterialTheme.typography.labelLarge)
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
