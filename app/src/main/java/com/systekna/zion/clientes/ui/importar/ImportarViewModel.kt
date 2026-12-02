package com.systekna.zion.clientes.ui.importar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ImportarContatos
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
    data class Erro(val mensagem: String) : ImportarEstado
}

class ImportarViewModel(private val importarContatos: ImportarContatos) : ViewModel() {
    private val _estado = MutableStateFlow<ImportarEstado>(ImportarEstado.Explicacao)
    val estado: StateFlow<ImportarEstado> = _estado

    fun negada(definitivo: Boolean) { _estado.value = ImportarEstado.Negada(definitivo) }

    fun reiniciar() { _estado.value = ImportarEstado.Explicacao }

    fun importar() {
        if (_estado.value == ImportarEstado.Importando) return
        _estado.value = ImportarEstado.Importando
        viewModelScope.launch {
            _estado.value = try {
                ImportarEstado.Concluido(importarContatos())
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: SecurityException) {
                ImportarEstado.Negada(definitivo = true)
            } catch (e: Throwable) {
                ImportarEstado.Erro(e.message ?: "Falha ao importar os contatos")
            }
        }
    }
}
