package com.systekna.zion.clientes.infrastructure.seguranca

import android.content.Context
import android.content.SharedPreferences
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.Selador
import com.systekna.zion.clientes.domain.ServicoPin
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Comparação em tempo constante: o tempo não depende de onde os valores diferem (nem de quantos bytes batem). */
object ComparacaoSegura {
    fun igual(a: ByteArray, b: ByteArray): Boolean {
        var d = a.size xor b.size
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val x = if (i < a.size) a[i].toInt() else 0
            val y = if (i < b.size) b[i].toInt() else 0
            d = d or (x xor y)
        }
        return d == 0
    }
}

/**
 * Verificador do PIN: PBKDF2-WithHmacSHA256 (600.000 iterações, valor atual da OWASP), sal aleatório de 16 bytes,
 * 256 bits. Quando o Android Keystore está disponível, o hash ainda é selado com uma chave HMAC não exportável
 * ([Selador]): quem copiar o arquivo de preferências (backup, root, aparelho clonado) não consegue atacar o PIN offline
 * sem o hardware do aparelho. Sem o Keystore, grava só o PBKDF2 (modo "p1"), o que é mais fraco e é dito no README.
 *
 * Guarda em SharedPreferences próprio ("zion-clientes-pin"), fora do Room, do backup e de qualquer exportação.
 * O PIN em claro NUNCA é gravado e os arrays são zerados depois do uso.
 */
class VerificadorPin(
    private val prefs: SharedPreferences,
    private val selador: Selador,
    private val iteracoes: Int = ITERACOES_PADRAO,
    private val aleatorio: SecureRandom = SecureRandom(),
) : ServicoPin {
    constructor(context: Context, selador: Selador) : this(context.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE), selador)

    override fun definirPin(pin: CharArray): Boolean {
        if (!formatoValido(pin)) return false
        val sal = ByteArray(TAMANHO_SAL).also { aleatorio.nextBytes(it) }
        var derivado: ByteArray? = null
        try {
            derivado = derivar(pin, sal, iteracoes)
            selador.remover()
            val selado = if (selador.criarChave()) selador.selar(derivado) else null
            val gravado = selado ?: derivado
            val modo = if (selado != null) MODO_KEYSTORE else MODO_SO_PBKDF2
            return prefs.edit()
                .putString(K_MODO, modo).putInt(K_ITER, iteracoes)
                .putString(K_SAL, b64(sal)).putString(K_HASH, b64(gravado))
                .commit()
        } catch (_: Exception) {
            return false
        } finally {
            derivado?.fill(0)
        }
    }

    override fun verificarPin(pin: CharArray): Boolean {
        if (!formatoValido(pin)) return false
        val modo = prefs.getString(K_MODO, null) ?: return false
        val iter = prefs.getInt(K_ITER, 0)
        val sal = des64(prefs.getString(K_SAL, null)) ?: return false
        val esperado = des64(prefs.getString(K_HASH, null)) ?: return false
        if (iter !in ITER_MIN..ITER_MAX || modo !in setOf(MODO_KEYSTORE, MODO_SO_PBKDF2)) return false
        var derivado: ByteArray? = null
        try {
            derivado = derivar(pin, sal, iter)
            val comparavel = if (modo == MODO_KEYSTORE) selador.selar(derivado) ?: return false else derivado
            return ComparacaoSegura.igual(comparavel, esperado)
        } catch (_: Exception) {
            return false
        } finally {
            derivado?.fill(0)
        }
    }

    override fun removerPin() {
        prefs.edit().clear().commit()
        selador.remover()
    }

    override fun verificadorUtilizavel(): Boolean {
        val modo = prefs.getString(K_MODO, null) ?: return false
        if (prefs.getString(K_HASH, null).isNullOrEmpty()) return false
        return modo == MODO_SO_PBKDF2 || (modo == MODO_KEYSTORE && selador.chavePresente())
    }

    private fun formatoValido(pin: CharArray) = pin.size == PoliticaPin.TAMANHO && pin.all { it in '0'..'9' }

    private fun derivar(pin: CharArray, sal: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(pin, sal, iter, TAMANHO_HASH_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
    private fun des64(s: String?): ByteArray? = s?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }

    companion object {
        const val ARQUIVO = "zion-clientes-pin"
        const val ITERACOES_PADRAO = 600_000
        const val ITER_MIN = 1_000
        const val ITER_MAX = 10_000_000
        const val TAMANHO_SAL = 16
        const val TAMANHO_HASH_BITS = 256
        const val MODO_KEYSTORE = "pbkdf2-sha256+keystore-v1"
        const val MODO_SO_PBKDF2 = "pbkdf2-sha256-v1"
        private const val K_MODO = "modo"
        private const val K_ITER = "iteracoes"
        private const val K_SAL = "sal"
        private const val K_HASH = "hash"
    }
}
