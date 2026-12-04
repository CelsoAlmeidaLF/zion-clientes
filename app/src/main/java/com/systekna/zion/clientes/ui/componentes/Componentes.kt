package com.systekna.zion.clientes.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.Brand
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.TextMuted
import com.systekna.zion.clientes.ui.theme.TextOnColor

/** Ícone vetorial (VectorDrawable estilo Lucide) com tint por currentColor. */
@Composable
fun ZIcon(@DrawableRes id: Int, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = Color.Unspecified, size: androidx.compose.ui.unit.Dp = Dimens.Icon) {
    Icon(painterResource(id), contentDescription, modifier.size(size), tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint)
}

/** App bar de 70dp na cor da marca, com sobretítulo + título, ação de voltar e ações à direita. */
@Composable
fun ZionAppBar(
    titulo: String,
    sobretitulo: String? = null,
    @DrawableRes iconeNavegacao: Int? = null,
    descricaoNavegacao: String = "Voltar",
    onNavegar: () -> Unit = {},
    acoes: @Composable () -> Unit = {},
) {
    Box(Modifier.fillMaxWidth().background(Brand).windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth().widthIn(max = Dimens.MaxLarge).height(Dimens.AppBar).padding(horizontal = Dimens.Space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconeNavegacao != null) {
                IconButton(onClick = onNavegar, Modifier.size(Dimens.TouchMin)) {
                    ZIcon(iconeNavegacao, descricaoNavegacao, tint = TextOnColor)
                }
            } else {
                Box(Modifier.size(Dimens.Space3))
            }
            Column(Modifier.weight(1f).padding(horizontal = Dimens.Space2).semantics { heading() }) {
                if (sobretitulo != null) {
                    Text(sobretitulo, style = MaterialTheme.typography.labelMedium, color = TextOnColor, maxLines = 1)
                }
                Text(titulo, style = MaterialTheme.typography.titleMedium, color = TextOnColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) { acoes() }
        }
    }
}

/** Botão de ação (azul), altura confortável. */
@Composable
fun BotaoAcao(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, shape = RadiusMd,
        modifier = modifier.heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Action, contentColor = TextOnColor),
    ) { Text(texto, style = MaterialTheme.typography.labelLarge) }
}

/** Botão secundário com contorno. */
@Composable
fun BotaoContorno(
    texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, perigo: Boolean = false,
    enabled: Boolean = true, @DrawableRes icone: Int? = null,
) {
    val cor = if (perigo) DangerText else Action
    OutlinedButton(
        onClick = onClick, enabled = enabled, shape = RadiusMd, modifier = modifier.heightIn(min = 52.dp),
        border = BorderStroke(1.5.dp, if (enabled) cor else TextMuted),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = cor, disabledContentColor = TextMuted),
    ) {
        if (icone != null) { ZIcon(icone, null); Box(Modifier.size(8.dp)) }
        Text(texto, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/**
 * Container responsivo canônico do ZION Clientes:
 * - Mobile (< 600dp): ocupa 100% da largura
 * - Tablet (600–1023dp): centraliza respeitando maxLargura com respiro lateral
 * - Notebook (1024–1199dp) e Monitor Grande (>= 1200dp): centraliza sem esticar campos/listas de ponta a ponta
 */
@Composable
fun ConteudoResponsivo(
    maxLargura: Dp = Dimens.MaxLista,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(larguraTela: Dp) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val largura = maxWidth
        val limite = when {
            largura >= Dimens.BpLarge && maxLargura >= Dimens.MaxLista -> Dimens.MaxLarge
            else -> maxLargura
        }
        val padLateral = when {
            largura >= Dimens.BpNotebook -> Dimens.Space7
            largura >= Dimens.BpTablet -> Dimens.Space5
            else -> 0.dp
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = padLateral).widthIn(max = limite)) {
            content(largura)
        }
    }
}

@Composable
fun EspacoVertical(h: Int) = Box(Modifier.height(h.dp))

@Composable
fun LinhaArranjo(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.Space3), verticalAlignment = Alignment.CenterVertically) { content() }

/** Botão de perigo cheio (confirmações destrutivas): vermelho do ZION com texto branco (AA). */
@Composable
fun BotaoPerigo(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick, shape = RadiusMd, modifier = modifier.heightIn(min = Dimens.TouchMin),
        colors = ButtonDefaults.buttonColors(containerColor = DangerText, contentColor = TextOnColor),
    ) { Text(texto, style = MaterialTheme.typography.labelLarge) }
}

/**
 * Estado de erro de leitura do banco: diz em uma frase o que houve (sem fingir lista vazia) e oferece "Tentar de novo".
 * Fica dentro do corpo da tela, então a barra superior (Configurações, voltar) continua acessível.
 */
@Composable
fun ErroDeLeitura(frase: String, onTentar: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(Dimens.Space7),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ZIcon(com.systekna.zion.clientes.R.drawable.ic_info, null, tint = TextMuted, size = 48.dp)
        Text(
            frase, style = MaterialTheme.typography.titleLarge, color = com.systekna.zion.clientes.ui.theme.TextPrimary,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = Dimens.Space4),
        )
        Text(
            "Em Configurações, Diagnóstico, o motivo fica registrado.",
            style = MaterialTheme.typography.bodyMedium, color = com.systekna.zion.clientes.ui.theme.TextSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = Dimens.Space2, bottom = Dimens.Space5),
        )
        BotaoAcao("Tentar de novo", onTentar)
    }
}
