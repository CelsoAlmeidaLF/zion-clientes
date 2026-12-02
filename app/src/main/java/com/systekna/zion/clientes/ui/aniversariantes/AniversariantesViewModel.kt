package com.systekna.zion.clientes.ui.aniversariantes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.domain.Aniversariantes
import com.systekna.zion.clientes.domain.Cliente
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

enum class Periodo { HOJE, SEMANA }

class AniversariantesViewModel(
    listar: ListarClientes,
    private val hoje: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {
    private val _periodo = MutableStateFlow(Periodo.HOJE)
    val periodo: StateFlow<Periodo> = _periodo

    /** null enquanto o banco não respondeu. */
    val lista: StateFlow<List<Cliente>?> = combine(listar(""), _periodo) { todos, p ->
        val d = hoje()
        if (p == Periodo.HOJE) Aniversariantes.deHoje(todos, d) else Aniversariantes.daSemana(todos, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun escolher(p: Periodo) { _periodo.value = p }
}
