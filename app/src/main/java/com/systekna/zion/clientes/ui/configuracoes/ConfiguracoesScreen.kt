package com.systekna.zion.clientes.ui.configuracoes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.AbridorLink
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.PaginaAtualizacao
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

/** Rótulo do bloco reservado (também usado pelo Pedro ao habilitá-lo na parte 2). */
const val ROTULO_BLOQUEIO = "Bloqueio do app (PIN e biometria)"

/** Tela Configurações: seções Segurança, Atualização e Sobre. */
@Composable
fun ConfiguracoesScreen(versao: VersaoApp, estadoBloqueio: EstadoBloqueio, navegador: AbridorLink, onVoltar: () -> Unit) {
    var semNavegador by remember { mutableStateOf(false) }
    var licencaAberta by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar("Configurações", "ZION", R.drawable.ic_arrow_left, onNavegar = onVoltar)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space5),
        ) {
            Secao("Segurança", R.drawable.ic_shield_check) {
                BlocoBloqueioReservado(estadoBloqueio)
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
                Rotulo("Novidades da versão ${SobreApp.VERSAO_NOVIDADES}")
                SobreApp.NOVIDADES.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
                Rotulo("Licença da fonte")
                Text(SobreApp.FONTE, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                BotaoContorno("Ver licença (OFL)", onClick = { licencaAberta = true }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (licencaAberta) LicencaDialog(onFechar = { licencaAberta = false })
}

/**
 * Ponto de extensão visual do Pedro: bloco desabilitado do bloqueio por PIN/biometria.
 * PEDRO: ao implementar, trocar "Em breve" por controles reais (ativar, definir/alterar PIN, biometria, tempo) ligados a
 * [EstadoBloqueio], [com.systekna.zion.clientes.domain.ServicoPin] e [com.systekna.zion.clientes.domain.BloqueioRepositorio].
 */
@Composable
private fun BlocoBloqueioReservado(estado: EstadoBloqueio) {
    val resumo = if (estado.ativo) "Ativo" else "Desligado"
    Row(
        Modifier.fillMaxWidth().background(Surface2, RadiusLg).heightIn(min = Dimens.TouchMin * 2).padding(Dimens.Space4)
            .semantics(mergeDescendants = true) {
                disabled()
                stateDescription = "Indisponível nesta versão. $resumo"
            },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
    ) {
        ZIcon(R.drawable.ic_lock, null, tint = TextSecondary)
        Column(Modifier.weight(1f)) {
            Text(ROTULO_BLOQUEIO, style = MaterialTheme.typography.titleMedium, color = TextSecondary)
            Text("Em breve. $resumo.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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

/** Texto integral da OFL 1.1 (res/raw/ofl_nunito_sans.txt), embarcado: abre sem internet. */
@Composable
private fun LicencaDialog(onFechar: () -> Unit) {
    val contexto = LocalContext.current
    val texto = remember {
        runCatching { contexto.resources.openRawResource(R.raw.ofl_nunito_sans).bufferedReader().use { it.readText() } }
            .getOrElse { "Não foi possível ler o texto da licença." }
    }
    AlertDialog(
        onDismissRequest = onFechar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Licença da fonte Nunito Sans", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).border(1.dp, BorderDefault, RadiusLg).padding(Dimens.Space3)) {
                Text(texto, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        },
        confirmButton = { TextButton(onClick = onFechar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Fechar", style = MaterialTheme.typography.labelLarge) } },
    )
}
