package com.systekna.zion.clientes.ui.seguranca

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.application.ResultadoPin
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusLg
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** Rótulo do bloco de Configurações. */
const val ROTULO_PIN_BIOMETRIA = "PIN de acesso e biometria"

/** O que o PIN é, honestamente: tranca de tela, não cifra os dados. Texto único, usado na tela e testado. */
const val AVISO_TRANCA_DE_TELA =
    "O PIN é uma tranca de tela: impede que outra pessoa abra o app neste celular. Ele não cifra os dados dos clientes."

private enum class Fluxo { NENHUM, EXPLICACAO, DEFINIR, TROCAR, DESLIGAR, TEMPO }

/** Bloco "PIN de acesso e biometria" das Configurações (seção Segurança). */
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
        Text(AVISO_TRANCA_DE_TELA, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

        LinhaSwitch("PIN de acesso", if (estado.ativo) "Ligado" else "Desligado", estado.ativo) { ligar ->
            fluxo = if (ligar) Fluxo.EXPLICACAO else Fluxo.DESLIGAR
        }

        if (estado.ativo) {
            BotaoContorno("Trocar o PIN", onClick = { fluxo = Fluxo.TROCAR }, modifier = Modifier.fillMaxWidth())
            Linha("Trancar depois de", estado.tempoBloqueio.rotulo) { fluxo = Fluxo.TEMPO }

            when (disp) {
                DisponibilidadeBiometria.DISPONIVEL ->
                    LinhaSwitch("Usar digital ou rosto como atalho", if (estado.biometriaAtiva) "Ligado" else "Desligado", estado.biometriaAtiva) { ligar ->
                        avisoBio = null
                        if (!ligar) vm.desativarBiometria()
                        else if (!vm.prepararBiometria()) avisoBio = "Não foi possível preparar a biometria neste aparelho."
                        else pedirBiometria(activity, bio, "Ligar a biometria", "Confirme com sua digital ou rosto") { r ->
                            when (r) {
                                ResultadoBiometria.Ok -> vm.confirmarBiometria()
                                ResultadoBiometria.Cancelado -> vm.desativarBiometria()
                                ResultadoBiometria.Invalidada -> { vm.desativarBiometria(); avisoBio = "A biometria do aparelho mudou. Tente ligar de novo." }
                                is ResultadoBiometria.Erro -> { vm.desativarBiometria(); avisoBio = r.mensagem }
                            }
                        }
                    }
                DisponibilidadeBiometria.NAO_CADASTRADA ->
                    Text("Para usar digital ou rosto, cadastre uma biometria forte nas configurações de segurança do aparelho e volte aqui.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                DisponibilidadeBiometria.INDISPONIVEL ->
                    Text("A biometria está indisponível agora. Tente mais tarde; o PIN continua funcionando.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                DisponibilidadeBiometria.SEM_SENSOR -> Unit // sem sensor forte: a opção some
            }
            if (avisoBio != null) Text(avisoBio!!, style = MaterialTheme.typography.bodySmall, color = com.systekna.zion.clientes.ui.theme.DangerText)
            Text(
                "A biometria é só um atalho: o PIN continua sempre disponível e é exigido para trocar ou desligar. Só vale biometria forte " +
                    "(digital ou rosto de classe 3); o desbloqueio facial simples de muitos aparelhos não conta. Se alguém cadastrar outra " +
                    "digital no celular, a biometria do app é desligada por segurança.",
                style = MaterialTheme.typography.bodySmall, color = TextSecondary,
            )
            Text(
                "Com o PIN ligado, o conteúdo do app fica oculto na lista de apps recentes e as capturas de tela ficam bloqueadas.",
                style = MaterialTheme.typography.bodySmall, color = TextSecondary,
            )
        }
    }

    when (fluxo) {
        Fluxo.NENHUM -> Unit
        Fluxo.EXPLICACAO -> ExplicacaoPinDialog(onContinuar = { fluxo = Fluxo.DEFINIR }, onCancelar = { fluxo = Fluxo.NENHUM })
        Fluxo.DEFINIR -> DialogoPin(
            titulo = "Criar o PIN", texto = "Escolha 6 números. Anote em lugar seguro: não há como recuperar.",
            rotulos = listOf("Novo PIN", "Repita o PIN"), confirmar = "Ligar o PIN", onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> erroDefinir(vm.ativar(c[0], c[1])) }, aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.TROCAR -> DialogoPin(
            titulo = "Trocar o PIN", texto = "Digite o PIN atual e escolha o novo.",
            rotulos = listOf("PIN atual", "Novo PIN", "Repita o novo PIN"), confirmar = "Trocar", onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> erroDefinir(vm.trocar(c[0], c[1], c[2])) }, aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.DESLIGAR -> DialogoPin(
            titulo = "Desligar o PIN", texto = "Digite o PIN atual. O app deixa de pedir PIN e a biometria é desligada; seus clientes não mudam.",
            rotulos = listOf("PIN atual"), confirmar = "Desligar", onCancelar = { fluxo = Fluxo.NENHUM },
            aoConfirmar = { c -> mensagemDoResultado(vm.desativar(c[0])) }, aoConcluir = { fluxo = Fluxo.NENHUM },
        )
        Fluxo.TEMPO -> TempoDialog(estado.tempoBloqueio, onEscolher = { vm.definirTempo(it); fluxo = Fluxo.NENHUM }, onCancelar = { fluxo = Fluxo.NENHUM })
    }
}

private fun erroDefinir(r: ResultadoDefinir): String? = when (r) {
    ResultadoDefinir.Ok -> null
    is ResultadoDefinir.Invalido -> r.problema.mensagem
    ResultadoDefinir.Diferentes -> "Os dois PINs não são iguais."
    ResultadoDefinir.Falhou -> "Não foi possível guardar o PIN neste aparelho. Tente de novo."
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
        Text(valor, style = MaterialTheme.typography.labelLarge, color = com.systekna.zion.clientes.ui.theme.Action)
    }
}

