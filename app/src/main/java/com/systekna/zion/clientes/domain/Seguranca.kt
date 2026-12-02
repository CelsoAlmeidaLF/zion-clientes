package com.systekna.zion.clientes.domain

import kotlinx.coroutines.flow.StateFlow

/** Quanto tempo o app pode ficar em segundo plano antes de pedir o PIN de novo. */
enum class TempoBloqueio(val segundos: Long) {
    IMEDIATO(0), APOS_30_SEGUNDOS(30), APOS_1_MINUTO(60), APOS_5_MINUTOS(300);

    companion object {
        /** Nome gravado desconhecido (ou null) volta ao padrão mais seguro: pedir logo. */
        fun deNome(nome: String?): TempoBloqueio = entries.firstOrNull { it.name == nome } ?: IMEDIATO
    }
}

/**
 * Estado do bloqueio do app (PIN e biometria). Todos os padrões são o lado seguro para quem ainda não configurou:
 * bloqueio desligado, sem PIN, sem biometria. Nesta versão (0.4.0) nada altera esse estado: a estrutura está pronta
 * e o Pedro implementa o PIN e a biometria na parte 2.
 *
 * Invariantes (aplicadas por [normalizado]): o bloqueio só fica ativo se existir PIN, e a biometria só vale com o
 * bloqueio ativo (é um atalho para o PIN, nunca substituto).
 */
data class EstadoBloqueio(
    val ativo: Boolean = false,
    val temPin: Boolean = false,
    val biometriaAtiva: Boolean = false,
    val tempoBloqueio: TempoBloqueio = TempoBloqueio.IMEDIATO,
) {
    fun normalizado(): EstadoBloqueio {
        val ativoValido = ativo && temPin
        return copy(ativo = ativoValido, biometriaAtiva = biometriaAtiva && ativoValido)
    }

    companion object { val DESLIGADO = EstadoBloqueio() }
}

/**
 * Porta de saída: onde o estado do bloqueio é guardado. Fica SEMPRE fora do Room e de qualquer exportação futura
 * (CSV/JSON/XLSX): o PIN e as preferências de segurança nunca saem do aparelho junto com os clientes.
 */
interface BloqueioRepositorio {
    fun ler(): EstadoBloqueio
    fun salvar(estado: EstadoBloqueio)
}

/**
 * Porta de entrada do ciclo de vida: a MainActivity chama [aoIniciar] no onStart e [aoParar] no onStop.
 * O tempo vem de um relógio monotônico (SystemClock.elapsedRealtime), imune a mudança de data e hora no aparelho.
 */
interface BloqueioGate {
    /** true quando o conteúdo do app deve ficar coberto pela tela de desbloqueio. */
    val bloqueado: StateFlow<Boolean>

    fun aoIniciar(agoraMs: Long)
    fun aoParar(agoraMs: Long)
}

/** Porta de saída do PIN e da biometria. Implementação real: Pedro (parte 2). */
interface ServicoPin {
    /** true se o PIN foi gravado. */
    fun definirPin(pin: CharArray): Boolean
    fun verificarPin(pin: CharArray): Boolean
    fun removerPin()

    /** true se o aparelho tem biometria cadastrada e utilizável. */
    fun biometriaDisponivel(): Boolean
}
