package com.systekna.zion.clientes.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.Telefone
import com.systekna.zion.clientes.ui.componentes.BotaoAcao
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

@Composable
fun ListaScreen(
    vm: ListaViewModel,
    onNovo: () -> Unit,
    onEditar: (String) -> Unit,
    onImportar: () -> Unit,
) {
    val clientes by vm.clientes.collectAsStateWithLifecycle()
    val busca by vm.busca.collectAsStateWithLifecycle()
    var paraExcluir by remember { mutableStateOf<Cliente?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ZionAppBar(
                titulo = "Clientes",
                sobretitulo = "ZION",
                acoes = {
                    IconButton(onClick = onImportar, Modifier.size(Dimens.TouchMin)) {
                        ZIcon(R.drawable.ic_download, "Importar contatos do celular", tint = TextOnColor)
                    }
                },
            )
            CampoBusca(busca, vm::buscar)
            HorizontalDivider(color = BorderDefault)
            val lista = clientes
            when {
                lista == null -> Unit
                lista.isEmpty() -> EstadoVazio(temBusca = busca.isNotBlank(), onImportar = onImportar)
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = Dimens.Fab + Dimens.FabMarginBottom + Dimens.Space7),
                ) {
                    item {
                        Text(
                            "${lista.size} ${if (lista.size == 1) "cliente" else "clientes"}",
                            style = MaterialTheme.typography.labelMedium, color = TextMuted,
                            modifier = Modifier.padding(horizontal = Dimens.Space5, vertical = Dimens.Space2),
                        )
                    }
                    items(lista, key = { it.id }) { c ->
                        LinhaCliente(c, onClick = { onEditar(c.id) }, onExcluir = { paraExcluir = c })
                        HorizontalDivider(color = BorderDefault)
                    }
                }
            }
        }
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

    paraExcluir?.let { c ->
        ConfirmarExclusao(c.nome, onConfirmar = { vm.excluir(c); paraExcluir = null }, onCancelar = { paraExcluir = null })
    }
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

@Composable
private fun LinhaCliente(c: Cliente, onClick: () -> Unit, onExcluir: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Surface0).heightIn(min = Dimens.ListItem)
            .clickable(onClickLabel = "Editar ${c.nome}", onClick = onClick)
            .padding(start = Dimens.Space5, top = Dimens.Space2, bottom = Dimens.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        }
        IconButton(onClick = onExcluir, Modifier.size(Dimens.TouchMin)) {
            ZIcon(R.drawable.ic_trash, "Excluir ${c.nome}", tint = DangerText)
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

private fun iniciais(nome: String): String {
    val partes = nome.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        partes.isEmpty() -> "?"
        partes.size == 1 -> partes[0].take(1).uppercase()
        else -> (partes.first().take(1) + partes.last().take(1)).uppercase()
    }
}