/** Tela explicativa antes de ligar: linguagem simples e caixa "Entendi" obrigatória (só um OK não basta). */
@Composable
private fun ExplicacaoPinDialog(onContinuar: () -> Unit, onCancelar: () -> Unit) {
    var entendi by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancelar, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Surface0,
        title = { Text("Antes de ligar o PIN", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                Topico("O que o PIN protege", "Outra pessoa abrir o ZION Clientes neste celular: com o celular na mão dela, esquecido na mesa ou emprestado. O conteúdo também fica oculto na lista de apps recentes e as capturas de tela ficam bloqueadas.")
                Topico("O que o PIN não protege", "Ele não cifra os dados. Quem tiver conhecimento técnico e acesso ao armazenamento do aparelho pode ler a lista de clientes sem passar pelo PIN. Para celular perdido ou roubado, o que protege é a senha de tela do próprio celular com a criptografia do Android.")
                Topico("Se você esquecer o PIN", "Não existe recuperação, nem pela Systekna. O único caminho é apagar todos os dados do app (\"Esqueci o PIN\" na tela de bloqueio, ou Limpar dados nas Configurações do Android): os clientes cadastrados só no app e os modelos de mensagem são perdidos. Os contatos do celular continuam na agenda e podem ser importados de novo.")
                Topico("Digital ou rosto", "Se o aparelho tiver biometria forte, você pode usá-la como atalho. O PIN continua sendo a alternativa e é exigido para trocar ou desligar.")
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin).toggleable(entendi, role = Role.Checkbox, onValueChange = { entendi = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = entendi, onCheckedChange = null)
                    Text("Entendi: o PIN só tranca a tela, não cifra os dados, e se eu esquecer terei que apagar tudo.", Modifier.padding(start = Dimens.Space3), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
        },
        confirmButton = { TextButton(onClick = onContinuar, enabled = entendi, modifier = Modifier.heightIn(min = Dimens.TouchMin)) { Text("Continuar", style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = onCancelar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Cancelar", style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
private fun Topico(titulo: String, texto: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        Text(titulo, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

/**
 * Diálogo com 1 a 3 campos de PIN. [aoConfirmar] devolve a mensagem de erro (null = deu certo e [aoConcluir] fecha).
 * Os PINs digitados viram CharArray só na hora de enviar; o texto some do estado em seguida.
 */
@Composable
private fun DialogoPin(
    titulo: String, texto: String, rotulos: List<String>, confirmar: String,
    onCancelar: () -> Unit, aoConfirmar: suspend (List<CharArray>) -> String?, aoConcluir: () -> Unit,
) {
    val valores = remember { mutableStateOf(List(rotulos.size) { "" }) }
    var erro by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    fun enviar() {
        if (ocupado || valores.value.any { it.length != PoliticaPin.TAMANHO }) return
        val chars = valores.value.map { it.toCharArray() }
        valores.value = List(rotulos.size) { "" }
        ocupado = true
        escopo.launch {
            val e = aoConfirmar(chars)
            ocupado = false
            if (e == null) aoConcluir() else erro = e
        }
    }
    AlertDialog(
        onDismissRequest = { if (!ocupado) onCancelar() }, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Surface0,
        title = { Text(titulo, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text(texto, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                rotulos.forEachIndexed { i, r ->
                    CampoPin(
                        valor = valores.value[i], onValor = { novo -> valores.value = valores.value.toMutableList().also { it[i] = novo }; erro = null },
                        rotulo = r, enabled = !ocupado, ultimoCampo = i == rotulos.lastIndex, onConfirmar = ::enviar, focar = i == 0,
                    )
                }
                if (erro != null) Text(erro!!, style = MaterialTheme.typography.bodyMedium, color = com.systekna.zion.clientes.ui.theme.DangerText,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            }
        },
        confirmButton = {
            TextButton(onClick = ::enviar, enabled = !ocupado && valores.value.all { it.length == PoliticaPin.TAMANHO }, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                Text(if (ocupado) "Conferindo..." else confirmar, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar, enabled = !ocupado, modifier = Modifier.heightIn(min = Dimens.TouchMin)) { Text("Cancelar", style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
private fun TempoDialog(atual: TempoBloqueio, onEscolher: (TempoBloqueio) -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), containerColor = Surface0,
        title = { Text("Trancar depois de", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text("Tempo com o app em segundo plano antes de pedir o PIN de novo. Ao abrir o app do zero ele sempre pede.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
