package com.systekna.zion.clientes.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import com.systekna.zion.clientes.domain.ExclusaoLote
import com.systekna.zion.clientes.ui.componentes.BotaoContorno
import com.systekna.zion.clientes.ui.componentes.BotaoPerigo
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.UltimaMensagem
import com.systekna.zion.clientes.ui.envio.EnvioDialogos
import com.systekna.zion.clientes.ui.envio.EnvioViewModel
import com.systekna.zion.clientes.ui.envio.EscolherMensagemDialog
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.Telefone
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.ErroDeLeitura
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.ActionShadow
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.BorderDefault
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextOnColor
import com.systekna.zion.clientes.ui.theme.TextPlaceholder
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListaScreen(
    vm: ListaViewModel,
    envio: EnvioViewModel,
    onNovo: () -> Unit,
    onEditar: (String) -> Unit,
    onImportar: () -> Unit,
    onAniversariantes: () -> Unit,
    onFila: () -> Unit,
    onConfiguracoes: () -> Unit,
) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val busca by vm.busca.collectAsStateWithLifecycle()
    val modoSelecao by vm.modoSelecao.collectAsStateWithLifecycle()
    val selecionados by vm.selecionados.collectAsStateWithLifecycle()
    val aniversHoje by vm.aniversariantesHoje.collectAsStateWithLifecycle()
    val erroLeitura by vm.erroLeitura.collectAsStateWithLifecycle()
    val erroModelos by envio.erroLeitura.collectAsStateWithLifecycle()
    val modelos by envio.modelos.collectAsStateWithLifecycle()
    val fila by envio.filaUi.collectAsStateWithLifecycle()
    val escopo = rememberCoroutineScope()
    val excluidos by vm.excluidos.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmarLote by remember { mutableStateOf(false) }
    var paraExcluir by remember { mutableStateOf<Cliente?>(null) }
    var individual by remember { mutableStateOf<Cliente?>(null) }
    var paraFila by remember { mutableStateOf<List<Cliente>?>(null) }
    val hoje = remember { LocalDate.now() }

    // Resultado da exclusão em lote: "12 clientes excluídos" (o modo seleção já foi encerrado pelo ViewModel).
    val erroExclusao by vm.erroExclusao.collectAsStateWithLifecycle()
    LaunchedEffect(erroExclusao) {
        erroExclusao?.let { snackbar.showSnackbar(it); vm.consumirErroExclusao() }
    }
    LaunchedEffect(excluidos) {
        excluidos?.let { snackbar.showSnackbar(ExclusaoLote.resultado(it)); vm.consumirExcluidos() }
    }

    // Voltar fecha a seleção antes de sair do app.
    androidx.activity.compose.BackHandler(enabled = modoSelecao) { vm.sairSelecao() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (modoSelecao) {
                ZionAppBar(
                    titulo = if (selecionados.isEmpty()) "Selecione clientes" else "${selecionados.size} ${if (selecionados.size == 1) "selecionado" else "selecionados"}",
                    sobretitulo = "ZION",
                    iconeNavegacao = R.drawable.ic_x, descricaoNavegacao = "Sair da seleção", onNavegar = vm::sairSelecao,
                )
            } else {
                ZionAppBar(
                    titulo = "Clientes",
                    sobretitulo = "ZION",
                    acoes = {
                        IconButton(onClick = { vm.entrarSelecao() }, Modifier.size(Dimens.TouchMin)) {
                            ZIcon(R.drawable.ic_list_checks, "Selecionar clientes para enviar mensagem", tint = TextOnColor)
                        }
                        IconButton(onClick = onAniversariantes, Modifier.size(Dimens.TouchMin)) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                ZIcon(R.drawable.ic_cake, if (aniversHoje > 0) "Aniversariantes: $aniversHoje hoje" else "Aniversariantes", tint = TextOnColor)
                                if (aniversHoje > 0) {
                                    Text(
                                        aniversHoje.toString(), style = MaterialTheme.typography.labelSmall, color = Brand,
                                        modifier = Modifier.background(TextOnColor, CircleShape).padding(horizontal = 5.dp),
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onConfiguracoes, Modifier.size(Dimens.TouchMin)) {
                            ZIcon(R.drawable.ic_settings, "Configurações", tint = TextOnColor)
                        }
                    },
                )
            }
            ConteudoResponsivo(Dimens.MaxLista, Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    CampoBusca(busca, vm::buscar)
                    HorizontalDivider(color = BorderDefault)
                    if (modoSelecao) {
                        Row(Modifier.fillMaxWidth().background(Surface0).padding(horizontal = Dimens.Space2), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = vm::selecionarTodosFiltrados, Modifier.weight(1f, fill = false)) {
                                Text("Selecionar todos os filtrados", color = Action, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (selecionados.isNotEmpty()) TextButton(onClick = vm::limparSelecao) { Text("Limpar", color = TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                        }
                        HorizontalDivider(color = BorderDefault)
                    } else if (fila != null) {
                        val f = fila!!
                        Row(
                            Modifier.fillMaxWidth().background(Surface2).clickable(onClickLabel = "Abrir a fila de envio", onClick = onFila)
                                .heightIn(min = Dimens.TouchMin).padding(horizontal = Dimens.Space5),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
                        ) {
                            ZIcon(R.drawable.ic_send, null, tint = Action)
                            Text(
                                if (f.encerrada) "Fila encerrada: ver resumo" else "Fila em andamento: ${f.posicao} de ${f.total}. Toque para continuar",
                                style = MaterialTheme.typography.labelLarge, color = TextPrimary,
                            )
                        }
                        HorizontalDivider(color = BorderDefault)
                    }
                    if (erroModelos && !erroLeitura) {
                        Row(
                            Modifier.fillMaxWidth().background(Surface2).heightIn(min = Dimens.TouchMin).padding(start = Dimens.Space5),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3),
                        ) {
                            Text("Não foi possível ler os modelos e a fila.", style = MaterialTheme.typography.labelLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                            TextButton(onClick = { envio.tentarDeNovo() }, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Tentar de novo", color = Action, style = MaterialTheme.typography.labelLarge) }
                        }
                        HorizontalDivider(color = BorderDefault)
                    }
                    val lista = clientes
                    when {
                        erroLeitura -> Box(Modifier.weight(1f)) {
                            ErroDeLeitura("Não foi possível ler os clientes.", onTentar = { vm.tentarDeNovo(); envio.tentarDeNovo() }, modifier = Modifier.align(Alignment.Center))
                        }
                        lista == null -> Unit
                        lista.isEmpty() -> Box(Modifier.weight(1f)) { EstadoVazio(temBusca = busca.isNotBlank(), onImportar = onImportar) }
                        else -> LazyColumn(
                            Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = if (modoSelecao) Dimens.Space5 else Dimens.Fab + Dimens.FabMarginBottom + Dimens.Space7),
                        ) {
                            item {
                                Text(
                                    "${lista.size} ${if (lista.size == 1) "cliente" else "clientes"}",
                                    style = MaterialTheme.typography.labelMedium, color = TextMuted,
                                    modifier = Modifier.padding(horizontal = Dimens.Space5, vertical = Dimens.Space2),
                                )
                            }
                            items(lista, key = { it.id }) { c ->
                                LinhaCliente(
                                    c, hoje = hoje, modoSelecao = modoSelecao, marcado = c.id in selecionados,
                                    onClick = { if (modoSelecao) vm.alternar(c.id) else onEditar(c.id) },
                                    onLongClick = { if (!modoSelecao) vm.entrarSelecao(c.id) else vm.alternar(c.id) },
                                    onWhatsApp = { individual = c },
                                    onExcluir = { paraExcluir = c },
                                )
                                HorizontalDivider(color = BorderDefault)
                            }
                        }
                    }
                    if (modoSelecao) {
                        Column(Modifier.fillMaxWidth().background(Surface0).navigationBarsPadding().padding(Dimens.Space5)) {
                            BotaoAcao(
                                if (selecionados.isEmpty()) "Enviar mensagem" else "Enviar mensagem (${selecionados.size})",
                                onClick = { escopo.launch { paraFila = vm.selecionadosEmOrdem().takeIf { it.isNotEmpty() } } },
                                modifier = Modifier.fillMaxWidth(), enabled = selecionados.isNotEmpty(),
                            )
                            BotaoContorno(
                                "Excluir selecionados", onClick = { confirmarLote = true },
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.Space3),
                                perigo = true, enabled = selecionados.isNotEmpty(), icone = R.drawable.ic_trash,
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = Dimens.Fab + Dimens.FabMarginBottom + Dimens.Space3),
        )
        if (!modoSelecao) {
            Box(
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                    .padding(end = Dimens.FabMarginEnd, bottom = Dimens.FabMarginBottom)
                    .size(Dimens.Fab)
                    .shadow(12.dp, CircleShape, ambientColor = ActionShadow, spotColor = ActionShadow)
                    .background(Action, CircleShape)
                    .clickable(onClickLabel = "Novo cliente", onClick = onNovo)
                    .semantics { contentDescription = "Novo cliente" },
                contentAlignment = Alignment.Center,
            ) { ZIcon(R.drawable.ic_plus, null, tint = TextOnColor, size = Dimens.FabIcon) }
        }
    }

    if (confirmarLote) {
        val n = selecionados.size
        ConfirmarExclusaoLote(n, onConfirmar = { confirmarLote = false; vm.excluirSelecionados() }, onCancelar = { confirmarLote = false })
    }
    paraExcluir?.let { c ->
        ConfirmarExclusao(c.nome, onConfirmar = { vm.excluir(c); paraExcluir = null }, onCancelar = { paraExcluir = null })
    }
    individual?.let { c ->
        EscolherMensagemDialog(
            modelos = modelos, exemplo = c, modoFila = false, total = 1, modeloInicialId = null, envio = envio,
            onConfirmar = { texto, imagem -> envio.abrirIndividual(c, texto, imagem); individual = null },
            onCancelar = { individual = null },
        )
    }
    paraFila?.let { alvo ->
        EscolherMensagemDialog(
            modelos = modelos, exemplo = alvo.firstOrNull(), modoFila = true, total = alvo.size, modeloInicialId = null, envio = envio,
            onConfirmar = { corpo, imagem ->
                paraFila = null
                envio.iniciarFila(alvo.map { it.id }, corpo, imagem) { vm.sairSelecao(); onFila() }
            },
            onCancelar = { paraFila = null },
        )
    }
    EnvioDialogos(envio)
}

@Composable
private fun CampoBusca(valor: String, onChange: (String) -> Unit) {
    Surface(color = Surface0) {
        TextField(
            value = valor, onValueChange = onChange, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.Space3, vertical = Dimens.Space2).heightIn(min = 56.dp)
                .border(1.5.dp, BorderCard, RadiusMd),
            shape = RadiusMd,
            textStyle = MaterialTheme.typography.bodyMedium,
            placeholder = { Text("Buscar por nome ou celular", color = TextPlaceholder, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { ZIcon(R.drawable.ic_search, null, tint = TextSecondary) },
            trailingIcon = {
                if (valor.isNotEmpty()) IconButton(onClick = { onChange("") }) { ZIcon(R.drawable.ic_x, "Limpar busca", tint = TextSecondary) }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Surface2, unfocusedContainerColor = Surface2,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LinhaCliente(
    c: Cliente, hoje: LocalDate, modoSelecao: Boolean, marcado: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onWhatsApp: () -> Unit, onExcluir: () -> Unit,
) {
    val ultima = UltimaMensagem.formatar(c.ultimaMensagem, hoje)
    Row(
        Modifier.fillMaxWidth().background(if (marcado) Surface2 else Surface0).heightIn(min = Dimens.ListItem)
            .combinedClickable(onClickLabel = if (modoSelecao) "Marcar ${c.nome}" else "Editar ${c.nome}", onLongClickLabel = "Selecionar ${c.nome}", onClick = onClick, onLongClick = onLongClick)
            .padding(start = if (modoSelecao) Dimens.Space2 else Dimens.Space5, top = Dimens.Space2, bottom = Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (modoSelecao) {
            Checkbox(checked = marcado, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Action), modifier = Modifier.padding(end = Dimens.Space3, start = Dimens.Space2))
        }
        Box(Modifier.size(Dimens.AvatarMd).background(Brand, CircleShape), contentAlignment = Alignment.Center) {
            Text(iniciais(c.nome), style = MaterialTheme.typography.labelMedium, color = TextOnColor)
        }
        Column(Modifier.weight(1f).padding(horizontal = Dimens.Space4)) {
            Text(c.nome, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                Text(Telefone.formatar(c.celular), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                c.aniversario?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ZIcon(R.drawable.ic_cake, null, tint = TextMuted, size = 16.dp)
                        Text(it.formatar(), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
            if (ultima != null) Text("Última mensagem: $ultima", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        if (!modoSelecao) {
            IconButton(onClick = onWhatsApp, Modifier.size(Dimens.TouchMin)) {
                ZIcon(R.drawable.ic_message_circle, "Enviar mensagem no WhatsApp para ${c.nome}", tint = Action)
            }
            IconButton(onClick = onExcluir, Modifier.size(Dimens.TouchMin)) {
                ZIcon(R.drawable.ic_trash, "Excluir ${c.nome}", tint = DangerText)
            }
        }
    }
}

@Composable
private fun EstadoVazio(temBusca: Boolean, onImportar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(Dimens.Space7),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ZIcon(R.drawable.ic_users, null, tint = TextMuted, size = 48.dp)
        Text(
            if (temBusca) "Nenhum cliente encontrado" else "Nenhum cliente ainda",
            style = MaterialTheme.typography.titleLarge, color = TextPrimary, modifier = Modifier.padding(top = Dimens.Space4),
        )
        Text(
            if (temBusca) "Tente outro nome ou parte do celular." else "Importe os contatos do celular ou toque em + para cadastrar.",
            style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
            modifier = Modifier.padding(top = Dimens.Space2, bottom = Dimens.Space5),
        )
        if (!temBusca) BotaoAcao("Importar contatos", onImportar)
    }
}

@Composable
fun ConfirmarExclusao(nome: String, onConfirmar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Excluir cliente?", style = MaterialTheme.typography.titleLarge) },
        text = { Text("$nome será removido do banco do aparelho. Esta ação não pode ser desfeita.", style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onConfirmar) { Text("Excluir", color = DangerText, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
    )
}

/** Confirma a exclusão em lote com a quantidade e um botão de perigo; não há como desfazer. */
@Composable
fun ConfirmarExclusaoLote(quantidade: Int, onConfirmar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        containerColor = Surface0,
        icon = { ZIcon(R.drawable.ic_trash, null, tint = DangerText) },
        title = { Text(ExclusaoLote.titulo(quantidade), style = MaterialTheme.typography.titleLarge) },
        text = { Text(ExclusaoLote.AVISO, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { BotaoPerigo(ExclusaoLote.botao(quantidade), onConfirmar) },
        dismissButton = { TextButton(onClick = onCancelar, Modifier.heightIn(min = Dimens.TouchMin)) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
    )
}

private fun iniciais(nome: String): String {
    val partes = nome.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        partes.isEmpty() -> "?"
        partes.size == 1 -> partes[0].take(1).uppercase()
        else -> (partes.first().take(1) + partes.last().take(1)).uppercase()
    }
}
