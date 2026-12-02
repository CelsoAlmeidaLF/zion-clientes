package com.systekna.zion.clientes.infrastructure.arquivos

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.domain.ArquivoCache
import com.systekna.zion.clientes.domain.ArquivosImagem
import com.systekna.zion.clientes.domain.OrientacaoExif
import com.systekna.zion.clientes.domain.Redimensionamento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

/**
 * Arquivos de imagem no armazenamento do app (nada de permissão de mídia: a origem vem do seletor de fotos).
 *  - cacheDir/compartilhar: cópias descartáveis entregues ao WhatsApp pelo FileProvider (limpas depois de 24 h).
 *  - filesDir/modelos/<id>.jpg: imagem fixa de cada modelo (reduzida; nunca é limpa automaticamente).
 * Só aceita como origem a URI do seletor (content://) ou arquivos dessas duas pastas.
 */
class ArquivosImagemAndroid(private val app: Application, private val reportar: ReportarErro? = null) : ArquivosImagem {

    /** Falha de imagem vira null para a tela (que avisa em uma frase); o motivo real vai para o registro de erros. */
    private fun registrar(e: Throwable) {
        reportar?.tratado("Imagem da mensagem", "Não foi possível usar a imagem.", e, mostrar = false)
    }

    private val pastaCompartilhar: File get() = File(app.cacheDir, PASTA_COMPARTILHAR).apply { mkdirs() }
    private val pastaModelos: File get() = File(app.filesDir, PASTA_MODELOS).apply { mkdirs() }

    private fun dentroDe(pasta: File, arquivo: File): Boolean =
        arquivo.canonicalFile.parentFile == pasta.canonicalFile

    /** Abre a origem: URI do seletor ou arquivo de uma das duas pastas do app. Null se não for aceita ou não existir. */
    private fun abrir(ref: String): InputStream? = try {
        if (ref.startsWith("content://")) app.contentResolver.openInputStream(Uri.parse(ref))
        else File(ref).takeIf { it.isFile && (dentroDe(pastaCompartilhar, it) || dentroDe(pastaModelos, it)) }?.inputStream()
    } catch (e: Exception) {
        registrar(e)
        null
    }

    /**
     * Copia para o cache de compartilhar. Foto do seletor (ou qualquer imagem que não seja a de um modelo) é reduzida
     * para no máximo 1600 px e regravada como JPEG (EXIF aplicado, transparência em branco): foto de câmera não vai inteira
     * e HEIC/AVIF viram JPEG de verdade. A imagem de modelo já está reduzida: só é copiada.
     */
    override suspend fun copiarParaCompartilhar(ref: String): String? = withContext(Dispatchers.IO) {
        if (!ref.startsWith("content://")) {
            val f = File(ref)
            // Já está no cache de compartilhar (ex.: fila): reaproveita o mesmo arquivo.
            if (f.isFile && dentroDe(pastaCompartilhar, f)) return@withContext f.path
            if (f.isFile && dentroDe(pastaModelos, f)) {
                val copia = File(pastaCompartilhar, "${UUID.randomUUID()}.jpg")
                return@withContext try {
                    f.inputStream().use { i -> FileOutputStream(copia).use { o -> i.copyTo(o) } }
                    if (copia.length() == 0L) { copia.delete(); null } else copia.path
                } catch (e: Exception) { registrar(e); copia.delete(); null }
            }
        }
        val destino = File(pastaCompartilhar, "${UUID.randomUUID()}.jpg")
        if (reduzirParaJpeg(ref, destino)) destino.path else null
    }

    override suspend fun importarParaModelo(modeloId: String, ref: String): String? = withContext(Dispatchers.IO) {
        val destino = File(pastaModelos, "${modeloId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.jpg")
        if (reduzirParaJpeg(ref, destino)) destino.path else null
    }

