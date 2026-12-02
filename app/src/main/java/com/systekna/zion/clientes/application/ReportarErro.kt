package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.ErroVisivel
import com.systekna.zion.clientes.domain.FiltroPrivacidade
import com.systekna.zion.clientes.domain.Pilha
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/** Tela atual (o nome amigável do fluxo), para os registros de queda dizerem "onde". Nunca guarda dado de cliente. */
class FluxoAtual {
    @Volatile var nome: String = "Início do app"
        private set

    /** [rota] é o padrão da rota de navegação ("form?id={id}"), nunca o valor do argumento. */
    fun rota(rota: String?) {
        nome = when (rota?.substringBefore('?')) {
            "lista" -> "Lista de clientes"
            "form" -> "Cadastro ou ficha do cliente"
            "modelos" -> "Modelos de mensagem"
            "aniversariantes" -> "Aniversariantes"
            "fila" -> "Fila de envio"
            "configuracoes" -> "Configurações"
            "importar" -> "Importar contatos"
            "erros" -> "Registro de erros"
            else -> "Início do app"
        }
    }
}

/**
 * Transforma uma exceção em registro de auditoria (com filtro de privacidade) e no que o diálogo "Algo deu errado"
 * mostra. Também registra a queda (o app fechou). Nunca lança.
 */
class ReportarErro(
    private val registro: RegistroErros,
    private val versao: String,
    private val codigo: Long,
    private val relogio: () -> Instant = Instant::now,
    private val fluxo: FluxoAtual = FluxoAtual(),
) {
    // Mesmo erro vindo de vários observadores do banco ao mesmo tempo: grava uma vez só (janela de 3 s).
    private var ultimaChave: String? = null
    private var ultimoEm: Long = 0

    /** Erro tratado: o app continua aberto. [frase] explica em português simples o que não deu certo. */
    fun tratado(origem: String, frase: String, erro: Throwable): ErroVisivel {
        val r = montar(origem, erro, tratado = true)
        gravar(r, erro)
        return ErroVisivel(frase, r.tipo, r.mensagem, r.texto())
    }

    /** Queda: chamada pelo UncaughtExceptionHandler, na thread que morreu. */
    fun queda(thread: String, erro: Throwable) {
        gravar(montar("${fluxo.nome} (thread $thread)", erro, tratado = false), erro, dedupe = false)
    }

    private fun montar(origem: String, erro: Throwable, tratado: Boolean) = try {
        RegistroErro(
            quando = relogio().toString(), versao = versao, codigo = codigo, origem = origem,
            tipo = erro.javaClass.name, mensagem = FiltroPrivacidade.mensagem(erro.message),
            stack = Pilha.texto(erro), tratado = tratado,
        )
    } catch (e: Throwable) {
        RegistroErro(relogio().toString(), versao, codigo, origem, erro.javaClass.name, "", "", tratado)
    }

    private fun gravar(r: RegistroErro, erro: Throwable, dedupe: Boolean = true) {
        try {
            val chave = r.tipo + "|" + (erro.stackTrace.firstOrNull()?.toString() ?: "")
            val agora = relogio().toEpochMilli()
            synchronized(this) {
                if (dedupe && chave == ultimaChave && agora - ultimoEm < 3_000) return
                ultimaChave = chave; ultimoEm = agora
            }
            registro.registrar(r)
        } catch (_: Throwable) { /* registrar nunca pode causar outro erro */ }
    }
}

/**
 * Executa [bloco] e devolve o resultado; em falha registra e entrega o [ErroVisivel] a [aoFalhar] (devolve null).
 * CancellationException passa adiante (cancelar uma coroutine não é erro).
 */
suspend fun <T> ReportarErro?.protegido(origem: String, frase: String, aoFalhar: (ErroVisivel) -> Unit, bloco: suspend () -> T): T? =
    try {
        bloco()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        aoFalhar(this?.tratado(origem, frase, e) ?: ErroVisivel(frase, e.javaClass.name, FiltroPrivacidade.mensagem(e.message), Pilha.texto(e)))
        null
    }
