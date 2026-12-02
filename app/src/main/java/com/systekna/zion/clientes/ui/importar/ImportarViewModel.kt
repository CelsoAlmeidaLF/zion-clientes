package com.systekna.zion.clientes.ui.importar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ImportarContatos
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.protegido
import com.systekna.zion.clientes.domain.ResumoImportacao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface ImportarEstado {
    data object Explicacao : ImportarEstado
    /** Permissão negada; [definitivo] = o sistema não mostrará mais o diálogo (só pelas configurações). */
    data class Negada(val definitivo: Boolean) : ImportarEstado
    data object Importando : ImportarEstado
    data class Concluido(val resumo: ResumoImportacao) : ImportarEstado
    /** [mensagem] é uma frase fixa; [tipo] é o nome curto da exceção (os detalhes ficam no registro de erros). */
    data class Erro(val mensagem: String, val tipo: String = "") : ImportarEstado
}

class ImportarViewModel(
    private val importarContatos: ImportarContatos,
    private val reportar: ReportarErro? = null,
) : ViewModel() {
    private val _estado = MutableStateFlow<ImportarEstado>(ImportarEstado.Explicacao)
    val estado: StateFlow<ImportarEstado> = _estado

    fun negada(definitivo: Boolean) { _estado.value = ImportarEstado.Negada(definitivo) }

    fun reiniciar() { _estado.value = ImportarEstado.Explicacao }

    fun importar() {
        if (_estado.value == ImportarEstado.Importando) return
        _estado.value = ImportarEstado.Importando
        viewModelScope.launch {
            val resultado = reportar.protegido(
                ORIGEM, FRASE, aoFalhar = { _estado.value = ImportarEstado.Erro(FRASE, it.tipoCurto) },
            ) {
                try {
                    ImportarEstado.Concluido(importarContatos())
                } catch (e: SecurityException) {
                    // A permissão foi retirada no meio do caminho: não é falha do app, volta ao pedido (e fica no registro).
                    reportar?.tratado(ORIGEM, "Sem permissão para ler os contatos.", e, mostrar = false)
                    ImportarEstado.Negada(definitivo = true)
                }
            }
            if (resultado != null) _estado.value = resultado
        }
    }

    private companion object {
        const val ORIGEM = "Importar contatos"
        const val FRASE = "Não foi possível importar os contatos."
    }
}
