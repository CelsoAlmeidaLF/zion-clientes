package com.systekna.zion.clientes.ui.componentes

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.systekna.zion.clientes.R
import com.systekna.zion.clientes.ui.theme.Action
import com.systekna.zion.clientes.ui.theme.BorderCard
import com.systekna.zion.clientes.ui.theme.DangerText
import com.systekna.zion.clientes.ui.theme.Dimens
import com.systekna.zion.clientes.ui.theme.RadiusMd
import com.systekna.zion.clientes.ui.theme.Surface1
import com.systekna.zion.clientes.ui.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Miniatura de uma imagem do app (arquivo local), decodificada reduzida e fora da thread principal. */
@Composable
fun Miniatura(caminho: String, tamanho: Dp, descricao: String?, modifier: Modifier = Modifier, versao: Any? = null) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { tamanho.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, caminho, versao, px) {
        value = withContext(Dispatchers.IO) { decodificarReduzido(caminho, px) }
    }
    Box(
        modifier.size(tamanho).clip(RadiusMd).background(Surface1).border(1.dp, BorderCard, RadiusMd)
            .semantics { if (descricao != null) contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        val b = bitmap
        if (b != null) Image(b, null, Modifier.size(tamanho), contentScale = ContentScale.Crop)
        else ZIcon(R.drawable.ic_image, null, tint = TextMuted)
    }
}

private fun decodificarReduzido(caminho: String, alvoPx: Int): ImageBitmap? = try {
    if (!File(caminho).isFile) null else {
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(caminho, limites)
        var amostra = 1
        while (maxOf(limites.outWidth, limites.outHeight) / (amostra * 2) >= alvoPx) amostra *= 2
        BitmapFactory.decodeFile(caminho, BitmapFactory.Options().apply { inSampleSize = amostra })?.asImageBitmap()
    }
} catch (e: Exception) {
    null
} catch (e: OutOfMemoryError) {
    null
}

/**
 * Anexo de imagem: botão "Anexar imagem" (seletor de fotos do sistema, só imagens, sem pedir permissão) ou,
 * com imagem, miniatura + Trocar + Remover. A foto escolhida é copiada na hora para o cache do app por [copiar]
 * (assim a URI do seletor não precisa durar); [onAlterar] recebe o caminho dessa cópia.
 */
@Composable
fun AnexoImagem(
    imagem: String?,
    copiar: suspend (String) -> String?,
    onAlterar: (String) -> Unit,
    onRemover: () -> Unit,
    modifier: Modifier = Modifier,
    versao: Any? = null,
) {
    val escopo = rememberCoroutineScope()
    var erro by remember { mutableStateOf(false) }
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) escopo.launch {
            val caminho = copiar(uri.toString())
            erro = caminho == null
            if (caminho != null) onAlterar(caminho)
        }
    }
    fun abrirSeletor() = seletor.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        if (imagem == null) {
            TextButton(onClick = ::abrirSeletor, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                ZIcon(R.drawable.ic_image_plus, null, tint = Action)
                Text("  Anexar imagem", color = Action, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                Miniatura(imagem, 72.dp, "Miniatura da imagem anexada", versao = versao)
                Column {
                    TextButton(onClick = ::abrirSeletor, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                        ZIcon(R.drawable.ic_image_plus, null, tint = Action)
                        Text("  Trocar", color = Action, style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = onRemover, modifier = Modifier.heightIn(min = Dimens.TouchMin)) {
                        ZIcon(R.drawable.ic_x, null, tint = DangerText)
                        Text("  Remover", color = DangerText, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (erro) Text("Não foi possível usar essa imagem. Escolha outra.", style = MaterialTheme.typography.bodySmall, color = DangerText)
    }
}

/** Botão que abre o seletor de fotos; a foto é copiada (e reduzida) por [copiar] e [onEscolhida] recebe o caminho. */
@Composable
fun EscolherImagemBotao(
    texto: String,
    copiar: suspend (String) -> String?,
    onEscolhida: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val escopo = rememberCoroutineScope()
    var erro by remember { mutableStateOf(false) }
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) escopo.launch {
            val caminho = copiar(uri.toString())
            erro = caminho == null
            if (caminho != null) onEscolhida(caminho)
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.Space1)) {
        BotaoContorno(texto, { seletor.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth())
        if (erro) Text("Não foi possível usar essa imagem. Escolha outra.", style = MaterialTheme.typography.bodySmall, color = DangerText)
    }
}
