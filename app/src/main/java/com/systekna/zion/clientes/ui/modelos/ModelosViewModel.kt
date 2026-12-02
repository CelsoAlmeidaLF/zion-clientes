package com.systekna.zion.clientes.ui.modelos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ExcluirModelo
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.ResultadoSalvarModelo
import com.systekna.zion.clientes.application.SalvarModelo
import com.systekna.zion.clientes.domain.ModeloMensagem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Formulário de criar/editar modelo (id nulo = novo). */
data class EdicaoModelo(
    val id: String? = null,
    val titulo: String = "",
    val corpo: String = "",
    val erroTitulo: String? = null,
    val erroCorpo: String? = null,
)

class ModelosViewModel(
    listar: ListarModelos,
    private val salvar: SalvarModelo,
    private val excluir: ExcluirModelo,
) : ViewModel() {

    /** null enquanto a primeira leitura não chegou. */
    val modelos: StateFlow<List<ModeloMensagem>?> =
        listar().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _edicao = MutableStateFlow<EdicaoModelo?>(null)
    val edicao: StateFlow<EdicaoModelo?> = _edicao

    fun novo() { _edicao.value = EdicaoModelo() }

    fun editar(m: ModeloMensagem) { _edicao.value = EdicaoModelo(m.id, m.titulo, m.corpo) }

    fun alterarTitulo(v: String) = _edicao.update { it?.copy(titulo = v, erroTitulo = null) }

    fun alterarCorpo(v: String) = _edicao.update { it?.copy(corpo = v, erroCorpo = null) }

    fun cancelar() { _edicao.value = null }

    fun salvar() {
        val e = _edicao.value ?: return
        viewModelScope.launch {
            when (val r = salvar(e.id, e.titulo, e.corpo)) {
                is ResultadoSalvarModelo.Sucesso -> _edicao.value = null
                is ResultadoSalvarModelo.Invalido -> _edicao.update { it?.copy(erroTitulo = r.erroTitulo, erroCorpo = r.erroCorpo) }
            }
        }
    }

    fun excluir(m: ModeloMensagem) { viewModelScope.launch { excluir(m.id) } }
}
