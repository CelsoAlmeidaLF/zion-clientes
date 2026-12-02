package com.systekna.zion.clientes.ui.diagnostico

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ConsultarDiagnostico
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.SituacaoAparelho
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** O que a tela Registro de erros mostra. [detalhe] != null = a pessoa está vendo um registro só. */
data class ErrosUi(
    val carregando: Boolean = true,
    val registros: List<RegistroErro> = emptyList(),
    val situacao: SituacaoAparelho? = null,
    val detalhe: RegistroErro? = null,
    val confirmandoApagar: Boolean = false,
    /** A leitura do registro falhou (a tela diz em uma frase; o erro em si não pode se perder em silêncio). */
    val falhou: Boolean = false,
    /** "Apagar tudo" não apagou (tudo ou parte): a lista continua mostrando o que ainda está gravado. A tela mostra e consome. */
    val avisoApagar: String? = null,
)

/**
 * Tela Configurações > Diagnóstico > Registro de erros. Só existe com o app destrancado (a rota está no NavHost, que sai
 * da composição ao trancar). Abrir a tela já conta como "vi o aviso de queda".
 */
class ErrosViewModel(
    private val consultar: ConsultarDiagnostico,
    private val reportar: ReportarErro? = null,
    abrirUltimo: Boolean = false,
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _ui = MutableStateFlow(ErrosUi())
    val ui: StateFlow<ErrosUi> = _ui.asStateFlow()

    init { carregar(abrirUltimo) }

    private fun carregar(abrirUltimo: Boolean = false) {
        viewModelScope.launch {
            val dados = reportar.protegido("Registro de erros", "Não foi possível ler o registro de erros.", aoFalhar = {
                _ui.update { it.copy(carregando = false, falhou = true) }
            }) {
                withContext(io) {
                    consultar.marcarQuedaVista()
                    consultar.registros() to consultar.situacao()
                }
            } ?: return@launch
            _ui.update {
                it.copy(
                    carregando = false, falhou = false, registros = dados.first, situacao = dados.second,
                    detalhe = if (abrirUltimo) dados.first.firstOrNull() else it.detalhe,
                )
            }
        }
    }

    fun abrir(r: RegistroErro) = _ui.update { it.copy(detalhe = r) }

    fun fecharDetalhe() = _ui.update { it.copy(detalhe = null) }

    fun pedirApagar() = _ui.update { it.copy(confirmandoApagar = true) }

    fun cancelarApagar() = _ui.update { it.copy(confirmandoApagar = false) }

    fun apagarTudo() {
        viewModelScope.launch {
            // Apaga e relê do disco: a tela mostra o que realmente ficou gravado (delete() pode falhar sem lançar).
            val restantes = reportar.protegido("Registro de erros", "Não foi possível apagar o registro de erros.") {
                withContext(io) { consultar.apagarTudo(); consultar.registros() }
            }
            _ui.update {
                it.copy(
                    confirmandoApagar = false,
                    registros = restantes ?: it.registros,
                    detalhe = if (restantes?.isEmpty() == true) null else it.detalhe,
                    avisoApagar = if (restantes?.isEmpty() == true) null else "Não foi possível apagar todos os erros.",
                )
            }
        }
    }

    fun consumirAvisoApagar() = _ui.update { it.copy(avisoApagar = null) }

    /** Texto de um registro, com o cabeçalho do aparelho. */
    fun textoUm(r: RegistroErro): String = consultar.textoUm(r)

    /** Texto de todos os registros (até o limite de tamanho). */
    fun textoTudo(): String = consultar.textoTudo()
}
