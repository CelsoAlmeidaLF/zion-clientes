package com.systekna.zion.clientes.ui.seguranca

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private enum class EtapaInicial { CRIAR, CONFIRMAR, DIGITAL }

/**
 * Configuração obrigatória do PIN no primeiro uso do app, direto no teclado numérico próprio ([TecladoPin]),
 * sem textos explicativos longos, seguida da ativação da biometria por impressão digital quando disponível.
 */
@Composable
fun TelaConfigurarPinInicial(
    vm: BloqueioViewModel,
    activity: FragmentActivity,
    bio: BiometriaAndroid,
    onConcluir: () -> Unit,
) {
    val escopo = rememberCoroutineScope()
    var etapa by remember { mutableStateOf(EtapaInicial.CRIAR) }
    var primeiroPin by remember { mutableStateOf("") }
    var digitado by remember { mutableStateOf("") }
    var visivel by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        activity.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            primeiroPin = ""
            digitado = ""
            if (!vm.estado.value.ativo) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    BackHandler {
        when (etapa) {
            EtapaInicial.CRIAR -> activity.moveTaskToBack(true)
            EtapaInicial.CONFIRMAR -> { digitado = ""; primeiroPin = ""; erro = null; etapa = EtapaInicial.CRIAR }
            EtapaInicial.DIGITAL -> onConcluir()
        }
    }

    fun confirmarPin(confirmacao: String) {
        if (ocupado) return
        val p1 = primeiroPin.toCharArray()
        val p2 = confirmacao.toCharArray()
        digitado = ""
        ocupado = true
        escopo.launch {
            val r = vm.ativar(p1, p2)
            ocupado = false
            when (r) {
                ResultadoDefinir.Ok -> {
                    primeiroPin = ""
                    erro = null
                    if (vm.disponibilidadeBiometria() == DisponibilidadeBiometria.DISPONIVEL) {
                        etapa = EtapaInicial.DIGITAL
                    } else {
                        onConcluir()
                    }
                }
                ResultadoDefinir.Diferentes -> erro = "Os dois PINs não são iguais."
                is ResultadoDefinir.Invalido -> {
                    primeiroPin = ""
                    erro = r.problema.mensagem
                    etapa = EtapaInicial.CRIAR
                }
                ResultadoDefinir.Falhou -> erro = "Não foi possível salvar o PIN."
                is ResultadoDefinir.AtualRecusado -> erro = mensagemDoResultado(r.motivo)
            }
        }
    }

    fun onDigito(d: Char) {
        if (ocupado || digitado.length >= PoliticaPin.TAMANHO) return
        if (erro != null) erro = null
        val novo = digitado + d
        digitado = novo
        if (novo.length < PoliticaPin.TAMANHO) return

        when (etapa) {
            EtapaInicial.CRIAR -> {
                val chars = novo.toCharArray()
                val problema = PoliticaPin.validar(chars)
                chars.fill('\u0000')
                if (problema != null) {
                    digitado = ""
                    erro = problema.mensagem
                } else {
                    primeiroPin = novo
                    digitado = ""
                    etapa = EtapaInicial.CONFIRMAR
                }
            }
            EtapaInicial.CONFIRMAR -> confirmarPin(novo)
            EtapaInicial.DIGITAL -> Unit
        }
    }

    Box(
        Modifier.fillMaxSize().background(Surface1).pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center,
    ) {
    Column(
        Modifier.fillMaxWidth().widthIn(max = Dimens.MaxPin).verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.Space6, vertical = Dimens.Space5),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.Space4, Alignment.CenterVertically),
    ) {
        when (etapa) {
            EtapaInicial.CRIAR, EtapaInicial.CONFIRMAR -> {
                val criando = etapa == EtapaInicial.CRIAR
                ZIcon(R.drawable.ic_lock, null, tint = Brand, size = 36.dp)
                Text(
                    if (criando) "Crie seu PIN" else "Confirme o PIN",
                    style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )

                IndicadoresPin(pin = digitado, visivel = visivel, onAlternarVisivel = { visivel = !visivel })

                Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
                    val msg = if (ocupado) "Salvando..." else erro
                    if (msg != null) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ocupado) TextSecondary else DangerText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }

                TecladoPin(
                    habilitado = !ocupado,
                    podeApagar = !ocupado && digitado.isNotEmpty(),
                    mostrarDigital = false,
                    onDigito = ::onDigito,
                    onApagar = { if (!ocupado && digitado.isNotEmpty()) digitado = digitado.dropLast(1) },
                    onLimpar = { if (!ocupado && digitado.isNotEmpty()) digitado = "" },
                )

                if (!criando) {
                    TextButton(
                        onClick = { primeiroPin = ""; digitado = ""; erro = null; etapa = EtapaInicial.CRIAR },
                        enabled = !ocupado,
                        modifier = Modifier.heightIn(min = Dimens.TouchMin),
                    ) {
                        Text("Voltar", style = MaterialTheme.typography.labelLarge, color = Action)
                    }
                }
            }

            EtapaInicial.DIGITAL -> {
                ZIcon(R.drawable.ic_fingerprint, null, tint = Brand, size = 56.dp)
                Text(
                    "Ativar biometria?",
                    style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                if (erro != null) {
                    Text(
                        erro!!,
                        style = MaterialTheme.typography.bodyMedium, color = DangerText, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                BotaoAcao(
                    "Usar impressão digital",
                    onClick = {
                        erro = null
                        if (!vm.prepararBiometria()) {
                            erro = "Não foi possível preparar a biometria."
                        } else {
                            pedirBiometria(activity, bio, "Ativar biometria", null) { r ->
                                when (r) {
                                    ResultadoBiometria.Ok -> { vm.confirmarBiometria(); onConcluir() }
                                    ResultadoBiometria.Cancelado -> vm.desativarBiometria()
                                    ResultadoBiometria.Invalidada -> { vm.desativarBiometria(); erro = "A biometria mudou. Tente novamente." }
                                    is ResultadoBiometria.Erro -> { vm.desativarBiometria(); erro = r.mensagem }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                BotaoContorno("Agora não", onClick = onConcluir, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    }
}
