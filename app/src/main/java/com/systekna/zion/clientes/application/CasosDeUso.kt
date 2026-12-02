package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.Aniversario
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.FonteDeContatos
import com.systekna.zion.clientes.domain.ResumoImportacao
import com.systekna.zion.clientes.domain.Telefone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.text.Normalizer

/** Lê os contatos do aparelho e grava os que ainda não existem (por celular normalizado). */
class ImportarContatos(
    private val fonte: FonteDeContatos,
    private val repositorio: ClienteRepository,
    private val relogio: () -> Instant = Instant::now,
) {
    suspend operator fun invoke(): ResumoImportacao {
        val chaves = repositorio.chavesExistentes().toMutableSet()
        var importados = 0
        var jaExistiam = 0
        var semTelefone = 0
        for (contato in fonte.lerContatos()) {
            // Preferência pelo celular; sem tipo mobile, usa o primeiro número válido da lista.
            val telefones = contato.telefones.filter { Telefone.somenteDigitos(it.numero).isNotEmpty() }
            val escolhido = telefones.firstOrNull { it.ehCelular } ?: telefones.firstOrNull()
            if (escolhido == null) {
                semTelefone++
                continue
            }
            val celular = Telefone.normalizar(escolhido.numero)
            val chave = Telefone.chave(celular)
            if (!chaves.add(chave)) {
                jaExistiam++
                continue
            }
            val nome = contato.nome.trim().ifEmpty { Telefone.formatar(celular) }
            repositorio.inserir(Cliente.novo(nome, celular, Aniversario.parse(contato.aniversario), relogio()))
            importados++
        }
        return ResumoImportacao(importados, jaExistiam, semTelefone)
    }
}

/** Lista clientes ordenados por nome, com busca por nome (sem acento) ou parte do celular. */
class ListarClientes(private val repositorio: ClienteRepository) {
    operator fun invoke(busca: String = ""): Flow<List<Cliente>> =
        repositorio.observarTodos().map { todos -> filtrar(todos, busca) }

    internal fun filtrar(todos: List<Cliente>, busca: String): List<Cliente> {
        val ordenados = todos.sortedBy { semAcento(it.nome) }
        val termo = semAcento(busca.trim())
        if (termo.isEmpty()) return ordenados
        val digitos = Telefone.somenteDigitos(busca)
        return ordenados.filter { c ->
            semAcento(c.nome).contains(termo) || (digitos.isNotEmpty() && c.celular.contains(digitos))
        }
    }

    private fun semAcento(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
}

/** Resultado de [SalvarCliente]. */
sealed interface ResultadoSalvar {
    data class Sucesso(val cliente: Cliente) : ResultadoSalvar
    data class Invalido(val erroNome: String?, val erroCelular: String?) : ResultadoSalvar
}

/** Valida e grava (cria quando [id] é nulo/zero, senão atualiza). Impede celular duplicado. */
class SalvarCliente(
    private val repositorio: ClienteRepository,
    private val relogio: () -> Instant = Instant::now,
) {
    suspend operator fun invoke(id: String?, nome: String, celular: String, aniversario: Aniversario?): ResultadoSalvar {
        val nomeLimpo = nome.trim()
        val erroNome = if (nomeLimpo.isEmpty()) "Informe o nome" else null
        var erroCelular = when {
            celular.isBlank() -> "Informe o celular"
            !Telefone.valido(celular) -> "Celular inválido. Use DDD + número"
            else -> null
        }
        if (erroCelular == null) {
            val existente = repositorio.buscarPorChave(Telefone.chave(celular))
            if (existente != null && existente.id != id) {
                erroCelular = "Já existe um cliente com este celular (${existente.nome})"
            }
        }
        if (erroNome != null || erroCelular != null) return ResultadoSalvar.Invalido(erroNome, erroCelular)

        val agora = relogio()
        val celularNormalizado = Telefone.normalizar(celular)
        val atual = id?.let { repositorio.buscarPorId(it) }
        val cliente = if (atual == null) {
            Cliente.novo(nomeLimpo, celularNormalizado, aniversario, agora, id = id ?: java.util.UUID.randomUUID().toString())
                .also { repositorio.inserir(it) }
        } else {
            atual.copy(nome = nomeLimpo, celular = celularNormalizado, aniversario = aniversario, atualizadoEm = agora.toString())
                .also { repositorio.atualizar(it) }
        }
        return ResultadoSalvar.Sucesso(cliente)
    }
}

class ExcluirCliente(private val repositorio: ClienteRepository) {
    suspend operator fun invoke(id: String) = repositorio.excluir(id)
}

/**
 * Exclui vários clientes de uma vez (transação no repositório). Devolve quantos foram de fato removidos.
 * Fila de envio ativa: ela já pula cliente que sumiu da base (ver EnvioViewModel), então nada a fazer aqui.
 */
class ExcluirClientes(private val repositorio: ClienteRepository) {
    suspend operator fun invoke(ids: Collection<String>): Int =
        if (ids.isEmpty()) 0 else repositorio.excluirVarios(ids)
}
