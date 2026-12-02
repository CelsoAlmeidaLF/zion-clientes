package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.ApagadorDeDados
import com.systekna.zion.clientes.domain.Biometria
import com.systekna.zion.clientes.domain.BloqueioGate
import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.EsperaPin
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.PoliticaPin
import com.systekna.zion.clientes.domain.RelogioSeguranca
import com.systekna.zion.clientes.domain.ServicoPin
import com.systekna.zion.clientes.domain.TempoBloqueio
import com.systekna.zion.clientes.domain.TentativasPin
import com.systekna.zion.clientes.domain.TentativasRepositorio
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Portão do bloqueio. Com o PIN ligado o app SEMPRE nasce trancado (abertura a frio, processo novo). Depois, tranca ao
 * voltar do segundo plano quando o tempo fora passou do limite (relógio monotônico, passado por quem chama).
 *
 * O instante de saída fica só em memória, de propósito: se o sistema matar o processo, o próximo é a frio e já nasce
 * trancado. Girar a tela não conta como sair (a MainActivity não chama [aoParar] numa troca de configuração).
 */
class BloqueioGatePadrao(private val repositorio: BloqueioRepositorio) : BloqueioGate {
    private var saiuEmMs: Long? = null
    private val inicial = repositorio.ler().normalizado().ativo
    private val _bloqueado = MutableStateFlow(inicial)
    private val _ativo = MutableStateFlow(inicial)
    override val bloqueado: StateFlow<Boolean> = _bloqueado.asStateFlow()
    override val bloqueioAtivo: StateFlow<Boolean> = _ativo.asStateFlow()

    override fun aoIniciar(agoraMs: Long) {
        val estado = repositorio.ler().normalizado()
        _ativo.value = estado.ativo
        val saiu = saiuEmMs
        saiuEmMs = null
        if (!estado.ativo) {
            _bloqueado.value = false
            return
        }
        if (saiu != null && estado.tempoBloqueio.venceu(agoraMs - saiu)) _bloqueado.value = true
    }

    override fun aoParar(agoraMs: Long) {
        // Mantém o instante mais antigo se o onStop vier duas vezes sem onStart no meio (lado conservador).
        if (repositorio.ler().normalizado().ativo && saiuEmMs == null) saiuEmMs = agoraMs
    }

    override fun desbloquear() { _bloqueado.value = false; saiuEmMs = null }

    override fun reavaliar() {
        val ativo = repositorio.ler().normalizado().ativo
        _ativo.value = ativo
        saiuEmMs = null
        if (!ativo) _bloqueado.value = false
    }
}

/** Resultado de conferir um PIN. */
sealed interface ResultadoPin {
    data object Ok : ResultadoPin
    /** PIN errado. [tentativasAteEspera] chega a 0 quando esta falha já impôs [esperaMs] (> 0). */
    data class Errado(val tentativasAteEspera: Int, val esperaMs: Long) : ResultadoPin
    /** Em espera por falhas seguidas: nem o PIN certo é aceito. */
    data class Espera(val restanteMs: Long) : ResultadoPin
    /** O verificador não pode mais ser conferido (chave do Keystore perdida): só "Esqueci o PIN". */
    data object Ilegivel : ResultadoPin
    /** Não há PIN definido. */
    data object SemPin : ResultadoPin
}

sealed interface ResultadoDefinir {
    data object Ok : ResultadoDefinir
    data class Invalido(val problema: PoliticaPin.Problema) : ResultadoDefinir
    data object Diferentes : ResultadoDefinir
    data object Falhou : ResultadoDefinir
    /** Na troca: o PIN atual não foi aceito (ver o motivo). */
    data class AtualRecusado(val motivo: ResultadoPin) : ResultadoDefinir
}

