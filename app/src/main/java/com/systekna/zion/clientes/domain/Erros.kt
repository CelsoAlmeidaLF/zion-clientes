package com.systekna.zion.clientes.domain

/**
 * Registro de erros para auditoria do APK (Configurações > Diagnóstico). Cada item é uma exceção capturada pelo app:
 * tratada por um try/catch (o app continuou aberto) ou queda pega pelo UncaughtExceptionHandler (o app fechou).
 *
 * PRIVACIDADE: nunca entram nome, telefone, aniversário, texto de mensagem nem PIN. A [mensagem] passa por
 * [FiltroPrivacidade] e a [stack] só tem nomes de classe, método, arquivo e linha (nunca a mensagem das exceções).
 */
data class RegistroErro(
    /** Instante ISO-8601 em UTC. */
    val quando: String,
    val versao: String,
    val codigo: Long,
    /** Tela ou fluxo onde ocorreu, por exemplo "Importar contatos". */
    val origem: String,
    /** Nome completo da classe da exceção. */
    val tipo: String,
    val mensagem: String,
    val stack: String,
    val tratado: Boolean,
) {
    val situacao: String get() = if (tratado) "Tratado" else "Fechou o app"

    /** "02/12/2026 14:35:07" no fuso do aparelho; se o instante estiver ilegível, devolve o texto cru. */
    fun quandoLocal(zona: java.time.ZoneId = java.time.ZoneId.systemDefault()): String = try {
        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").format(java.time.Instant.parse(quando).atZone(zona))
    } catch (_: Exception) { quando }

    fun texto(): String = buildString {
        appendLine("Quando: $quando")
        appendLine("Versão: $versao (código $codigo)")
        appendLine("Onde: $origem")
        appendLine("Situação: ${if (tratado) "tratado (o app continuou aberto)" else "fechou o app"}")
        appendLine("Tipo: $tipo")
        appendLine("Mensagem: ${mensagem.ifEmpty { "(sem mensagem)" }}")
        appendLine("Pilha:")
        append(stack)
    }
}

/** O que o diálogo "Algo deu errado" mostra: frase simples, tipo e mensagem curta; [detalhes] é o texto completo. */
data class ErroVisivel(val frase: String, val tipo: String, val mensagem: String, val detalhes: String) {
    /** Tipo sem o pacote, por exemplo "SQLiteConstraintException". */
    val tipoCurto: String get() = tipo.substringAfterLast('.')
}

/**
 * Porta de saída: guarda os registros de erro no aparelho (arquivo interno, fora do Room e de qualquer exportação).
 * Nenhuma operação lança: registrar um erro nunca pode causar outro.
 */
interface RegistroErros {
    fun registrar(erro: RegistroErro)

    /** Do mais recente para o mais antigo. */
    fun listar(): List<RegistroErro>

    fun apagarTudo()

    /** true se o app fechou (queda) desde a última vez que a pessoa viu o aviso. */
    fun quedaPendente(): Boolean

    fun marcarQuedaVista()
}

/** Porta de saída: o que o aparelho informa sobre si (modelo e versão do Android). */
interface LeitorAparelho {
    fun modelo(): String
    fun api(): Int
}

/** O que o cabeçalho do diagnóstico mostra: versão do app, aparelho e estado do bloqueio. Nada pessoal. */
data class SituacaoAparelho(
    val versao: String, val codigo: Long, val aparelho: String, val api: Int, val pinLigado: Boolean, val biometriaLigada: Boolean,
) {
    fun cabecalho(): String = TextoDiagnostico.cabecalho(versao, codigo, aparelho, api, pinLigado, biometriaLigada)
}

/** Remove de uma mensagem de exceção o que possa ser dado pessoal. Tudo é feito para errar pelo lado de mascarar. */
object FiltroPrivacidade {
    const val MAX_MENSAGEM = 200

