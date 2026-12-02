package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.ErroVisivel
import com.systekna.zion.clientes.domain.FiltroPrivacidade
import com.systekna.zion.clientes.domain.Pilha
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _visivel = MutableStateFlow<ErroVisivel?>(null)

    /** O erro que o diálogo "Algo deu errado" deve mostrar agora (null = nenhum). A tela só o exibe com o app destrancado. */
    val visivel: StateFlow<ErroVisivel?> = _visivel.asStateFlow()

    /** Fecha o diálogo "Algo deu errado" (o registro continua guardado). */
    fun dispensar() { _visivel.value = null }

    /**
     * Erro tratado: o app continua aberto. [frase] explica em português simples o que não deu certo.
     * Com [mostrar] o diálogo "Algo deu errado" é aberto; sem ele, só vai para o registro (a tela já explica por conta própria).
     */
    fun tratado(origem: String, frase: String, erro: Throwable, mostrar: Boolean = true): ErroVisivel {
        val r = montar(origem, erro, tratado = true)
        gravar(r, erro)
        return ErroVisivel(frase, r.tipo, r.mensagem, r.texto()).also { if (mostrar) _visivel.value = it }
    }

    /** Queda: chamada pelo UncaughtExceptionHandler, na thread que morreu. */
    fun queda(thread: String, erro: Throwable) {
        gravar(montar("${fluxo.nome} (thread $thread)", erro, tratado = false), erro, dedupe = false)
    }

    // Mensagem e pilha são lidas separadas: se uma lançar (getMessage()/getStackTrace() sobrescritos), a outra ainda sai,
    // e o registro nunca deixa de existir (no mínimo o tipo, com "pilha indisponível").
    private fun montar(origem: String, erro: Throwable, tratado: Boolean): RegistroErro {
        val tipo = erro.javaClass.name
        val mensagem = try { FiltroPrivacidade.mensagem(erro.message, tipo) } catch (_: Throwable) { "" }
        val pilha = try { Pilha.texto(erro) } catch (_: Throwable) { "(pilha indisponível)" }
        return try {
            RegistroErro(quando = relogio().toString(), versao = versao, codigo = codigo, origem = origem, tipo = tipo, mensagem = mensagem, stack = pilha, tratado = tratado)
        } catch (_: Throwable) {
            RegistroErro("", versao, codigo, origem, tipo, "", "(pilha indisponível)", tratado)
        }
    }

    private fun gravar(r: RegistroErro, erro: Throwable, dedupe: Boolean = true) {
        try {
            val chave = r.tipo + "|" + primeiroFrame(erro)
            val agora = relogio().toEpochMilli()
            synchronized(this) {
                if (dedupe && chave == ultimaChave && agora - ultimoEm < 3_000) return
                ultimaChave = chave; ultimoEm = agora
            }
            registro.registrar(r)
        } catch (_: Throwable) { /* registrar nunca pode causar outro erro */ }
    }
}

/** Primeiro frame da pilha, ou "" se a pilha não puder ser lida (getStackTrace() que lança não pode impedir o registro). */
private fun primeiroFrame(erro: Throwable): String = try { erro.stackTrace.firstOrNull()?.toString() ?: "" } catch (_: Throwable) { "" }

/**
 * Executa [bloco] e devolve o resultado; em falha registra e entrega o [ErroVisivel] a [aoFalhar] (devolve null).
 * CancellationException passa adiante (cancelar uma coroutine não é erro). Pega também Error (falta de memória,
 * classe removida pelo R8): é melhor mostrar o diálogo do que fechar o app no meio de um fluxo.
 */
suspend fun <T> ReportarErro?.protegido(origem: String, frase: String, aoFalhar: (ErroVisivel) -> Unit = {}, bloco: suspend () -> T): T? =
    try {
        bloco()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        aoFalhar(visivelDe(origem, frase, e))
        null
    }

/** Versão sem suspensão de [protegido], para toques que fazem o trabalho na hora (abrir app, copiar). */
fun <T> ReportarErro?.protegidoSimples(origem: String, frase: String, aoFalhar: (ErroVisivel) -> Unit = {}, bloco: () -> T): T? =
    try {
        bloco()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        aoFalhar(visivelDe(origem, frase, e))
        null
    }

private fun ReportarErro?.visivelDe(origem: String, frase: String, e: Throwable): ErroVisivel =
    this?.tratado(origem, frase, e) ?: ErroVisivel(frase, e.javaClass.name, FiltroPrivacidade.mensagem(e.message, e.javaClass.name), Pilha.texto(e))
