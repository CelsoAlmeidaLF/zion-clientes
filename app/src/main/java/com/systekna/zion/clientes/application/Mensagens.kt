package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.AbridorWhatsApp
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.domain.Mensagem
import com.systekna.zion.clientes.domain.ModeloMensagem
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.domain.ResultadoAbertura
import com.systekna.zion.clientes.domain.WhatsAppLink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Modelos ordenados por título (sem diferenciar maiúsculas). */
class ListarModelos(private val repositorio: ModeloRepository) {
    operator fun invoke(): Flow<List<ModeloMensagem>> =
        repositorio.observarTodos().map { l -> l.sortedBy { it.titulo.lowercase() } }
}

sealed interface ResultadoSalvarModelo {
    data class Sucesso(val modelo: ModeloMensagem) : ResultadoSalvarModelo
    data class Invalido(val erroTitulo: String?, val erroCorpo: String?) : ResultadoSalvarModelo
}

/** Cria (id nulo) ou edita um modelo. Título e corpo obrigatórios, com limite de tamanho. */
class SalvarModelo(
    private val repositorio: ModeloRepository,
    private val relogio: () -> Instant = Instant::now,
) {
    suspend operator fun invoke(id: String?, titulo: String, corpo: String): ResultadoSalvarModelo {
        val t = titulo.trim()
        val c = corpo.trim()
        val erroTitulo = when {
            t.isEmpty() -> "Informe o título"
            t.length > ModeloMensagem.TITULO_MAX -> "Use até ${ModeloMensagem.TITULO_MAX} caracteres"
            else -> null
        }
        val erroCorpo = when {
            c.isEmpty() -> "Escreva o texto da mensagem"
            c.length > ModeloMensagem.CORPO_MAX -> "Use até ${ModeloMensagem.CORPO_MAX} caracteres"
            else -> null
        }
        if (erroTitulo != null || erroCorpo != null) return ResultadoSalvarModelo.Invalido(erroTitulo, erroCorpo)
        val agora = relogio()
        val atual = id?.let { repositorio.buscarPorId(it) }
        val modelo = if (atual == null) {
            ModeloMensagem.novo(t, c, agora).also { repositorio.inserir(it) }
        } else {
            atual.copy(titulo = t, corpo = c, atualizadoEm = agora.toString()).also { repositorio.atualizar(it) }
        }
        return ResultadoSalvarModelo.Sucesso(modelo)
    }
}

class ExcluirModelo(private val repositorio: ModeloRepository) {
    suspend operator fun invoke(id: String) = repositorio.excluir(id)
}

/**
 * Abre o WhatsApp com o texto pronto (nunca envia) e, só se abriu, grava a data de hoje como
 * "última mensagem" do cliente. O texto da mensagem não é guardado em lugar nenhum.
 */
class AbrirMensagem(
    private val clientes: ClienteRepository,
    private val abridor: AbridorWhatsApp,
    private val hoje: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) },
) {
    /** Texto final já pronto (edição livre do usuário). */
    suspend fun comTexto(cliente: Cliente, texto: String): ResultadoAbertura {
        if (texto.length > Mensagem.LIMITE) return ResultadoAbertura.TEXTO_LONGO
        val url = WhatsAppLink.url(cliente.celular, texto) ?: return ResultadoAbertura.FALHA
        val r = abridor.abrir(url)
        if (r == ResultadoAbertura.ABERTO) clientes.registrarUltimaMensagem(cliente.id, hoje().toString())
        return r
    }

    /** Renderiza o corpo do modelo com os dados do cliente e abre. */
    suspend fun comModelo(cliente: Cliente, corpo: String): ResultadoAbertura =
        comTexto(cliente, Mensagem.renderizar(corpo, cliente))
}
