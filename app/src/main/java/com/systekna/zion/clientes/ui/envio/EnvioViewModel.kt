package com.systekna.zion.clientes.ui.envio

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.FilaEnvio
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ResultadoAbertura
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** O que a tela da fila mostra. */
data class FilaUi(
    val atualNome: String?,
    val proximoNome: String?,
    val posicao: Int,
    val total: Int,
    val aberto: Boolean,
    val encerrada: Boolean,
    val parada: Boolean,
    val temProximo: Boolean,
    val abertos: Int,
    val pulados: Int,
)

/**
 * Envio por WhatsApp, compartilhado entre telas (escopo da Activity). A fila vive no
 * [SavedStateHandle]: sobrevive à rotação, ao app ir para o fundo e à morte do processo.
 * Nada é enviado nem aberto sozinho: cada abertura parte de um toque do usuário.
 */
class EnvioViewModel(
    private val estado: SavedStateHandle,
    listarModelos: ListarModelos,
    private val clientes: ClienteRepository,
    private val abrirMensagem: AbrirMensagem,
) : ViewModel() {

    val modelos: StateFlow<List<ModeloMensagem>> =
        listarModelos().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _fila = MutableStateFlow(lerFila())
    val fila: StateFlow<FilaEnvio?> = _fila

    /** Mensagem de aviso (ex.: WhatsApp não instalado), exibida em diálogo até ser dispensada. */
    private val _aviso = MutableStateFlow<String?>(null)
    val aviso: StateFlow<String?> = _aviso

    val filaUi: StateFlow<FilaUi?> = combine(_fila, clientes.observarTodos()) { f, todos ->
        if (f == null) null else {
            val porId = todos.associateBy { it.id }
            FilaUi(
                atualNome = f.atualId?.let { porId[it]?.nome },
                proximoNome = f.proximoId?.let { porId[it]?.nome },
                posicao = f.posicao, total = f.total, aberto = f.aberto, encerrada = f.encerrada,
                parada = f.parada, temProximo = f.temProximo, abertos = f.abertos, pulados = f.pulados,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dispensarAviso() { _aviso.value = null }

    /** Abre o WhatsApp de um cliente com o texto final (já editado pelo usuário). */
    fun abrirIndividual(cliente: Cliente, texto: String) {
        viewModelScope.launch { avisar(abrirMensagem.comTexto(cliente, texto)) }
    }

    /** Começa a fila e abre o WhatsApp do 1º cliente; [aoIniciar] roda só se abriu. */
    fun iniciarFila(ids: List<String>, corpo: String, aoIniciar: () -> Unit) {
        val fila = FilaEnvio.criar(ids, corpo) ?: return
        viewModelScope.launch {
            val r = abrirAtual(fila, persistirFalha = false)
            if (r == ResultadoAbertura.ABERTO) aoIniciar()
        }
    }

    /** Reabre o WhatsApp do cliente atual (quando a abertura anterior falhou ou ainda não houve). */
    fun abrirAtual() {
        val f = _fila.value ?: return
        viewModelScope.launch { abrirAtual(f) }
    }

    /** Próximo: abre o WhatsApp do seguinte. */
    fun proximo() {
        val f = _fila.value ?: return
        viewModelScope.launch { seguir(f.avancar()) }
    }

    /** Pular: descarta o próximo e abre o seguinte a ele. */
    fun pular() {
        val f = _fila.value ?: return
        viewModelScope.launch { seguir(f.pular()) }
    }

    fun parar() { _fila.value?.let { gravar(it.parar()) } }

    /** Fecha o resumo e descarta a fila. */
    fun concluir() { gravar(null) }

    private suspend fun seguir(nova: FilaEnvio) {
        if (nova.encerrada) gravar(nova) else abrirAtual(nova)
    }

    /**
     * Abre o cliente atual de [fila]. Cliente apagado no meio do caminho conta como pulado.
     * Devolve o resultado, ou null se a fila acabou sem abrir ninguém.
     */
    private suspend fun abrirAtual(fila: FilaEnvio, persistirFalha: Boolean = true): ResultadoAbertura? {
        var f = fila
        while (!f.encerrada) {
            val cliente = clientes.buscarPorId(f.atualId!!)
            if (cliente == null) {
                f = f.avancar().let { it.copy(pulados = it.pulados + 1) }
                continue
            }
            val r = abrirMensagem.comModelo(cliente, f.corpo)
            if (r == ResultadoAbertura.ABERTO) gravar(f.abrirAtual()) else {
                // Não abriu: se a fila já existia, ela fica no cliente atual para tentar de novo.
                if (persistirFalha) gravar(f)
                avisar(r)
            }
            return r
        }
        gravar(f)
        return null
    }

    private fun avisar(r: ResultadoAbertura) {
        _aviso.update {
            when (r) {
                ResultadoAbertura.ABERTO -> it
                ResultadoAbertura.SEM_WHATSAPP -> "O WhatsApp não está instalado neste celular. Instale o WhatsApp ou o WhatsApp Business para enviar mensagens."
                ResultadoAbertura.TEXTO_LONGO -> "A mensagem passa de ${Mensagem.LIMITE} caracteres. Encurte o texto e tente de novo."
                ResultadoAbertura.FALHA -> "Não foi possível abrir o WhatsApp. Confira o celular do cliente (DDD + número) e tente de novo."
            }
        }
    }

    private fun gravar(f: FilaEnvio?) {
        _fila.value = f
        if (f == null) {
            estado.remove<Any>(K_IDS); estado.remove<Any>(K_CORPO); estado.remove<Any>(K_ESTADO)
        } else {
            estado[K_IDS] = ArrayList(f.clienteIds)
            estado[K_CORPO] = f.corpo
            // indice, aberto(0/1), abertos, pulados, parada(0/1)
            estado[K_ESTADO] = intArrayOf(f.indice, if (f.aberto) 1 else 0, f.abertos, f.pulados, if (f.parada) 1 else 0)
        }
    }

    private fun lerFila(): FilaEnvio? {
        val ids = estado.get<ArrayList<String>>(K_IDS) ?: return null
        val corpo = estado.get<String>(K_CORPO) ?: return null
        val e = estado.get<IntArray>(K_ESTADO) ?: return null
        if (e.size < 5) return null
        return FilaEnvio(ids, corpo, indice = e[0], aberto = e[1] == 1, abertos = e[2], pulados = e[3], parada = e[4] == 1)
    }

    private companion object {
        const val K_IDS = "fila_ids"
        const val K_CORPO = "fila_corpo"
        const val K_ESTADO = "fila_estado"
    }
}
