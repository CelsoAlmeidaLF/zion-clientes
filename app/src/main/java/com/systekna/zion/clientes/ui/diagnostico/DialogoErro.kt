package com.systekna.zion.clientes.ui.diagnostico

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.ErroVisivel
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * "Algo deu errado": frase simples, tipo do erro e mensagem curta (já filtrada). Ver detalhes leva ao registro de erros;
 * Copiar põe o texto completo na área de transferência; Fechar só dispensa (o registro continua guardado).
 */
@Composable
fun DialogoErro(erro: ErroVisivel, onVerDetalhes: () -> Unit, onFechar: () -> Unit) {
    val contexto = LocalContext.current
    var copiado by remember(erro) { mutableStateOf<Boolean?>(null) }
    AlertDialog(
        onDismissRequest = onFechar,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        containerColor = Surface0,
        title = { Text("Algo deu errado", style = MaterialTheme.typography.titleLarge, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Text(erro.frase, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                Text("Erro: ${erro.tipoCurto}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                if (erro.mensagem.isNotEmpty()) {
                    Text(erro.mensagem, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                copiado?.let { Text(if (it) "Copiado." else "Não foi possível copiar.", style = MaterialTheme.typography.bodySmall, color = TextPrimary) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
                TextButton(onClick = onVerDetalhes, Modifier.heightIn(min = Dimens.TouchMin)) {
                    Text("Ver detalhes", style = MaterialTheme.typography.labelLarge, color = Action)
                }
                TextButton(onClick = { copiado = AcoesTexto.copiar(contexto, erro.detalhes) }, Modifier.heightIn(min = Dimens.TouchMin)) {
                    ZIcon(R.drawable.ic_clipboard_copy, null, tint = Action, size = 20.dp)
                    Text(" Copiar", style = MaterialTheme.typography.labelLarge, color = Action)
                }
                TextButton(onClick = onFechar, Modifier.heightIn(min = Dimens.TouchMin)) {
                    Text("Fechar", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                }
            }
        },
    )
}