/**
 * Regras do bloqueio por PIN e biometria (RN do app, espelho das RN-41 a RN-46 da ZION Agenda, adaptado ao Android).
 *
 * - Ligar exige PIN de 6 dígitos válido e confirmado; trocar e desligar exigem o PIN atual (a conferência conta nas
 *   tentativas, igual ao desbloqueio, e vale mesmo depois de uma biometria).
 * - Cada conferência grava a tentativa ANTES de comparar; a 5ª falha seguida impõe espera crescente (30 s, 1, 5, 15, 30
 *   min). Só um acerto zera. NUNCA apaga dados por erro de PIN.
 * - Biometria é atalho: só existe com o PIN ligado; o PIN continua sempre disponível.
 * - Esqueci o PIN: sem porta dos fundos. O único caminho é [apagarTudo].
 */
class GerenciarBloqueio(
    private val repositorio: BloqueioRepositorio,
    private val pin: ServicoPin,
    private val tentativas: TentativasRepositorio,
    private val relogio: RelogioSeguranca,
    private val gate: BloqueioGate,
    private val biometria: Biometria,
    private val apagador: ApagadorDeDados,
) {
    fun estado(): EstadoBloqueio = repositorio.ler().normalizado()

    fun esperaRestanteMs(): Long {
        val agora = relogio.agoraMs()
        return EsperaPin.restanteMs(lerTentativas(agora, relogio.idBoot()), agora, relogio.idBoot())
    }

    /**
     * Lê as tentativas; se a espera veio de outro boot, reancora no atual e grava (uma vez só). Na leitura de exibição
     * (a tela de bloqueio lê assim que abre) a espera recomeça inteira a partir de agora; ao conferir um PIN sem que
     * ninguém tenha lido desde o boot, vale o tempo já decorrido desde o boot (o relógio monotônico começa nele).
     */
    private fun lerTentativas(agora: Long, idBoot: Long, desdeOBoot: Boolean = false): TentativasPin {
        val t = tentativas.ler()
        val nova = EsperaPin.reancorar(t, agora, idBoot, if (desdeOBoot) 0L else agora) ?: return t
        tentativas.salvar(nova)
        return nova
    }

    fun disponibilidadeBiometria(): DisponibilidadeBiometria = biometria.disponibilidade()

    /**
     * Confere o PIN (tela de desbloqueio e pedidos de PIN atual nas Configurações). Ordem importante: espera →
     * verificador legível → grava a tentativa → compara. Zera o [pin] recebido ao terminar.
     */
    fun conferirPin(pinDigitado: CharArray): ResultadoPin {
        try {
            val agora = relogio.agoraMs()
            val idBoot = relogio.idBoot()
            val t = lerTentativas(agora, idBoot, desdeOBoot = true)
            val restante = EsperaPin.restanteMs(t, agora, idBoot)
            if (restante > 0) return ResultadoPin.Espera(restante)
            if (!estado().temPin) return ResultadoPin.SemPin
            if (!pin.verificadorUtilizavel()) return ResultadoPin.Ilegivel

            val falhas = t.falhas + 1
            val espera = EsperaPin.aposFalha(falhas)
            tentativas.salvar(TentativasPin(falhas, espera, agora, idBoot)) // antes de conferir
            if (pin.verificarPin(pinDigitado)) {
                tentativas.limpar()
                return ResultadoPin.Ok
            }
            val ate = (EsperaPin.FALHAS_ATE_ESPERA - falhas).coerceAtLeast(0)
            return ResultadoPin.Errado(ate, espera)
        } finally {
            pinDigitado.fill('\u0000')
        }
    }

    /** Desbloqueia o app com o PIN. */
    fun desbloquearComPin(pinDigitado: CharArray): ResultadoPin {
        val r = conferirPin(pinDigitado)
        if (r is ResultadoPin.Ok) gate.desbloquear()
        return r
    }

    /** Biometria aceita pelo BiometricPrompt (sucesso com CryptoObject). Só vale com a biometria ligada e fora de espera. */
    fun desbloquearComBiometria(): Boolean {
        if (!estado().biometriaAtiva || esperaRestanteMs() > 0) return false
        tentativas.limpar()
        gate.desbloquear()
        return true
    }

    /** Liga o bloqueio com um PIN novo. Só quando ainda não há PIN (para trocar, use [trocarPin]). */
    fun ativar(novo: CharArray, confirmacao: CharArray): ResultadoDefinir {
        try {
            if (estado().temPin) return ResultadoDefinir.Falhou
            val r = gravarNovoPin(novo, confirmacao)
            if (r != ResultadoDefinir.Ok) return r
            repositorio.salvar(estado().copy(ativo = true, temPin = true, biometriaAtiva = false, pinConfiguradoInicialmente = true))
            tentativas.limpar()
            gate.reavaliar()
            return ResultadoDefinir.Ok
        } finally {
            novo.fill('\u0000'); confirmacao.fill('\u0000')
        }
    }

    /** Troca o PIN: o PIN atual é conferido (e conta nas tentativas). A biometria continua ligada. */
    fun trocarPin(atual: CharArray, novo: CharArray, confirmacao: CharArray): ResultadoDefinir {
        try {
            validarNovo(novo, confirmacao)?.let { return it }
            val c = conferirPin(atual)
            if (c !is ResultadoPin.Ok) return ResultadoDefinir.AtualRecusado(c)
            val r = gravarNovoPin(novo, confirmacao)
            if (r != ResultadoDefinir.Ok) return r
            repositorio.salvar(estado().copy(ativo = true, temPin = true, pinConfiguradoInicialmente = true))
            gate.reavaliar()
            return ResultadoDefinir.Ok
        } finally {
            novo.fill('\u0000'); confirmacao.fill('\u0000'); atual.fill('\u0000')
        }
    }

    /** Desliga o bloqueio: pede o PIN atual. Apaga o verificador e a biometria; os dados do app não mudam. */
    fun desativar(atual: CharArray): ResultadoPin {
        val c = conferirPin(atual)
        if (c !is ResultadoPin.Ok) return c
        pin.removerPin()
        biometria.removerChave()
        repositorio.salvar(estado().copy(ativo = false, temPin = false, biometriaAtiva = false, pinConfiguradoInicialmente = true))
        tentativas.limpar()
        gate.reavaliar()
        return ResultadoPin.Ok
    }

    fun definirTempo(tempo: TempoBloqueio) {
        repositorio.salvar(estado().copy(tempoBloqueio = tempo))
    }

    /** 1º passo da biometria: só com o PIN ligado e biometria forte disponível; cria a chave do Keystore. */
    fun prepararBiometria(): Boolean {
        if (!estado().ativo || biometria.disponibilidade() != DisponibilidadeBiometria.DISPONIVEL) return false
        return biometria.prepararChave()
    }

    /** 2º passo: o BiometricPrompt de confirmação deu certo. */
    fun confirmarBiometria() {
        val e = estado()
        if (e.ativo) repositorio.salvar(e.copy(biometriaAtiva = true))
    }

    /** Desliga a biometria (também quando o aparelho invalida a chave porque outra digital foi cadastrada). */
    fun desativarBiometria() {
        biometria.removerChave()
        repositorio.salvar(estado().copy(biometriaAtiva = false))
    }

    /** "Esqueci o PIN": apaga tudo (clientes, modelos, imagens, preferências e PIN). true se o sistema aceitou. */
    fun apagarTudo(): Boolean {
        pin.removerPin()
        biometria.removerChave()
        return apagador.apagarTudo()
    }

    private fun validarNovo(novo: CharArray, confirmacao: CharArray): ResultadoDefinir? {
        PoliticaPin.validar(novo)?.let { return ResultadoDefinir.Invalido(it) }
        if (!novo.contentEquals(confirmacao)) return ResultadoDefinir.Diferentes
        return null
    }

    private fun gravarNovoPin(novo: CharArray, confirmacao: CharArray): ResultadoDefinir {
        validarNovo(novo, confirmacao)?.let { return it }
        return if (pin.definirPin(novo)) ResultadoDefinir.Ok else ResultadoDefinir.Falhou
    }
}

/** Lê o estado do bloqueio já normalizado. */
class LerEstadoBloqueio(private val repositorio: BloqueioRepositorio) {
    operator fun invoke(): EstadoBloqueio = repositorio.ler().normalizado()
}
