package com.systekna.zion.clientes.ui.lista

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.domain.Cliente
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ListaViewModel(
    listar: ListarClientes,
    private val excluir: ExcluirCliente,
) : ViewModel() {
    private val _busca = MutableStateFlow("")
    val busca: StateFlow<String> = _busca

    /** null enquanto a primeira leitura do banco não chegou. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val clientes: StateFlow<List<Cliente>?> = _busca
        .flatMapLatest { listar(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun buscar(texto: String) { _busca.value = texto }

    fun excluir(cliente: Cliente) {
        viewModelScope.launch { excluir(cliente.id) }
    }
}
