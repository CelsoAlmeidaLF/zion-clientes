package com.systekna.zion.clientes.ui.modelos

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.ui.componentes.AnexoImagem
import com.systekna.zion.clientes.ui.componentes.ConteudoResponsivo
import com.systekna.zion.clientes.ui.componentes.Miniatura
import com.systekna.zion.clientes.ui.componentes.ErroDeLeitura
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.componentes.ZionAppBar
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.ActionShadow
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.BorderDefault
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextOnColor
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

@Composable
fun ModelosScreen(vm: ModelosViewModel, onVoltar: () -> Unit) {
    val modelos by vm.modelos.collectAsStateWithLifecycle()
    val erroLeitura by vm.erroLeitura.collectAsStateWithLifecycle()
    val edicao by vm.edicao.collectAsStateWithLifecycle()
    var paraExcluir by remember { mutableStateOf<ModeloMensagem?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ZionAppBar(titulo = "Modelos de mensagem", sobretitulo = "ZION", iconeNavegacao = R.drawable.ic_arrow_left, onNavegar = onVoltar)
            ConteudoResponsivo(Dimens.MaxLista, Modifier.weight(1f)) {
            val lista = modelos
            when {
                erroLeitura -> ErroDeLeitura("Não foi possível ler os modelos.", onTentar = { vm.tentarDeNovo() }, modifier = Modifier.fillMaxSize())
                lista == null -> Unit
                lista.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(Dimens.Space7),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ZIcon(R.drawable.ic_file_text, null, tint = TextMuted, size = 48.dp)
                    Text("Nenhum modelo", style = MaterialTheme.typography.titleLarge, color = TextPrimary, modifier = Modifier.padding(top = Dimens.Space4))
                    Text("Toque em + para criar o primeiro.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(top = Dimens.Space2))
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.Fab + Dimens.FabMarginBottom + Dimens.Space7)) {
                    items(lista, key = { it.id }) { m ->
                        Row(
                            Modifier.fillMaxWidth().background(Surface0).heightIn(min = Dimens.ListItem)
                                .clickable(onClickLabel = "Editar ${m.titulo}") { vm.editar(m) }
                                .padding(start = Dimens.Space5, top = Dimens.Space2, bottom = Dimens.Space2),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (m.imagem != null) {
                                Miniatura(m.imagem, 40.dp, "Modelo com imagem", Modifier.padding(end = Dimens.Space3), versao = m.atualizadoEm)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(m.titulo, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(m.corpo, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { vm.editar(m) }, Modifier.size(Dimens.TouchMin)) { ZIcon(R.drawable.ic_pencil, "Editar ${m.titulo}", tint = Action) }
                            IconButton(onClick = { paraExcluir = m }, Modifier.size(Dimens.TouchMin)) { ZIcon(R.drawable.ic_trash, "Excluir ${m.titulo}", tint = DangerText) }
                        }
                        HorizontalDivider(color = BorderDefault)
                    }
                }
            }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                .padding(end = Dimens.FabMarginEnd, bottom = Dimens.FabMarginBottom).size(Dimens.Fab)
                .shadow(12.dp, CircleShape, ambientColor = ActionShadow, spotColor = ActionShadow)
                .background(Action, CircleShape)
                .clickable(onClickLabel = "Novo modelo", onClick = vm::novo)
                .semantics { contentDescription = "Novo modelo" },
            contentAlignment = Alignment.Center,
        ) { ZIcon(R.drawable.ic_plus, null, tint = TextOnColor, size = Dimens.FabIcon) }
    }

    edicao?.let { e ->
        AlertDialog(
            onDismissRequest = vm::cancelar,
            shape = RoundedCornerShape(16.dp), containerColor = Surface0,
            title = { Text(if (e.id == null) "Novo modelo" else "Editar modelo", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.Space3)) {
                    OutlinedTextField(
                        value = e.titulo, onValueChange = vm::alterarTitulo, label = { Text("Título *") }, singleLine = true,
                        isError = e.erroTitulo != null, supportingText = e.erroTitulo?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth(), shape = RadiusMd, colors = camposModelo(),
                    )
                    OutlinedTextField(
                        value = e.corpo, onValueChange = vm::alterarCorpo, label = { Text("Texto *") }, minLines = 4, maxLines = 10,
                        isError = e.erroCorpo != null, supportingText = e.erroCorpo?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth(), shape = RadiusMd, colors = camposModelo(),
                    )
                    AnexoImagem(
                        imagem = e.imagem, copiar = vm::copiarEscolhida,
                        onAlterar = vm::trocarImagem, onRemover = vm::removerImagem,
                    )
                    Text(
                        "Imagem opcional: já vem anexada ao enviar com este modelo (pode ser trocada ou removida em cada envio). É guardada reduzida, só neste aparelho.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                    e.erroImagem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DangerText) }
                    Text(
                        "Variáveis: {nome} (nome completo), {primeiro_nome} e {aniversario} (dd/mm). Uma variável desconhecida fica como foi escrita.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                }
            },
            confirmButton = { TextButton(onClick = vm::salvar) { Text("Salvar", color = Action, style = MaterialTheme.typography.labelLarge) } },
            dismissButton = { TextButton(onClick = vm::cancelar) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
        )
    }

    paraExcluir?.let { m ->
        AlertDialog(
            onDismissRequest = { paraExcluir = null },
            shape = RoundedCornerShape(16.dp), containerColor = Surface0,
            title = { Text("Excluir modelo?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("O modelo \"${m.titulo}\" será removido. Esta ação não pode ser desfeita.", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = { TextButton(onClick = { vm.excluir(m); paraExcluir = null }) { Text("Excluir", color = DangerText, style = MaterialTheme.typography.labelLarge) } },
            dismissButton = { TextButton(onClick = { paraExcluir = null }) { Text("Cancelar", color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
        )
    }
}

@Composable
private fun camposModelo() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Action, unfocusedBorderColor = BorderCard,
    errorBorderColor = DangerText, errorLabelColor = DangerText, errorSupportingTextColor = DangerText,
    focusedContainerColor = Surface0, unfocusedContainerColor = Surface0, errorContainerColor = Surface0,
)
