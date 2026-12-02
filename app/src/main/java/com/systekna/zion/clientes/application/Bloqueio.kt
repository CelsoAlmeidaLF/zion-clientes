package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.BloqueioGate
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.ServicoPin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * PONTO DE EXTENSÃO DO PEDRO (parte 2: PIN e biometria).
 *
 * Hoje, com o padrão seguro (bloqueio desligado), o portão nunca cobre o app. Quando o PIN existir:
 *  - aoParar: guardar o instante em que o app foi para o fundo;
 *  - aoIniciar: se o bloqueio estiver ativo e o tempo em segundo plano passou de tempoBloqueio, ou se o processo
 *    acabou de nascer (frio), marcar bloqueado = true.
 * A UI (tela de desbloqueio por cima do NavHost, no MainActivity) observa [bloqueado]; ela é do Pedro/Filipe.
 */
class BloqueioGatePadrao(private val repositorio: BloqueioRepositorio) : BloqueioGate {
    private val _bloqueado = MutableStateFlow(false)
    override val bloqueado: StateFlow<Boolean> = _bloqueado.asStateFlow()

    override fun aoIniciar(agoraMs: Long) {
        val estado = repositorio.ler().normalizado()
        if (!estado.ativo) {
            _bloqueado.value = false
            return
        }
        // PEDRO: decidir se bloqueia (tempo em segundo plano x estado.tempoBloqueio; abertura a frio). Mantém aberto até lá.
    }

    override fun aoParar(agoraMs: Long) {
        // PEDRO: guardar agoraMs como o instante em que o app saiu da tela (só se o bloqueio estiver ativo).
    }
}

/**
 * PEDRO: troque esta classe pela implementação real do PIN (hash com salt/KDF e Keystore) e da biometria
 * (BiometricPrompt). Esta versão não grava nada: PIN nunca é definido e nunca confere.
 */
class ServicoPinNaoImplementado : ServicoPin {
    override fun definirPin(pin: CharArray): Boolean = false // PEDRO
    override fun verificarPin(pin: CharArray): Boolean = false // PEDRO
    override fun removerPin() { /* PEDRO */ }
    override fun biometriaDisponivel(): Boolean = false // PEDRO
}

/** Lê o estado do bloqueio já normalizado (o que a tela de Configurações mostra). */
class LerEstadoBloqueio(private val repositorio: BloqueioRepositorio) {
    operator fun invoke(): EstadoBloqueio = repositorio.ler().normalizado()
}
