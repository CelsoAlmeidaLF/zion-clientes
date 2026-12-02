package com.systekna.zion.clientes.ui.seguranca

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusLg
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Rótulo do bloco de Configurações. */
const val ROTULO_PIN_BIOMETRIA = "PIN e biometria"

private enum class Fluxo { NENHUM, DEFINIR, TROCAR, DESLIGAR, TEMPO }

/** Bloco "PIN e biometria" das Configurações (seção Segurança), direto e sem descrições longas. */
@Composable
fun BlocoBloqueio(vm: BloqueioViewModel, activity: FragmentActivity, bio: BiometriaAndroid) {
    val estado by vm.estado.collectAsState()
    var fluxo by remember { mutableStateOf(Fluxo.NENHUM) }
    var disp by remember { mutableStateOf(vm.disponibilidadeBiometria()) }
    var avisoBio by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) { disp = vm.disponibilidadeBiometria(); onPauseOrDispose { } }

    Column(Modifier.fillMaxWidth().background(Surface2, RadiusLg).padding(Dimens.Space4), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            ZIcon(R.drawable.ic_lock, null, tint = TextSecondary)
            Text(ROTULO_PIN_BIOMETRIA, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }

        LinhaSwitch("PIN de acesso", if (estado.ativo) "Ligado" else "Desligado", estado.ativo) { ligar ->
            fluxo = if (ligar) Fluxo.DEFINIR else Fluxo.DESLIGAR
        }

        if (estado.ativo) {
            BotaoContorno("Trocar PIN", onClick = { fluxo = Fluxo.TROCAR }, modifier = Modifier.fillMaxWidth())
            Linha("Trancar depois de", estado.tempoBloqueio.rotulo) { fluxo = Fluxo.TEMPO }

            when (disp) {
                DisponibilidadeBiometria.DISPONIVEL ->
                    LinhaSwitch("Biometria (impressão digital)", if (estado.biometriaAtiva) "Ligado" else "Desligado", estado.biometriaAtiva) { ligar ->
                        avisoBio = null
                        if (!ligar) vm.desativarBiometria()
                        else if (!vm.prepararBiometria()) avisoBio = "Não foi possível preparar a biometria."
                        else pedirBiometria(activity, bio, "Ativar biometria", null) { r ->
                            when (r) {
                                ResultadoBiometria.Ok -> vm.confirmarBiometria()
                                ResultadoBiometria.Cancelado -> vm.desativarBiometria()
                                ResultadoBiometria.Invalidada -> { vm.desativarBiometria(); avisoBio = "A biometria mudou. Tente novamente." }
                                is ResultadoBiometria.Erro -> { vm.desativarBiometria(); avisoBio = r.mensagem }
                            }
                        }
                    }
                DisponibilidadeBiometria.NAO_CADASTRADA ->
                    Text("Cadastre uma impressão digital nas configurações do celular para ativar a biometria.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                DisponibilidadeBiometria.INDISPONIVEL ->
                    Text("Biometria indisponível agora.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                DisponibilidadeBiometria.SEM_SENSOR -> Unit
            }
            if (avisoBio != null) Text(avisoBio!!, style = MaterialTheme.typography.bodySmall, color = DangerText)
        }
    }

    when (fluxo) {
        Fluxo.NENHUM -> Unit
        Fluxo.DEFINIR -> DialogoTecladoPin(
            titulo = "Criar PIN",
            etapas = listOf(
                EtapaPin("Novo PIN", validarPolitica = true),
                EtapaPin("Confirme o PIN"),
            ),
            onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> erroDefinir(vm.ativar(c[0], c[1])) },
            aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.TROCAR -> DialogoTecladoPin(
            titulo = "Trocar PIN",
            etapas = listOf(
                EtapaPin("PIN atual"),
                EtapaPin("Novo PIN", validarPolitica = true),
                EtapaPin("Confirme o novo PIN"),
            ),
            onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> erroDefinir(vm.trocar(c[0], c[1], c[2])) },
            aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.DESLIGAR -> DialogoTecladoPin(
            titulo = "Desligar PIN",
            etapas = listOf(EtapaPin("PIN atual")),
            onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> mensagemDoResultado(vm.desativar(c[0])) },
            aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.TEMPO -> TempoDialog(estado.tempoBloqueio, onEscolher = { vm.definirTempo(it); fluxo = Fluxo.NENHUM }, onCancelar = { fluxo = Fluxo.NENHUM })
    }
}

private fun erroDefinir(r: ResultadoDefinir): String? = when (r) {
    ResultadoDefinir.Ok -> null
    is ResultadoDefinir.Invalido -> r.problema.mensagem
    ResultadoDefinir.Diferentes -> "Os dois PINs não são iguais."
    ResultadoDefinir.Falhou -> "Não foi possível salvar o PIN."
    is ResultadoDefinir.AtualRecusado -> mensagemDoResultado(r.motivo)
}

@Composable
private fun LinhaSwitch(titulo: String, estado: String, ligado: Boolean, onMudar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(ligado, role = Role.Switch, onValueChange = onMudar)
            .semantics { stateDescription = estado },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(estado, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(checked = ligado, onCheckedChange = null)
    }
}

@Composable
private fun Linha(titulo: String, valor: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(false, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(titulo, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(valor, style = MaterialTheme.typography.labelLarge, color = Action)
    }
}

private data class EtapaPin(val titulo: String, val validarPolitica: Boolean = false)

/**
 * Fluxo em tela cheia usando exclusivamente o teclado numérico próprio do app ([TecladoPin]) para criar, trocar ou
 * desligar o PIN. Nunca abre o teclado do sistema nem exibe descrições longas.
 */
@Composable
private fun DialogoTecladoPin(
    titulo: String,
    etapas: List<EtapaPin>,
    onCancelar: () -> Unit,
    aoConfirmar: suspend (List<CharArray>) -> String?,
    aoConcluir: () -> Unit,
) {
    var passo by remember { mutableIntStateOf(0) }
    var coletados by remember { mutableStateOf(List(etapas.size) { "" }) }
    var digitado by remember { mutableStateOf("") }
    var visivel by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()

    fun enviar(listaFinal: List<String>) {
        val chars = listaFinal.map { it.toCharArray() }
        coletados = List(etapas.size) { "" }
        digitado = ""
        ocupado = true
        escopo.launch {
            val e = aoConfirmar(chars)
            ocupado = false
            if (e == null) {
                aoConcluir()
            } else {
                erro = e
                passo = 0
            }
        }
    }

    fun onDigito(d: Char) {
        if (ocupado || digitado.length >= PoliticaPin.TAMANHO) return
        if (erro != null) erro = null
        val novo = digitado + d
        digitado = novo
        if (novo.length < PoliticaPin.TAMANHO) return

        val atual = etapas[passo]
        if (atual.validarPolitica) {
            val chars = novo.toCharArray()
            val problema = PoliticaPin.validar(chars)
            chars.fill('\u0000')
            if (problema != null) {
                digitado = ""
                erro = problema.mensagem
                return
            }
        }

        val atualizados = coletados.toMutableList().also { it[passo] = novo }
        if (passo < etapas.lastIndex) {
            coletados = atualizados
            digitado = ""
            passo += 1
        } else {
            enviar(atualizados)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            coletados = List(etapas.size) { "" }
            digitado = ""
        }
    }

    Dialog(
        onDismissRequest = { if (!ocupado) onCancelar() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        Column(Modifier.fillMaxSize().background(Surface1)) {
            ZionAppBar(
                titulo = titulo,
                sobretitulo = "ZION",
                iconeNavegacao = R.drawable.ic_arrow_left,
                descricaoNavegacao = "Cancelar",
                onNavegar = {
                    if (ocupado) return@ZionAppBar
                    if (passo > 0) {
                        passo -= 1
                        digitado = ""
                        erro = null
                    } else {
                        onCancelar()
                    }
                },
            )
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.Space6, vertical = Dimens.Space5),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.Space4, Alignment.CenterVertically),
            ) {
                val etapa = etapas[passo]
                ZIcon(R.drawable.ic_lock, null, tint = Brand, size = 36.dp)
                Text(
                    etapa.titulo,
                    style = MaterialTheme.typography.titleLarge, color = TextPrimary, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )

                IndicadoresPin(pin = digitado, visivel = visivel, onAlternarVisivel = { visivel = !visivel })

                Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
                    val msg = if (ocupado) "Conferindo..." else erro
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

                TextButton(
                    onClick = onCancelar,
                    enabled = !ocupado,
                    modifier = Modifier.heightIn(min = Dimens.TouchMin),
                ) {
                    Text("Cancelar", style = MaterialTheme.typography.labelLarge, color = Action)
                }
            }
        }
    }
}

@Composable
private fun TempoDialog(atual: TempoBloqueio, onEscolher: (TempoBloqueio) -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Surface0,
        title = { Text("Trancar depois de", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                TempoBloqueio.entries.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin).selectable(t == atual, role = Role.RadioButton, onClick = { onEscolher(t) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = t == atual, onClick = null)
                        Text(t.rotulo, Modifier.padding(start = Dimens.Space3), style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancelar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Fechar", style = MaterialTheme.typography.labelLarge) } },
    )
}
