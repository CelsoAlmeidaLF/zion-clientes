package com.systekna.zion.clientes.ui.configuracoes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import com.systekna.zion.clientes.domain.LinhaWhatsApp
import com.systekna.zion.clientes.ui.envio.EnvioDialogos
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.TextMuted
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.AbridorLink
import androidx.fragment.app.FragmentActivity
import com.systekna.zion.clientes.infrastructure.seguranca.BiometriaAndroid
import com.systekna.zion.clientes.ui.seguranca.BlocoBloqueio
import com.systekna.zion.clientes.ui.seguranca.BloqueioViewModel
import com.systekna.zion.clientes.domain.PaginaAtualizacao
import com.systekna.zion.clientes.domain.RegistroErros
import com.systekna.zion.clientes.domain.SobreApp
import com.systekna.zion.clientes.domain.VersaoApp
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.BorderDefault
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusLg
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * Tela Configurações, o lugar de TODO ajuste do app. Seções, nesta ordem: Segurança, Mensagens (modelos e WhatsApp
 * padrão), Contatos (importar; exportar em breve), Atualização e Sobre.
 */
@Composable
fun ConfiguracoesScreen(
    versao: VersaoApp, bloqueio: BloqueioViewModel, activity: FragmentActivity, biometria: BiometriaAndroid,
    navegador: AbridorLink, envio: EnvioViewModel, erros: RegistroErros, onModelos: () -> Unit, onImportar: () -> Unit, onVoltar: () -> Unit,
) {
    val whatsApp by envio.whatsApp.collectAsStateWithLifecycle()
    // Relê os WhatsApp instalados sempre que a tela volta ao primeiro plano (a pessoa pode ter instalado um agora).
    LifecycleResumeEffect(Unit) { envio.atualizarWhatsApp(); onPauseOrDispose { } }

    var semNavegador by remember { mutableStateOf(false) }
    // Relatório da última falha registrada (null = sem registro). Lido uma vez ao abrir a tela.
    var relatorioFalha by remember { mutableStateOf(erros.listar().firstOrNull()?.texto()) }
    var falhaAberta by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar("Configurações", "ZION", R.drawable.ic_arrow_left, onNavegar = onVoltar)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space5),
        ) {
            Secao("Segurança", R.drawable.ic_shield_check) {
                BlocoBloqueio(bloqueio, activity, biometria)
            }

            Secao("Mensagens", R.drawable.ic_message_circle) {
                LinhaConfig(R.drawable.ic_file_text, "Modelos de mensagem", "Criar, editar e excluir os textos prontos do WhatsApp", onModelos)
                BlocoWhatsApp(
                    LinhaWhatsApp.de(whatsApp.instalados, whatsApp.preferido), escolhido = whatsApp.preferido != null,
                    onEscolher = envio::trocarWhatsApp, onPerguntarDeNovo = envio::perguntarDeNovo,
                )
            }

            Secao("Contatos", R.drawable.ic_users) {
                LinhaConfig(R.drawable.ic_download, "Importar contatos do celular", "Traz nome, celular e aniversário da agenda; não duplica", onImportar)
                LinhaConfig(R.drawable.ic_users, "Exportar clientes (CSV, JSON ou Excel): em breve", "Ainda não disponível", onClick = null)
            }

            Secao("Atualização", R.drawable.ic_download) {
                Text(versao.texto(), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(PaginaAtualizacao.EXPLICACAO, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                BotaoContorno(
                    "Procurar atualização",
                    onClick = { semNavegador = !navegador.abrir(PaginaAtualizacao.URL) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "O navegador abre a página de download; o app continua sem acesso à internet.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
                if (semNavegador) {
                    Text(
                        "Não encontrei um navegador neste celular. Abra no navegador: ${PaginaAtualizacao.URL}",
                        style = MaterialTheme.typography.bodyMedium, color = DangerText,
                        modifier = Modifier.semantics { contentDescription = "Erro: nenhum navegador encontrado" },
                    )
                }
            }

            Secao("Sobre", R.drawable.ic_info) {
                Text("${SobreApp.NOME}, ${versao.texto().replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(SobreApp.DESCRICAO, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text(SobreApp.CREDITO, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Rotulo("Privacidade")
                Text(SobreApp.PRIVACIDADE, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                relatorioFalha?.let { texto ->
                    BlocoFalha(
                        texto = texto, onVer = { falhaAberta = true },
                        onApagar = { erros.apagarTudo(); relatorioFalha = null; falhaAberta = false },
                    )
                }
            }
        }
    }

    relatorioFalha?.let { texto -> if (falhaAberta) FalhaDialog(texto, onFechar = { falhaAberta = false }) }
    EnvioDialogos(envio)
}

/** Linha de configuração com ícone, título e explicação; alvo de 48 dp. [onClick] nulo = desabilitada ("em breve"). */
@Composable
private fun LinhaConfig(icone: Int, titulo: String, detalhe: String, onClick: (() -> Unit)?) {
    val habilitada = onClick != null
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.TouchMin)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics { disabled() })
            .padding(vertical = Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        ZIcon(icone, null, tint = if (habilitada) Action else TextMuted)
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = if (habilitada) TextPrimary else TextMuted)
            Text(detalhe, style = MaterialTheme.typography.bodySmall, color = if (habilitada) TextSecondary else TextMuted)
        }
    }
}

