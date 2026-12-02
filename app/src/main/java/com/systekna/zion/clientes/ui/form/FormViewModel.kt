package com.systekna.zion.clientes.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ResultadoSalvar
import com.systekna.zion.clientes.application.SalvarCliente
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.Telefone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FormState(
    val id: String? = null,
    val carregando: Boolean = true,
    val naoEncontrado: Boolean = false,
    val nome: String = "",
    /** Só dígitos; a máscara é aplicada na tela. */
    val celular: String = "",
    val aniversario: Aniversario? = null,
    val erroNome: String? = null,
    val erroCelular: String? = null,
    val salvando: Boolean = false,
    val concluido: Boolean = false,
)

class FormViewModel(
    private val idInicial: String?,
    private val repositorio: ClienteRepository,
    private val salvar: SalvarCliente,
    private val excluir: ExcluirCliente,
) : ViewModel() {

    private val _state = MutableStateFlow(FormState(id = idInicial, carregando = idInicial != null))
    val state: StateFlow<FormState> = _state

    init {
        if (idInicial != null) viewModelScope.launch {
            val c = repositorio.buscarPorId(idInicial)
            _state.update {
                if (c == null) it.copy(carregando = false, naoEncontrado = true)
                else it.copy(carregando = false, nome = c.nome, celular = c.celular, aniversario = c.aniversario)
            }
        }
    }

    fun alterarNome(v: String) = _state.update { it.copy(nome = v, erroNome = null) }

    fun alterarCelular(v: String) = _state.update { it.copy(celular = Telefone.somenteDigitos(v).take(11), erroCelular = null) }

    fun alterarAniversario(a: Aniversario?) = _state.update { it.copy(aniversario = a) }

    fun salvar() {
        val s = _state.value
        if (s.salvando) return
        _state.update { it.copy(salvando = true) }
        viewModelScope.launch {
            when (val r = salvar(s.id, s.nome, s.celular, s.aniversario)) {
                is ResultadoSalvar.Sucesso -> _state.update { it.copy(salvando = false, concluido = true) }
                is ResultadoSalvar.Invalido -> _state.update { it.copy(salvando = false, erroNome = r.erroNome, erroCelular = r.erroCelular) }
            }
        }
    }

    fun excluir() {
        val id = _state.value.id ?: return
        viewModelScope.launch {
            excluir(id)
            _state.update { it.copy(concluido = true) }
        }
    }
}
