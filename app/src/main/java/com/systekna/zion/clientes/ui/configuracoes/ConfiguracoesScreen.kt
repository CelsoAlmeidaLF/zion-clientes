package com.systekna.zion.clientes.ui.configuracoes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import com.systekna.zion.clientes.application.ExportarClientes
import com.systekna.zion.clientes.application.ImportarBackupClientes
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.domain.ArquivoExportado
import com.systekna.zion.clientes.domain.ArquivosExportacao
import com.systekna.zion.clientes.domain.FormatoExportacao
import com.systekna.zion.clientes.domain.LinhaWhatsApp
import com.systekna.zion.clientes.ui.envio.EnvioDialogos
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.TextMuted
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.systekna.zion.clientes.domain.SobreApp
import com.systekna.zion.clientes.domain.VersaoApp
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.BorderCard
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
 * padrão), Contatos (importar contatos, exportar CSV/JSON/Excel e importar backup), Diagnóstico (registro de erros),
 * Atualização e Sobre.
 */
@Composable
fun ConfiguracoesScreen(
    versao: VersaoApp, bloqueio: BloqueioViewModel, activity: FragmentActivity, biometria: BiometriaAndroid,
    navegador: AbridorLink, envio: EnvioViewModel,
    exportarClientes: ExportarClientes, importarBackup: ImportarBackupClientes, arquivosExportacao: ArquivosExportacao,
    reportar: ReportarErro, onModelos: () -> Unit, onImportar: () -> Unit, onDiagnostico: () -> Unit, onVoltar: () -> Unit,
) {
    val whatsApp by envio.whatsApp.collectAsStateWithLifecycle()
    // Relê os WhatsApp instalados sempre que a tela volta ao primeiro plano (a pessoa pode ter instalado um agora).
    LifecycleResumeEffect(Unit) { envio.atualizarWhatsApp(); onPauseOrDispose { } }

    val escopo = rememberCoroutineScope()
    var semNavegador by remember { mutableStateOf(false) }
    var dialogoExportar by remember { mutableStateOf(false) }
    var arquivoPendente by remember { mutableStateOf<ArquivoExportado?>(null) }
    var avisoContatos by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (mensagem, ehErro)

    fun salvarEmUri(uri: android.net.Uri?) {
        val pendente = arquivoPendente
        arquivoPendente = null
        if (uri == null) return
        if (pendente == null) {
            // O arquivo gerado se perdeu (o app foi trancado ou recriado com o seletor aberto): nada foi gravado.
            avisoContatos = "A exportação foi interrompida. Exporte de novo." to true
            return
        }
        escopo.launch {
            // Qualquer falha de E/S (sem espaço, permissão do destino, provedor de arquivos) vira "Algo deu errado".
            val ok = reportar.protegido("Exportar clientes", "Não foi possível salvar o arquivo.", aoFalhar = {
                avisoContatos = "Não foi possível gravar o arquivo escolhido." to true
            }) { arquivosExportacao.gravar(uri.toString(), pendente.bytes) } ?: return@launch
            avisoContatos = if (ok) {
                val n = pendente.totalClientes
                "$n ${if (n == 1) "cliente exportado" else "clientes exportados"} em ${pendente.nomeSugerido}." to false
            } else {
                "Não foi possível gravar o arquivo escolhido." to true
            }
        }
    }

    val salvarXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FormatoExportacao.XLSX.mimeType), ::salvarEmUri)
    val salvarCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FormatoExportacao.CSV.mimeType), ::salvarEmUri)
    val salvarJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FormatoExportacao.JSON.mimeType), ::salvarEmUri)

    val abrirBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        escopo.launch {
            reportar.protegido("Backup local", "Não foi possível importar o backup.", aoFalhar = {
                avisoContatos = "Não foi possível importar o backup." to true
            }) {
                val texto = arquivosExportacao.lerTexto(uri.toString())
                if (texto == null) {
                    avisoContatos = "Não foi possível ler o arquivo (verifique se é JSON ou CSV até 10 MB)." to true
                    return@protegido
                }
                val r = importarBackup(texto)
                avisoContatos = if (r.importados == 0 && r.jaExistiam == 0 && r.ignorados == 0) {
                    "Nenhum cliente encontrado no arquivo escolhido." to true
                } else {
                    "Backup importado: ${r.importados} novos, ${r.jaExistiam} já existiam, ${r.ignorados} ignorados." to false
                }
            }
        }
    }

    fun iniciarExportacao(formato: FormatoExportacao) {
        dialogoExportar = false
        escopo.launch {
            // Gerar o arquivo (banco + planilha) e abrir o seletor de destino: qualquer exceção aqui fechava o app.
            reportar.protegido("Exportar clientes (${formato.extensao})", "Não foi possível exportar os clientes.", aoFalhar = {
                arquivoPendente = null
                avisoContatos = "Não foi possível exportar os clientes." to true
            }) {
                val gerado = exportarClientes(formato)
                if (gerado.totalClientes == 0) {
                    avisoContatos = "Ainda não há clientes cadastrados para exportar." to true
                    return@protegido
                }
                arquivoPendente = gerado
                when (formato) {
                    FormatoExportacao.XLSX -> salvarXlsx.launch(gerado.nomeSugerido)
                    FormatoExportacao.CSV -> salvarCsv.launch(gerado.nomeSugerido)
                    FormatoExportacao.JSON -> salvarJson.launch(gerado.nomeSugerido)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar("Configurações", "ZION", R.drawable.ic_arrow_left, onNavegar = onVoltar)
        ConteudoResponsivo(Dimens.MaxConfig, Modifier.weight(1f)) {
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
                LinhaConfig(R.drawable.ic_file_text, "Exportar clientes (CSV, JSON ou Excel)", "Salva sua lista no aparelho sem usar internet", onClick = { avisoContatos = null; dialogoExportar = true })
                LinhaConfig(R.drawable.ic_download, "Importar backup (JSON ou CSV)", "Restaura clientes exportados sem duplicar", onClick = {
                    avisoContatos = null
                    abrirBackup.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain"))
                })
                avisoContatos?.let { (msg, erro) ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = if (erro) DangerText else TextPrimary)
                }
            }

            Secao("Diagnóstico", R.drawable.ic_bug) {
                LinhaConfig(R.drawable.ic_bug, "Registro de erros", "Erros do app, para copiar ou enviar ao suporte", onDiagnostico)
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
            }
        }
        }
    }

    if (dialogoExportar) {
        AlertDialog(
            onDismissRequest = { dialogoExportar = false },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            containerColor = Surface0,
            title = { Text("Exportar clientes", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                    Text("Escolha o formato do arquivo:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    FormatoExportacao.entries.forEach { formato ->
                        BotaoContorno(formato.rotulo, onClick = { iniciarExportacao(formato) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogoExportar = false }, Modifier.heightIn(min = Dimens.TouchMin)) {
                    Text("Cancelar", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }
            },
        )
    }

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