/** "WhatsApp padrão": mostra a escolha atual; com os dois instalados, deixa trocar ou voltar a perguntar. */
@Composable
private fun BlocoWhatsApp(linha: LinhaWhatsApp, escolhido: Boolean, onEscolher: () -> Unit, onPerguntarDeNovo: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Dimens.Space2), verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
            ZIcon(R.drawable.ic_message_circle, null, tint = Action)
            Text("WhatsApp padrão", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        Text(linha.texto, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        if (linha.podeEscolher) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), modifier = Modifier.fillMaxWidth()) {
                BotaoContorno(if (escolhido) "Trocar" else "Escolher", onEscolher, Modifier.weight(1f))
                if (linha.podePerguntarDeNovo) BotaoContorno("Perguntar de novo", onPerguntarDeNovo, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Secao(titulo: String, icone: Int, conteudo: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Surface0, RadiusLg).border(1.dp, BorderCard, RadiusLg).padding(Dimens.Space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), modifier = Modifier.semantics { heading() }) {
            ZIcon(icone, null, tint = Brand)
            Text(titulo, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        }
        conteudo()
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.padding(top = Dimens.Space2).semantics { heading() })
}

/**
 * "O app fechou da última vez": aparece em Sobre só quando existe um relatório de falha guardado. Sem internet e sem
 * envio: a pessoa vê, copia para mandar a quem dá o suporte (o texto não leva nome nem telefone de cliente) ou apaga.
 */
@Composable
private fun BlocoFalha(texto: String, onVer: () -> Unit, onApagar: () -> Unit) {
    val contexto = LocalContext.current
    var copiado by remember { mutableStateOf<Boolean?>(null) }
    Rotulo("O app fechou da última vez")
    Text(
        "Se o ZION Clientes fechou sozinho, o app guardou aqui o registro técnico do erro. Ele não leva nomes nem telefones " +
            "de clientes e não foi enviado a ninguém. Se quiser ajuda, copie e mande a quem faz o suporte.",
        style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), modifier = Modifier.fillMaxWidth()) {
        BotaoContorno("Ver detalhes", onVer, Modifier.weight(1f))
        BotaoContorno("Copiar", { copiado = copiarParaAreaDeTransferencia(contexto, texto) }, Modifier.weight(1f))
        BotaoContorno("Apagar", onApagar, Modifier.weight(1f))
    }
    when (copiado) {
        true -> Text("Copiado. Cole numa conversa para enviar.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        false -> Text("Não consegui copiar. Use Ver detalhes e copie o texto de lá.", style = MaterialTheme.typography.bodySmall, color = DangerText)
        null -> Unit
    }
}

private fun copiarParaAreaDeTransferencia(contexto: Context, texto: String): Boolean = try {
    val gerente = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    gerente.setPrimaryClip(ClipData.newPlainText("Registro de falha do ZION Clientes", texto))
    true
} catch (_: RuntimeException) {
    false
}

@Composable
private fun FalhaDialog(texto: String, onFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFechar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Registro da falha", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).border(1.dp, BorderDefault, RadiusLg).padding(Dimens.Space3)) {
                Text(texto, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        },
        confirmButton = { TextButton(onClick = onFechar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Fechar", style = MaterialTheme.typography.labelLarge) } },
    )
}
