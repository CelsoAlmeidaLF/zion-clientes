package com.systekna.zion.clientes.ui.diagnostico

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.SituacaoAparelho
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.BotaoPerigo
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusLg
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextOnColor
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * Registro de erros (Configurações > Diagnóstico). Lista com data, fluxo, tipo e se o app fechou; toque abre os detalhes
 * (pilha incluída). Copiar e compartilhar só acontecem por toque. Textos curtos de propósito.
 */
@Composable
fun ErrosScreen(vm: ErrosViewModel, onVoltar: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    var aviso by remember { mutableStateOf<String?>(null) }

    fun copiar(texto: String) { aviso = if (AcoesTexto.copiar(contexto, texto)) "Copiado." else "Não foi possível copiar." }
    fun compartilhar(texto: String) { if (!AcoesTexto.compartilhar(contexto, texto)) aviso = "Não foi possível compartilhar." }

    LaunchedEffect(ui.avisoApagar) { ui.avisoApagar?.let { aviso = it; vm.consumirAvisoApagar() } }

    // Voltar fecha os detalhes antes de sair da tela.
    BackHandler(enabled = ui.detalhe != null) { vm.fecharDetalhe() }

    val detalhe = ui.detalhe
    Column(Modifier.fillMaxSize()) {
        ZionAppBar(
            titulo = if (detalhe != null) "Detalhes do erro" else "Registro de erros", sobretitulo = "Diagnóstico",
            iconeNavegacao = R.drawable.ic_arrow_left,
            onNavegar = { if (detalhe != null) vm.fecharDetalhe() else onVoltar() },
            acoes = {
                if (detalhe != null) {
                    AcaoBarra(R.drawable.ic_clipboard_copy, "Copiar este erro") { copiar(vm.textoUm(detalhe)) }
                    AcaoBarra(R.drawable.ic_share_2, "Compartilhar este erro") { compartilhar(vm.textoUm(detalhe)) }
                } else if (ui.registros.isNotEmpty()) {
                    AcaoBarra(R.drawable.ic_clipboard_copy, "Copiar tudo") { copiar(vm.textoTudo()) }
                    AcaoBarra(R.drawable.ic_share_2, "Compartilhar tudo") { compartilhar(vm.textoTudo()) }
                    AcaoBarra(R.drawable.ic_trash, "Apagar tudo", onClick = vm::pedirApagar)
                }
            },
        )
        aviso?.let {
            Text(
                it, style = MaterialTheme.typography.bodyMedium, color = TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space5, vertical = Dimens.Space2).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ConteudoResponsivo(Dimens.MaxLista, Modifier.weight(1f)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            when {
                detalhe != null -> Detalhe(detalhe, onCopiar = { copiar(vm.textoUm(detalhe)) }, onCompartilhar = { compartilhar(vm.textoUm(detalhe)) })
                ui.carregando -> Text("Carregando...", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                ui.falhou -> Text("Não foi possível ler o registro de erros.", style = MaterialTheme.typography.bodyMedium, color = DangerText)
                else -> {
                    ui.situacao?.let { Aparelho(it) }
                    if (ui.registros.isEmpty()) Vazio() else ui.registros.forEach { Item(it) { vm.abrir(it) } }
                }
            }
        }
        }
    }

    if (ui.confirmandoApagar) {
        AlertDialog(
            onDismissRequest = vm::cancelarApagar,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            containerColor = Surface0,
            title = { Text("Apagar todos os erros?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Seus clientes não são afetados.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary) },
            confirmButton = { BotaoPerigo("Apagar tudo", vm::apagarTudo) },
            dismissButton = {
                TextButton(onClick = vm::cancelarApagar, Modifier.heightIn(min = Dimens.TouchMin)) {
                    Text("Cancelar", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun AcaoBarra(icone: Int, descricao: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, Modifier.size(Dimens.TouchMin)) { ZIcon(icone, descricao, tint = TextOnColor) }
}

@Composable
private fun Cartao(modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Surface0, RadiusLg).border(1.dp, BorderCard, RadiusLg).padding(Dimens.Space5),
        verticalArrangement = Arrangement.spacedBy(Dimens.Space1),
    ) { conteudo() }
}

@Composable
private fun Aparelho(s: SituacaoAparelho) {
    Cartao {
        Text("Este aparelho", style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.semantics { heading() })
        Text("App ${s.versao} (código ${s.codigo})", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text("${s.aparelho}, Android API ${s.api}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            "PIN ${if (s.pinLigado) "ligado" else "desligado"}, biometria ${if (s.biometriaLigada) "ligada" else "desligada"}",
            style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
        )
    }
}

@Composable
private fun Vazio() {
    Cartao {
        ZIcon(R.drawable.ic_bug, null, tint = Brand, size = 40.dp)
        Text("Nenhum erro registrado.", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
}

@Composable
private fun Item(r: RegistroErro, onClick: () -> Unit) {
    Cartao(Modifier.heightIn(min = Dimens.TouchMin).clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(r.quandoLocal(), style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            // O texto carrega a informação (a cor só reforça).
            Text(r.situacao, style = MaterialTheme.typography.labelMedium, color = if (r.tratado) TextSecondary else DangerText)
        }
        Text(r.origem, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            r.tipo.substringAfterLast('.') + if (r.mensagem.isNotEmpty()) ": ${r.mensagem}" else "",
            style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Detalhe(r: RegistroErro, onCopiar: () -> Unit, onCompartilhar: () -> Unit) {
    Cartao {
        Campo("Quando", r.quandoLocal())
        Campo("Versão", "${r.versao} (código ${r.codigo})")
        Campo("Onde", r.origem)
        Campo("Situação", if (r.tratado) "Tratado: o app continuou aberto" else "Fechou o app")
        Campo("Tipo", r.tipo)
        Campo("Mensagem", r.mensagem.ifEmpty { "(sem mensagem)" })
    }
    Cartao {
        Text("Pilha", style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.semantics { heading() })
        Text(r.stack.ifEmpty { "(sem pilha)" }, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TextPrimary)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
        BotaoContorno("Copiar", onCopiar, Modifier.weight(1f), icone = R.drawable.ic_clipboard_copy)
        BotaoContorno("Compartilhar", onCompartilhar, Modifier.weight(1f), icone = R.drawable.ic_share_2)
    }
}

@Composable
private fun Campo(rotulo: String, valor: String) {
    Column(Modifier.padding(bottom = Dimens.Space2)) {
        Text(rotulo, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Text(valor, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}
