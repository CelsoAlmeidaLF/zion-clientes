package com.systekna.zion.clientes.ui.aniversariantes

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.Telefone
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.ErroDeLeitura
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.envio.EnvioDialogos
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.envio.EscolherMensagemDialog
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.BorderDefault
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextOnColor
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

@Composable
fun AniversariantesScreen(vm: AniversariantesViewModel, envio: EnvioViewModel, onVoltar: () -> Unit, onFilaIniciada: () -> Unit) {
    val periodo by vm.periodo.collectAsStateWithLifecycle()
    val lista by vm.lista.collectAsStateWithLifecycle()
    val erroLeitura by vm.erroLeitura.collectAsStateWithLifecycle()
    val modelos by envio.modelos.collectAsStateWithLifecycle()
    var individual by remember { mutableStateOf<Cliente?>(null) }
    var emFila by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ZionAppBar(titulo = "Aniversariantes", sobretitulo = "ZION", iconeNavegacao = R.drawable.ic_arrow_left, onNavegar = onVoltar)
        ConteudoResponsivo(Dimens.MaxLista, Modifier.weight(1f)) {
        Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(Dimens.Space3), horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            Aba("Hoje", periodo == Periodo.HOJE) { vm.escolher(Periodo.HOJE) }
            Aba("Esta semana", periodo == Periodo.SEMANA) { vm.escolher(Periodo.SEMANA) }
        }
        HorizontalDivider(color = BorderDefault)
        val itens = lista
        when {
            erroLeitura -> ErroDeLeitura("Não foi possível ler os clientes.", onTentar = { vm.tentarDeNovo() }, modifier = Modifier.weight(1f))
            itens == null -> Unit
            itens.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth().padding(Dimens.Space7), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                ZIcon(R.drawable.ic_cake, null, tint = TextMuted, size = 48.dp)
                Text(
                    if (periodo == Periodo.HOJE) "Ninguém faz aniversário hoje" else "Ninguém faz aniversário nesta semana",
                    style = MaterialTheme.typography.titleLarge, color = TextPrimary, modifier = Modifier.padding(top = Dimens.Space4),
                )
                Text("Só entram clientes com a data de aniversário preenchida (com ou sem ano).", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(top = Dimens.Space2))
            }
            else -> {
                LazyColumn(Modifier.weight(1f)) {
                    items(itens, key = { it.id }) { c ->
                        Row(
                            Modifier.fillMaxWidth().background(Surface0).heightIn(min = Dimens.ListItem).padding(start = Dimens.Space5, top = Dimens.Space2, bottom = Dimens.Space2),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(c.nome, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                                    Text(Telefone.formatar(c.celular), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    c.aniversario?.let {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            ZIcon(R.drawable.ic_cake, null, tint = TextMuted, size = 16.dp)
                                            Text("%02d/%02d".format(it.dia, it.mes), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                        }
                                    }
                                }
                            }
                            IconButton(onClick = { individual = c }, Modifier.size(Dimens.TouchMin)) {
                                ZIcon(R.drawable.ic_message_circle, "Enviar mensagem no WhatsApp para ${c.nome}", tint = Action)
                            }
                        }
                        HorizontalDivider(color = BorderDefault)
                    }
                }
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(Dimens.Space5)) {
                    BotaoAcao("Enviar para todos (${itens.size})", { emFila = true }, Modifier.fillMaxWidth())
                }
            }
        }
        }
        }
    }

    // Modelo "Aniversário" já escolhido (se ele foi excluído, abre sem seleção).
    individual?.let { c ->
        EscolherMensagemDialog(
            modelos = modelos, exemplo = c, modoFila = false, total = 1, modeloInicialId = ModeloMensagem.ID_ANIVERSARIO, envio = envio,
            onConfirmar = { texto, imagem -> envio.abrirIndividual(c, texto, imagem); individual = null },
            onCancelar = { individual = null },
        )
    }
    if (emFila) {
        val itens = lista.orEmpty()
        EscolherMensagemDialog(
            modelos = modelos, exemplo = itens.firstOrNull(), modoFila = true, total = itens.size, modeloInicialId = ModeloMensagem.ID_ANIVERSARIO,
            envio = envio,
            onConfirmar = { corpo, imagem -> emFila = false; envio.iniciarFila(itens.map { it.id }, corpo, imagem, onFilaIniciada) },
            onCancelar = { emFila = false },
        )
    }
    EnvioDialogos(envio)
}

@Composable
private fun Aba(rotulo: String, ativa: Boolean, onClick: () -> Unit) {
    val forma = RoundedCornerShape(50)
    Text(
        rotulo, style = MaterialTheme.typography.labelLarge,
        color = if (ativa) TextOnColor else TextSecondary,
        modifier = Modifier.heightIn(min = Dimens.TouchMin)
            .background(if (ativa) Action else Surface0, forma)
            .border(1.5.dp, if (ativa) Action else BorderCard, forma)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = ativa; role = Role.Tab }
            .padding(horizontal = Dimens.Space5, vertical = Dimens.Space3),
    )
}
