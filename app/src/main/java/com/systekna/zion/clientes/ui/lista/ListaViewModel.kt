package com.systekna.zion.clientes.ui.lista

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ExcluirClientes
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.FRASE_LEITURA
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.application.protegidoNaLeitura
import com.systekna.zion.clientes.domain.Aniversariantes
import com.systekna.zion.clientes.domain.Cliente
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ListaViewModel(
    private val listar: ListarClientes,
    private val excluir: ExcluirCliente,
    private val excluirVarios: ExcluirClientes? = null,
    private val reportar: ReportarErro? = null,
) : ViewModel() {
    private val _busca = MutableStateFlow("")
    val busca: StateFlow<String> = _busca

    /** null enquanto a primeira leitura do banco não chegou. */
    private val tentativa = MutableStateFlow(0)
    private val _erroLeitura = MutableStateFlow(false)

    /** A leitura do banco falhou: a tela diz isso (não finge lista vazia) e oferece "Tentar de novo". */
    val erroLeitura: StateFlow<Boolean> = _erroLeitura

    /** Lê de novo (zera o erro e refaz a assinatura do banco). */
    fun tentarDeNovo() { _erroLeitura.value = false; tentativa.update { it + 1 } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val clientes: StateFlow<List<Cliente>?> = combine(_busca, tentativa) { b, _ -> b }
        .flatMapLatest { b ->
            listar(b)
                .onEach { _erroLeitura.value = false }
                .protegidoNaLeitura(reportar, "Ler clientes", FRASE_LEITURA) { _erroLeitura.value = true }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Quantos clientes fazem aniversário hoje (sobre a base inteira, sem o filtro da busca). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val aniversariantesHoje: StateFlow<Int> = tentativa
        .flatMapLatest {
            listar("")
                .map { Aniversariantes.deHoje(it, LocalDate.now()).size }
                .protegidoNaLeitura(reportar, "Ler aniversariantes", FRASE_LEITURA)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _modoSelecao = MutableStateFlow(false)
    val modoSelecao: StateFlow<Boolean> = _modoSelecao

    private val _selecionados = MutableStateFlow<Set<String>>(emptySet())
    val selecionados: StateFlow<Set<String>> = _selecionados

    fun buscar(texto: String) { _busca.value = texto }

    /** Botão "Selecionar" ou toque longo (com o cliente que foi tocado). */
    fun entrarSelecao(primeiroId: String? = null) {
        _modoSelecao.value = true
        if (primeiroId != null) _selecionados.update { it + primeiroId }
    }

    fun alternar(id: String) = _selecionados.update { if (id in it) it - id else it + id }

    /** Marca todos os clientes que passam pelo filtro de busca atual. */
    fun selecionarTodosFiltrados() {
        val ids = clientes.value.orEmpty().map { it.id }
        _selecionados.update { it + ids }
    }

    fun limparSelecao() { _selecionados.value = emptySet() }

    fun sairSelecao() { _modoSelecao.value = false; _selecionados.value = emptySet() }

    /** Clientes selecionados (inclusive os fora do filtro atual), na ordem alfabética da base. */
    suspend fun selecionadosEmOrdem(): List<Cliente> {
        val sel = _selecionados.value
        return listar("").first().filter { it.id in sel }
    }

    fun excluir(cliente: Cliente) {
        viewModelScope.launch { reportar.protegido("Excluir cliente", "Não foi possível excluir o cliente.") { excluir(cliente.id) } }
        _selecionados.update { it - cliente.id }
    }

    /** Quantos clientes a última exclusão em lote removeu (a tela mostra "N clientes excluídos" e consome). */
    private val _excluidos = MutableStateFlow<Int?>(null)
    val excluidos: StateFlow<Int?> = _excluidos

    fun consumirExcluidos() { _excluidos.value = null }

    private val _erroExclusao = MutableStateFlow<String?>(null)
    /** Aviso quando a exclusão em lote falha (a seleção continua e nada foi removido). */
    val erroExclusao: StateFlow<String?> = _erroExclusao
    fun consumirErroExclusao() { _erroExclusao.value = null }

    /**
     * "Excluir selecionados": remove todos de uma vez (transação) e sai do modo seleção. Roda no escopo do ViewModel,
     * então girar a tela no meio não cancela. Se falhar, nada é removido (a transação desfaz) e a seleção continua.
     */
    fun excluirSelecionados() {
        val ids = _selecionados.value
        val caso = excluirVarios ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch {
            // Falha: o registro guarda o motivo e o diálogo "Algo deu errado" abre; a seleção continua e nada foi removido.
            val n = reportar.protegido("Excluir clientes em lote", "Não foi possível excluir. Nenhum cliente foi removido.",
                aoFalhar = { _erroExclusao.value = "Não foi possível excluir. Nenhum cliente foi removido." },
            ) { caso(ids) } ?: return@launch
            _excluidos.value = n
            sairSelecao()
        }
    }
}
