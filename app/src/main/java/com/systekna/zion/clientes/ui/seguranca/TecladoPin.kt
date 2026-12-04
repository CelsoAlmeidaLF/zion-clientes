package com.systekna.zion.clientes.ui.seguranca

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.ui.componentes.ZIcon
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface0
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.Surface2
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextOnColor
import com.systekna.zion.clientes.ui.theme.TextPrimary
import com.systekna.zion.clientes.ui.theme.TextSecondary

/**
 * Indicadores visuais dos 6 dígitos do PIN + botão vetorial de olho (48dp) para alternar visibilidade.
 * Usado tanto na tela de desbloqueio quanto na configuração, troca e desligamento do PIN.
 */
@Composable
fun IndicadoresPin(
    pin: String,
    visivel: Boolean,
    onAlternarVisivel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val compacto = maxWidth < Dimens.BpCompact
        val tamanhoDigito = when {
            !visivel -> 18.dp
            compacto -> 28.dp
            else -> 32.dp
        }
        val espacamento = if (compacto) Dimens.Space2 else Dimens.Space3
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
            modifier = Modifier.semantics(mergeDescendants = false) {
                contentDescription = "${pin.length} de ${PoliticaPin.TAMANHO} números digitados"
            },
        ) {
            if (!compacto) Box(Modifier.size(Dimens.TouchMin)) // simetria com o botão de olho à direita em telas >= 360dp
            Row(horizontalArrangement = Arrangement.spacedBy(espacamento), verticalAlignment = Alignment.CenterVertically) {
                repeat(PoliticaPin.TAMANHO) { i ->
                    val preenchido = i < pin.length
                    Box(
                        Modifier
                            .size(tamanhoDigito)
                            .clip(if (visivel) RadiusMd else CircleShape)
                            .background(
                                when {
                                    visivel -> Surface0
                                    preenchido -> Brand
                                    else -> Surface0
                                },
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (preenchido) Brand else BorderCard,
                                shape = if (visivel) RadiusMd else CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (visivel && preenchido) {
                            Text(pin[i].toString(), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                    }
                }
            }
            IconButton(onClick = onAlternarVisivel, Modifier.size(Dimens.TouchMin)) {
                ZIcon(
                    if (visivel) R.drawable.ic_eye_off else R.drawable.ic_eye,
                    if (visivel) "Ocultar o PIN" else "Mostrar o PIN",
                    tint = TextSecondary,
                )
            }
        }
    }
}

/**
 * Teclado numérico próprio do ZION Clientes (3×4): 1–9, [Impressão Digital opcional] 0 [Apagar].
 * Nunca abre o teclado virtual do sistema.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TecladoPin(
    habilitado: Boolean,
    podeApagar: Boolean,
    mostrarDigital: Boolean,
    onDigito: (Char) -> Unit,
    onApagar: () -> Unit,
    onLimpar: () -> Unit,
    onDigital: () -> Unit = {},
) {
    val linhas = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val tamanhoTecla = if (maxWidth < 300.dp) 58.dp else 68.dp
        val espacoCol = if (maxWidth < 300.dp) Dimens.Space3 else Dimens.Space5

        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space3), horizontalAlignment = Alignment.CenterHorizontally) {
            linhas.forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(espacoCol)) {
                    linha.forEach { d ->
                        TeclaNumero(d, habilitado, tamanhoTecla) { onDigito(d) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(espacoCol), verticalAlignment = Alignment.CenterVertically) {
            if (mostrarDigital) {
                Box(
                    Modifier
                        .size(tamanhoTecla)
                        .clip(CircleShape)
                        .background(if (habilitado) Brand else Surface2)
                        .clickable(enabled = habilitado, role = Role.Button, onClickLabel = "Desbloquear com impressão digital", onClick = onDigital)
                        .semantics { contentDescription = "Desbloquear com impressão digital" },
                    contentAlignment = Alignment.Center,
                ) {
                    ZIcon(R.drawable.ic_fingerprint, null, tint = if (habilitado) TextOnColor else TextMuted, size = 32.dp)
                }
            } else {
                Box(Modifier.size(tamanhoTecla))
            }

            TeclaNumero('0', habilitado, tamanhoTecla) { onDigito('0') }

            Box(
                Modifier
                    .size(tamanhoTecla)
                    .clip(CircleShape)
                    .background(if (podeApagar) Surface2 else Surface1)
                    .combinedClickable(
                        enabled = podeApagar,
                        role = Role.Button,
                        onClickLabel = "Apagar último número",
                        onLongClickLabel = "Limpar todos os números",
                        onClick = onApagar,
                        onLongClick = onLimpar,
                    )
                    .semantics { contentDescription = "Apagar último número" },
                contentAlignment = Alignment.Center,
            ) {
                ZIcon(R.drawable.ic_delete, null, tint = if (podeApagar) TextPrimary else TextMuted, size = 26.dp)
            }
        }
    }
    }
}

@Composable
private fun TeclaNumero(digito: Char, habilitado: Boolean, tamanho: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(tamanho)
            .clip(CircleShape)
            .background(if (habilitado) Surface0 else Surface2)
            .border(1.5.dp, BorderCard, CircleShape)
            .clickable(enabled = habilitado, role = Role.Button, onClickLabel = "Digitar $digito", onClick = onClick)
            .semantics { contentDescription = digito.toString() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            digito.toString(),
            style = MaterialTheme.typography.headlineMedium,
            color = if (habilitado) TextPrimary else TextMuted,
        )
    }
}
