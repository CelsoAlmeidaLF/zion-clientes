package com.systekna.zion.clientes.ui.envio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.EscolherImagemBotao
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.BorderDefault
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * Tela da fila. Ao voltar do WhatsApp o estado `aberto` já está salvo, então a pergunta
 * "Enviado para X? Próximo: Y" aparece sozinha (inclusive depois de rotação ou do app ir ao fundo).
 */
@Composable
fun FilaScreen(vm: EnvioViewModel, onSair: () -> Unit) {
    val ui by vm.filaUi.collectAsStateWithLifecycle()
    val fila by vm.fila.collectAsStateWithLifecycle()
    val whatsApp by vm.whatsApp.collectAsStateWithLifecycle()

    // Sem fila (já concluída ou nunca existiu): volta para a lista.
    LaunchedEffect(fila) { if (fila == null) onSair() }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar(
            titulo = "Envio em fila", sobretitulo = "ZION",
            iconeNavegacao = R.drawable.ic_arrow_left, onNavegar = onSair, descricaoNavegacao = "Voltar à lista (a fila continua)",
        )
        val u = ui
        if (u == null) return@Column
        ConteudoResponsivo(Dimens.MaxForm, Modifier.weight(1f)) {
        Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
        ) {
            val feitos = (u.abertos + u.pulados).coerceAtMost(u.total)
            Text(
                if (u.encerrada) "Fila ${if (u.parada) "parada" else "concluída"}" else "Cliente ${u.posicao} de ${u.total}",
                style = MaterialTheme.typography.titleLarge, color = TextPrimary,
            )
            LinearProgressIndicator(
                progress = { if (u.total == 0) 0f else feitos.toFloat() / u.total },
                color = Action, trackColor = BorderDefault,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Progresso: $feitos de ${u.total}" },
            )
            Column(
                Modifier.fillMaxWidth().background(Surface0, RadiusMd).border(1.5.dp, BorderCard, RadiusMd).padding(Dimens.Space5),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space2),
            ) {
                when {
                    u.encerrada -> {
                        Text("Abertos no WhatsApp: ${u.abertos}", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        Text("Pulados: ${u.pulados}", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        Text("O app não envia nada sozinho: conferir o Enviar de cada conversa é com você.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    u.aberto -> {
                        Text("Enviado para ${u.atualNome ?: "o cliente"}?", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            if (u.temProximo) "Próximo: ${u.proximoNome ?: "cliente"} (${u.posicao + 1} de ${u.total})" else "Era o último da fila.",
                            style = MaterialTheme.typography.bodyLarge, color = TextSecondary,
                        )
                    }
                    else -> {
                        Text("Pronto para abrir", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("${u.atualNome ?: "Cliente"} (${u.posicao} de ${u.total})", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    }
                }
            }
            Text("Envio um a um, por regra do WhatsApp e para não bloquear o número.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            if (u.comImagem && !u.encerrada) {
                Text(
                    "Fila com imagem: o app tenta abrir direto a conversa do cliente indicado. Se o WhatsApp pedir para escolher o contato, escolha o cliente da vez e toque em Enviar.",
                    style = MaterialTheme.typography.bodySmall, color = TextMuted,
                )
                if (whatsApp.doisInstalados) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Abrir com: ${whatsApp.preferido?.rotulo ?: "o app pergunta ao abrir"}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::trocarWhatsApp, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                            Text(if (whatsApp.preferido == null) "Escolher" else "Trocar", color = Action, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(Dimens.Space5),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space3),
        ) {
            when {
                u.encerrada -> BotaoAcao("Concluir", vm::concluir, Modifier.fillMaxWidth())
                u.aberto && u.temProximo -> {
                    BotaoAcao("Próximo", vm::proximo, Modifier.fillMaxWidth())
                    BotaoContorno("Pular ${u.proximoNome ?: "o próximo"}", vm::pular, Modifier.fillMaxWidth())
                    BotaoContorno("Parar", vm::parar, Modifier.fillMaxWidth(), perigo = true)
                }
                u.aberto -> {
                    BotaoAcao("Concluir fila", vm::proximo, Modifier.fillMaxWidth())
                    BotaoContorno("Parar", vm::parar, Modifier.fillMaxWidth(), perigo = true)
                }
                else -> {
                    BotaoAcao("Abrir WhatsApp de ${u.atualNome ?: "cliente"}", vm::abrirAtual, Modifier.fillMaxWidth())
                    if (u.comImagem) {
                        // Se a cópia da imagem sumiu, é aqui que a fila sai do impasse.
                        EscolherImagemBotao("Escolher imagem", vm::copiarEscolhida, vm::trocarImagemDaFila, Modifier.fillMaxWidth())
                        BotaoContorno("Seguir sem imagem", vm::seguirSemImagem, Modifier.fillMaxWidth())
                    }
                    BotaoContorno("Parar", vm::parar, Modifier.fillMaxWidth(), perigo = true)
                }
            }
        }
        }
        }
    }
    EnvioDialogos(vm)
}
