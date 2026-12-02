package com.systekna.zion.clientes.ui.seguranca

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.GerenciarBloqueio
import com.systekna.zion.clientes.application.ResultadoDefinir
import com.systekna.zion.clientes.application.ResultadoPin
import com.systekna.zion.clientes.domain.BloqueioGate
import com.systekna.zion.clientes.domain.DisponibilidadeBiometria
import com.systekna.zion.clientes.domain.EstadoBloqueio
import com.systekna.zion.clientes.domain.TempoBloqueio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ponte entre a UI (tela de desbloqueio e bloco das Configurações) e [GerenciarBloqueio]. Escopo da Activity.
 * O PBKDF2 (600 mil iterações) roda fora da thread principal.
 */
class BloqueioViewModel(private val g: GerenciarBloqueio, private val gate: BloqueioGate) : ViewModel() {
    val bloqueado: StateFlow<Boolean> = gate.bloqueado

    private val _estado = MutableStateFlow(g.estado())
    val estado: StateFlow<EstadoBloqueio> = _estado.asStateFlow()

    private val _esperaMs = MutableStateFlow(0L)
    /** Espera restante por falhas seguidas (ms); atualiza de segundo em segundo só enquanto houver espera. */
    val esperaMs: StateFlow<Long> = _esperaMs.asStateFlow()
    private var ticker: Job? = null

    init { recarregar() }

    fun recarregar() {
        _estado.value = g.estado()
        atualizarEspera()
    }

    private fun atualizarEspera() {
        _esperaMs.value = g.esperaRestanteMs()
        if (_esperaMs.value > 0 && ticker?.isActive != true) {
            ticker = viewModelScope.launch {
                while (true) {
                    delay(1000)
                    val r = g.esperaRestanteMs()
                    _esperaMs.value = r
                    if (r <= 0) break
                }
            }
        }
    }

    fun disponibilidadeBiometria(): DisponibilidadeBiometria = g.disponibilidadeBiometria()

    suspend fun desbloquear(pin: CharArray): ResultadoPin = withContext(Dispatchers.Default) { g.desbloquearComPin(pin) }.also { atualizarEspera() }

    fun desbloquearComBiometria(): Boolean = g.desbloquearComBiometria().also { atualizarEspera() }

    suspend fun ativar(novo: CharArray, confirmacao: CharArray): ResultadoDefinir =
        withContext(Dispatchers.Default) { g.ativar(novo, confirmacao) }.also { recarregar() }

    suspend fun trocar(atual: CharArray, novo: CharArray, confirmacao: CharArray): ResultadoDefinir =
        withContext(Dispatchers.Default) { g.trocarPin(atual, novo, confirmacao) }.also { recarregar() }

    suspend fun desativar(atual: CharArray): ResultadoPin =
        withContext(Dispatchers.Default) { g.desativar(atual) }.also { recarregar() }

    fun definirTempo(t: TempoBloqueio) { g.definirTempo(t); recarregar() }
    fun prepararBiometria(): Boolean = g.prepararBiometria()
    fun confirmarBiometria() { g.confirmarBiometria(); recarregar() }
    fun desativarBiometria() { g.desativarBiometria(); recarregar() }
    fun apagarTudo(): Boolean = g.apagarTudo()
}

/** "0:29" ou "12:05". */
fun formatarEspera(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** Mensagem (sem PIN, sem detalhes internos) para um resultado de conferência; null quando deu certo. */
fun mensagemDoResultado(r: ResultadoPin): String? = when (r) {
    ResultadoPin.Ok -> null
    is ResultadoPin.Errado ->
        if (r.esperaMs > 0) "PIN incorreto. Muitas tentativas seguidas: aguarde ${formatarEspera(r.esperaMs)} para tentar de novo."
        else "PIN incorreto. Restam ${r.tentativasAteEspera} ${if (r.tentativasAteEspera == 1) "tentativa" else "tentativas"} antes de uma espera."
    is ResultadoPin.Espera -> "Muitas tentativas seguidas. Aguarde ${formatarEspera(r.restanteMs)} (nem o PIN certo vale agora)."
    ResultadoPin.Ilegivel -> "Este aparelho perdeu a chave de segurança do PIN, então ele não pode mais ser conferido. Use \"Esqueci o PIN\"."
    ResultadoPin.SemPin -> "Não há PIN definido."
}
