package com.systekna.zion.clientes.ui.modelos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.AlteracaoImagem
import com.systekna.zion.clientes.application.ExcluirModelo
import com.systekna.zion.clientes.application.PrepararImagem
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.ResultadoSalvarModelo
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.application.protegidoNaLeitura
import com.systekna.zion.clientes.application.SalvarModelo
import com.systekna.zion.clientes.domain.ModeloMensagem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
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
    val erroImagem: String? = null,
    /** Imagem mostrada: o arquivo atual do modelo ou a cópia em cache da escolhida agora. */
    val imagem: String? = null,
    val alteracaoImagem: AlteracaoImagem = AlteracaoImagem.Manter,
)

class ModelosViewModel(
    listar: ListarModelos,
    private val salvar: SalvarModelo,
    private val excluir: ExcluirModelo,
    private val prepararImagem: PrepararImagem? = null,
    private val reportar: ReportarErro? = null,
) : ViewModel() {

    /** null enquanto a primeira leitura não chegou. */
    private val tentativa = MutableStateFlow(0)
    private val _erroLeitura = MutableStateFlow(false)

    /** A leitura do banco falhou: a tela diz isso e oferece "Tentar de novo" (não finge lista vazia). */
    val erroLeitura: StateFlow<Boolean> = _erroLeitura

    fun tentarDeNovo() { _erroLeitura.value = false; tentativa.update { it + 1 } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val modelos: StateFlow<List<ModeloMensagem>?> = tentativa
        .flatMapLatest {
            listar()
                .onEach { _erroLeitura.value = false }
                .protegidoNaLeitura(reportar, "Ler modelos", "Não foi possível ler os modelos de mensagem.") { _erroLeitura.value = true }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _edicao = MutableStateFlow<EdicaoModelo?>(null)
    val edicao: StateFlow<EdicaoModelo?> = _edicao

    fun novo() { _edicao.value = EdicaoModelo() }

    fun editar(m: ModeloMensagem) { _edicao.value = EdicaoModelo(m.id, m.titulo, m.corpo, imagem = m.imagem) }

    fun alterarTitulo(v: String) = _edicao.update { it?.copy(titulo = v, erroTitulo = null) }

    fun alterarCorpo(v: String) = _edicao.update { it?.copy(corpo = v, erroCorpo = null) }

    /** Copia a foto escolhida para o cache e a deixa como nova imagem (gravada reduzida só ao salvar). */
    suspend fun copiarEscolhida(uri: String): String? =
        reportar.protegido("Modelo com imagem", "Não foi possível usar a imagem.") { prepararImagem?.invoke(uri) }

    fun trocarImagem(caminho: String) = _edicao.update { it?.copy(imagem = caminho, alteracaoImagem = AlteracaoImagem.Nova(caminho), erroImagem = null) }

    fun removerImagem() = _edicao.update { it?.copy(imagem = null, alteracaoImagem = AlteracaoImagem.Remover, erroImagem = null) }

    fun cancelar() { _edicao.value = null }

    fun salvar() {
        val e = _edicao.value ?: return
        viewModelScope.launch {
            val r = reportar.protegido("Modelo com imagem", "Não foi possível salvar o modelo.") {
                salvar(e.id, e.titulo, e.corpo, e.alteracaoImagem)
            } ?: return@launch
            when (r) {
                is ResultadoSalvarModelo.Sucesso -> _edicao.value = null
                is ResultadoSalvarModelo.Invalido -> _edicao.update { it?.copy(erroTitulo = r.erroTitulo, erroCorpo = r.erroCorpo, erroImagem = r.erroImagem) }
            }
        }
    }

    fun excluir(m: ModeloMensagem) {
        viewModelScope.launch { reportar.protegido("Modelo com imagem", "Não foi possível excluir o modelo.") { excluir(m.id) } }
    }
}