    /** Lê [ref], reduz (lado maior até 1600 px), aplica o EXIF e grava JPEG ~85 em [destino] (via arquivo temporário). */
    private fun reduzirParaJpeg(ref: String, destino: File): Boolean {
        val temporario = File(destino.parentFile, "${destino.name}.tmp")
        var bitmap: Bitmap? = null
        return try {
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            (abrir(ref) ?: return false).use { BitmapFactory.decodeStream(it, null, limites) }
            if (limites.outWidth <= 0 || limites.outHeight <= 0) return false
            if (limites.outWidth > MAX_DIMENSAO_ORIGEM || limites.outHeight > MAX_DIMENSAO_ORIGEM) return false
            val opcoes = BitmapFactory.Options().apply {
                inSampleSize = Redimensionamento.amostragem(limites.outWidth, limites.outHeight)
            }
            val decodificado = (abrir(ref) ?: return false).use { BitmapFactory.decodeStream(it, null, opcoes) } ?: return false
            // EXIF ilegível (formato sem EXIF, p.ex. PNG) não é erro: segue sem girar.
            val orientacao = runCatching {
                (abrir(ref) ?: return@runCatching ExifInterface.ORIENTATION_NORMAL).use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            bitmap = try {
                prepararBitmap(decodificado, orientacao)
            } catch (t: Throwable) {
                if (!decodificado.isRecycled) decodificado.recycle()
                throw t
            }
            FileOutputStream(temporario).use { bitmap.compress(Bitmap.CompressFormat.JPEG, Redimensionamento.QUALIDADE_JPEG, it) }
            if (!temporario.renameTo(destino)) { temporario.delete(); false } else true
        } catch (e: Exception) {
            registrar(e); temporario.delete(); false
        } catch (e: OutOfMemoryError) {
            registrar(e); temporario.delete(); false
        } finally {
            bitmap?.recycle()
        }
    }

    /** Aplica a rotação do EXIF, reduz para o lado maior de 1600 px e achata sobre fundo branco (JPEG não tem transparência). */
    private fun prepararBitmap(origem: Bitmap, orientacao: Int): Bitmap {
        val t = OrientacaoExif.transformacao(orientacao)
        val m = Matrix()
        if (t.graus != 0) m.postRotate(t.graus.toFloat())
        if (t.espelharHorizontal) m.postScale(-1f, 1f)
        val girado = if (m.isIdentity) origem else Bitmap.createBitmap(origem, 0, 0, origem.width, origem.height, m, true)
        val d = Redimensionamento.dimensoesFinais(girado.width, girado.height)
        val saida = Bitmap.createBitmap(d.largura, d.altura, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(saida)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(girado, null, android.graphics.Rect(0, 0, d.largura, d.altura), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        if (girado !== origem) girado.recycle()
        origem.recycle()
        return saida
    }

    override fun existe(caminho: String): Boolean {
        val f = File(caminho)
        return f.isFile && (dentroDe(pastaCompartilhar, f) || dentroDe(pastaModelos, f))
    }

    override fun apagarImagemModelo(caminho: String) {
        val f = File(caminho)
        // Só mexe na pasta de modelos: um caminho de fora nunca é apagado.
        if (f.exists() && dentroDe(pastaModelos, f)) f.delete()
    }

    override fun listarCompartilhar(): List<ArquivoCache> =
        pastaCompartilhar.listFiles().orEmpty().filter { it.isFile }.map { ArquivoCache(it.name, it.lastModified()) }

    override fun apagarCompartilhar(nome: String) {
        if (nome.isBlank() || nome == "." || nome == ".." || nome.contains('/') || nome.contains('\\')) return
        val alvo = File(pastaCompartilhar, nome)
        if (dentroDe(pastaCompartilhar, alvo)) alvo.delete()
    }

    companion object {
        const val PASTA_COMPARTILHAR = "compartilhar"
        const val PASTA_MODELOS = "modelos"
        /** Guarda anti-DoS/OOM contra imagens malformadas (image bombs). */
        const val MAX_DIMENSAO_ORIGEM = 20_000
    }
}
