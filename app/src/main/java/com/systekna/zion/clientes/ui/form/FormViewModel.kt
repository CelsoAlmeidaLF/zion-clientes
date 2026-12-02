package com.systekna.zion.clientes.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ResultadoSalvar
import com.systekna.zion.clientes.application.SalvarCliente
import com.systekna.zion.clientes.domain.AgendaDoCelular
import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ResultadoAgenda
import com.systekna.zion.clientes.domain.aviso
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
    /** Só no cadastro novo: "Salvar também nos contatos do celular" (desmarcado por padrão). */
    val salvarNosContatos: Boolean = false,
    /** Aviso do app de Contatos (não encontrado, falha, ou dados faltando na ficha). */
    val avisoContatos: String? = null,
    /** O cliente já foi salvo no app e só falta o usuário dispensar o aviso para fechar a tela. */
    val salvoComAviso: Boolean = false,
)

class FormViewModel(
    private val idInicial: String?,
    private val repositorio: ClienteRepository,
    private val salvar: SalvarCliente,
    private val excluir: ExcluirCliente,
    private val agenda: AgendaDoCelular? = null,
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
                is ResultadoSalvar.Sucesso -> {
                    // Cliente novo com a opção marcada: abre o app de Contatos (quem grava é ele, depois da confirmação).
                    val aviso = if (s.id == null && s.salvarNosContatos) agenda?.abrirCadastro(r.cliente)?.aviso() else null
                    // Se o Contatos não abriu, a tela fica para avisar (o cliente JÁ está salvo) e fecha ao dispensar.
                    _state.update { if (aviso == null) it.copy(salvando = false, concluido = true) else it.copy(salvando = false, avisoContatos = aviso, salvoComAviso = true) }
                }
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

    fun alterarSalvarNosContatos(v: Boolean) = _state.update { it.copy(salvarNosContatos = v) }

    /**
     * Ficha: "Salvar nos contatos do celular" com o que está na tela. Exige nome e celular válidos (o mesmo que o
     * cadastro exige) para não abrir o Contatos com dado quebrado.
     */
    fun salvarNosContatosAgora() {
        val s = _state.value
        val aviso = when {
            s.nome.isBlank() || !Telefone.valido(s.celular) -> "Preencha o nome e um celular válido antes de salvar nos contatos."
            else -> agenda?.abrirCadastro(Cliente.novo(s.nome.trim(), Telefone.normalizar(s.celular), s.aniversario))?.aviso()
        }
        if (aviso != null) _state.update { it.copy(avisoContatos = aviso) }
    }

    /** Fecha o aviso do Contatos; se o cliente novo já tinha sido salvo, fecha também a tela. */
    fun dispensarAvisoContatos() = _state.update { it.copy(avisoContatos = null, concluido = it.concluido || it.salvoComAviso) }
}
