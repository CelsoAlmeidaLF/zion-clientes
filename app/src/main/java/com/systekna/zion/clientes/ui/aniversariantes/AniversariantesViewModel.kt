package com.systekna.zion.clientes.ui.aniversariantes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.systekna.zion.clientes.application.FRASE_LEITURA
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.application.protegidoNaLeitura
import com.systekna.zion.clientes.domain.Aniversariantes
import com.systekna.zion.clientes.domain.Cliente
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

enum class Periodo { HOJE, SEMANA }

class AniversariantesViewModel(
    listar: ListarClientes,
    private val hoje: () -> LocalDate = { LocalDate.now() },
    private val reportar: ReportarErro? = null,
) : ViewModel() {
    private val _periodo = MutableStateFlow(Periodo.HOJE)
    val periodo: StateFlow<Periodo> = _periodo

    private val tentativa = MutableStateFlow(0)
    private val _erroLeitura = MutableStateFlow(false)

    /** A leitura do banco falhou: a tela diz isso e oferece "Tentar de novo" (não finge "ninguém faz aniversário"). */
    val erroLeitura: StateFlow<Boolean> = _erroLeitura

    fun tentarDeNovo() { _erroLeitura.value = false; tentativa.update { it + 1 } }

    /** null enquanto o banco não respondeu. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lista: StateFlow<List<Cliente>?> = tentativa.flatMapLatest {
        combine(listar(""), _periodo) { todos, p ->
            val d = hoje()
            if (p == Periodo.HOJE) Aniversariantes.deHoje(todos, d) else Aniversariantes.daSemana(todos, d)
        }
            .onEach { _erroLeitura.value = false }
            .protegidoNaLeitura(reportar, "Ler aniversariantes", FRASE_LEITURA) { _erroLeitura.value = true }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun escolher(p: Periodo) { _periodo.value = p }
}
