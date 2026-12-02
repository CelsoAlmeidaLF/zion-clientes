package com.systekna.zion.clientes.domain

/** Como a mensagem é aberta no WhatsApp: sem imagem usa o link wa.me; com imagem, ACTION_SEND. */
enum class EstrategiaEnvio {
    WA_ME, ACTION_SEND;

    companion object {
        fun para(imagem: String?): EstrategiaEnvio = if (imagem.isNullOrBlank()) WA_ME else ACTION_SEND
    }
}

/** Matemática de redução de imagem (pura, sem Android). */
object Redimensionamento {
    const val LADO_MAX = 1600
    const val QUALIDADE_JPEG = 85

    data class Dimensoes(val largura: Int, val altura: Int)

    /** Mantém a proporção com o lado maior em no máximo [max]; nunca amplia; nunca devolve lado menor que 1. */
    fun dimensoesFinais(largura: Int, altura: Int, max: Int = LADO_MAX): Dimensoes {
        require(largura > 0 && altura > 0 && max > 0) { "Dimensões inválidas: ${largura}x$altura (max $max)" }
        val maior = maxOf(largura, altura)
        if (maior <= max) return Dimensoes(largura, altura)
        val f = max.toDouble() / maior
        return Dimensoes(maxOf(1, Math.round(largura * f).toInt()), maxOf(1, Math.round(altura * f).toInt()))
    }

    /** inSampleSize (potência de 2) que decodifica ainda com o lado maior >= [max], para depois reduzir com qualidade. */
    fun amostragem(largura: Int, altura: Int, max: Int = LADO_MAX): Int {
        var s = 1
        val maior = maxOf(largura, altura)
        while (maior / (s * 2) >= max) s *= 2
        return s
    }
}

/** Orientação EXIF (valores 1..8 do padrão) como giro em graus + espelhamento horizontal aplicado depois do giro. */
object OrientacaoExif {
    data class Transformacao(val graus: Int, val espelharHorizontal: Boolean) {
        val identidade: Boolean get() = graus == 0 && !espelharHorizontal
    }

    fun transformacao(orientacao: Int): Transformacao = when (orientacao) {
        2 -> Transformacao(0, true)      // espelhada na horizontal
        3 -> Transformacao(180, false)
        4 -> Transformacao(180, true)    // espelhada na vertical
        5 -> Transformacao(90, true)     // transposta
        6 -> Transformacao(90, false)
        7 -> Transformacao(270, true)    // transversa
        8 -> Transformacao(270, false)
        else -> Transformacao(0, false)  // 1 (normal), 0 e valores desconhecidos
    }
}

/** Regra de limpeza do cache de compartilhar: apaga o que passou de 24 h. Só atua nele, nunca nas imagens de modelo. */
object LimpezaCache {
    const val IDADE_MAX_MS = 24L * 60 * 60 * 1000

    fun expirados(arquivos: List<ArquivoCache>, agoraMs: Long, idadeMaxMs: Long = IDADE_MAX_MS): List<String> =
        arquivos.filter { agoraMs - it.modificadoEm > idadeMaxMs }.map { it.nome }
}