    private val conteudoValores = Regex("ContentValues", RegexOption.IGNORE_CASE)
    private val email = Regex("""[^\s@'"]+@[^\s@'"]+""")
    private val aspas = Regex("""'[^']*'|"[^"]*"""")
    // Campo nomeado seguido do valor (que pode ter espaços): nome=Joao Silva, celular: 11..., texto=Oi tudo bem
    private val campo = Regex(
        """\b(nome|name|display_name|celular|telefone|phone|number|numero|aniversario|birthday|start_date|corpo|texto|text|body|mensagem|pin)\s*[=:]\s*[^,;)\]}]+""",
        RegexOption.IGNORE_CASE,
    )
    // Sequência com dígitos e separadores comuns de telefone/data; só mascara se tiver 8 ou mais dígitos.
    private val numeros = Regex("""\+?\d[\d ().\-/]*\d|\d""")
    // SQLiteConstraintException & cia: o SQLite pode listar valores ("... values ..."); fica só o início da frase.
    private val valoresSql = Regex("""\s*\bvalues?\b.*$""", RegexOption.IGNORE_CASE)

    /** [tipo] = nome completo da classe da exceção (exceções do SQLite têm a mensagem reduzida ao motivo). */
    fun mensagem(bruta: String?, tipo: String = ""): String {
        val s = bruta?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (s.isEmpty()) return ""
        if (conteudoValores.containsMatchIn(s)) return "[conteúdo omitido]"
        var r = s
        if (tipo.contains("SQLite", ignoreCase = true)) {
            // "UNIQUE constraint failed: clientes.chave_celular (code 2067 ...)" -> o motivo, sem o que vem depois.
            r = valoresSql.replace(r.substringBefore(" (code"), "")
        }
        r = aspas.replace(r, "'…'")
        r = email.replace(r, "[email]")
        r = campo.replace(r) { "${it.groupValues[1]}=[omitido]" }
        r = numeros.replace(r) { if (it.value.count { c -> c in '0'..'9' } >= 8) "[número]" else it.value }
        return if (r.length > MAX_MENSAGEM) r.take(MAX_MENSAGEM) + "…" else r
    }
}

/** Monta o texto da pilha só com nomes de código: classe da exceção e das causas, e os frames. Sem mensagens. */
object Pilha {
    const val MAX_FRAMES = 60
    const val MAX_CAUSAS = 6

    fun texto(erro: Throwable): String = buildString {
        var atual: Throwable? = erro
        val vistos = ArrayList<Throwable>()
        var n = 0
        while (atual != null && vistos.none { it === atual } && n < MAX_CAUSAS) {
            vistos.add(atual)
            appendLine(if (n == 0) atual.javaClass.name else "Caused by: ${atual.javaClass.name}")
            val frames = atual.stackTrace
            frames.take(MAX_FRAMES).forEach { appendLine("    at $it") }
            if (frames.size > MAX_FRAMES) appendLine("    ... mais ${frames.size - MAX_FRAMES} linhas")
            atual = atual.cause
            n++
        }
        if (atual != null && vistos.none { it === atual }) appendLine("... mais causas omitidas")
    }.trimEnd()
}

/** Texto único (para copiar/compartilhar) com o cabeçalho do aparelho e os registros, até [limite] caracteres. */
object TextoDiagnostico {
    /** Cabe com folga no limite de ~1 MB das transações do Android (área de transferência e compartilhar). */
    const val LIMITE = 100_000

    fun cabecalho(versao: String, codigo: Long, aparelho: String, api: Int, pinLigado: Boolean, biometriaLigada: Boolean): String =
        "ZION Clientes $versao (código $codigo)\nAparelho: $aparelho, Android API $api\n" +
            "PIN: ${if (pinLigado) "ligado" else "desligado"}, biometria: ${if (biometriaLigada) "ligada" else "desligada"}"

    /** Os mais recentes primeiro; para ao estourar [limite] (avisando quantos ficaram de fora). */
    fun tudo(cabecalho: String, registros: List<RegistroErro>, limite: Int = LIMITE): String = buildString {
        appendLine(cabecalho)
        appendLine("Registros: ${registros.size}")
        var usados = 0
        for (r in registros) {
            val bloco = "\n----------\n" + r.texto() + "\n"
            if (length + bloco.length > limite && usados > 0) break
            append(bloco)
            usados++
        }
        if (usados < registros.size) appendLine("\n(${registros.size - usados} registros mais antigos ficaram de fora)")
    }.trimEnd()
}

/** Formato de gravação de um registro: linhas chave=valor, com \ e quebra de linha escapadas. */
object FormatoRegistro {
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "")
    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                sb.append(if (s[i + 1] == 'n') '\n' else s[i + 1]); i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    fun serializar(r: RegistroErro): String = listOf(
        "quando" to r.quando, "versao" to r.versao, "codigo" to r.codigo.toString(), "origem" to r.origem,
        "tipo" to r.tipo, "mensagem" to r.mensagem, "stack" to r.stack, "tratado" to r.tratado.toString(),
    ).joinToString("\n") { (k, v) -> "$k=${esc(v)}" }

    /** null se o texto estiver corrompido (o arquivo é ignorado, nunca derruba a tela). */
    fun ler(texto: String): RegistroErro? {
        val m = texto.lines().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to unesc(l.substring(it + 1)) } }.toMap()
        return RegistroErro(
            quando = m["quando"] ?: return null,
            versao = m["versao"] ?: return null,
            codigo = m["codigo"]?.toLongOrNull() ?: return null,
            origem = m["origem"] ?: return null,
            tipo = m["tipo"] ?: return null,
            mensagem = m["mensagem"] ?: "",
            stack = m["stack"] ?: "",
            tratado = m["tratado"]?.toBooleanStrictOrNull() ?: return null,
        )
    }
}
