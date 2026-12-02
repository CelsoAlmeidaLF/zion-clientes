package com.systekna.zion.clientes.domain

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Formatos de exportação de clientes suportados 100% offline. */
enum class FormatoExportacao(val rotulo: String, val extensao: String, val mimeType: String) {
    XLSX("Excel (.xlsx)", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("Planilha (.csv)", "csv", "text/csv"),
    JSON("Backup (.json)", "json", "application/json"),
}

data class ArquivoExportado(
    val nomeSugerido: String,
    val mimeType: String,
    val bytes: ByteArray,
    val totalClientes: Int,
)

data class ResumoImportacaoBackup(
    val importados: Int,
    val jaExistiam: Int,
    val ignorados: Int,
)

data class RegistroBackupCliente(
    val nome: String,
    val celular: String,
    val aniversario: String? = null,
    val ultimaMensagem: String? = null,
) {
    /** Privacidade: sem dados pessoais em toString. */
    override fun toString() = "RegistroBackupCliente([omitido])"
}

/**
 * Porta de saída para gravar/ler arquivos escolhidos pelo usuário via Storage Access Framework (SAF).
 * Zero permissões de armazenamento; só aceita URIs content:// do seletor do sistema.
 */
interface ArquivosExportacao {
    /** false se o sistema não abriu o destino; falha de E/S sobe como exceção (o chamador registra o erro). */
    suspend fun gravar(uri: String, bytes: ByteArray): Boolean
    /** Devolve null se não existir, não for content:// ou exceder [maxBytes] (proteção anti-DoS/OOM). */
    suspend fun lerTexto(uri: String, maxBytes: Int = MAX_BYTES_BACKUP): String?

    companion object {
        const val MAX_BYTES_BACKUP = 10 * 1024 * 1024 // 10 MB
    }
}

/**
 * Serialização pura (domain, sem dependências externas) para CSV, JSON e Excel (.xlsx OOXML).
 * Aplica neutralização contra CSV/Excel Formula Injection (CWE-1236) em todas as células de texto.
 */
object ExportadorClientes {
    private val CABECALHO = listOf("id", "nome", "celular", "aniversario", "ultima_mensagem", "criado_em", "atualizado_em")
    private val CARACTERES_FORMULA = charArrayOf('=', '+', '-', '@', '\t', '\r')

    fun nomeArquivo(formato: FormatoExportacao, data: LocalDate): String =
        "zion-clientes-%04d-%02d-%02d.%s".format(data.year, data.monthValue, data.dayOfMonth, formato.extensao)

    /** Neutraliza CSV/Spreadsheet Formula Injection (CWE-1236) prefixando com apóstrofo simples. */
    fun neutralizarFormula(valor: String): String {
        if (valor.isEmpty()) return valor
        val primeiro = valor.first()
        val primeiroSemEspaco = valor.trimStart().firstOrNull()
        return if (primeiro in CARACTERES_FORMULA || (primeiroSemEspaco != null && primeiroSemEspaco in CARACTERES_FORMULA)) {
            "'$valor"
        } else {
            valor
        }
    }

    fun exportar(clientes: List<Cliente>, formato: FormatoExportacao, geradoEm: Instant, data: LocalDate): ArquivoExportado {
        val bytes = when (formato) {
            FormatoExportacao.CSV -> paraCsv(clientes)
            FormatoExportacao.JSON -> paraJson(clientes, geradoEm)
            FormatoExportacao.XLSX -> paraXlsx(clientes)
        }
        return ArquivoExportado(nomeArquivo(formato, data), formato.mimeType, bytes, clientes.size)
    }

    /** CSV UTF-8 com BOM e separador ';' (padrão Excel PT-BR) + proteção RFC-4180 e CWE-1236. */
    fun paraCsv(clientes: List<Cliente>): ByteArray {
        val sb = StringBuilder("\uFEFF")
        sb.append(CABECALHO.joinToString(";")).append("\r\n")
        for (c in clientes) {
            val colunas = listOf(
                c.id,
                c.nome,
                Telefone.formatar(c.celular),
                c.aniversario?.serializar().orEmpty(),
                c.ultimaMensagem.orEmpty(),
                c.criadoEm,
                c.atualizadoEm,
            )
            sb.append(colunas.joinToString(";") { celulaCsv(it) }).append("\r\n")
        }
        return sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    /** JSON estruturado (schemaVersion 1), 100% compatível com restauração e integração ZION Agenda. */
    fun paraJson(clientes: List<Cliente>, geradoEm: Instant): ByteArray {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"schemaVersion\": 1,\n")
        sb.append("  \"app\": \"zion-clientes\",\n")
        sb.append("  \"exportadoEm\": ").append(jsonString(geradoEm.toString())).append(",\n")
        sb.append("  \"total\": ").append(clientes.size).append(",\n")
        sb.append("  \"clientes\": [")
        if (clientes.isNotEmpty()) sb.append("\n")
        clientes.forEachIndexed { idx, c ->
            sb.append("    {")
            sb.append("\"id\": ").append(jsonString(c.id)).append(", ")
            sb.append("\"nome\": ").append(jsonString(c.nome)).append(", ")
            sb.append("\"celular\": ").append(jsonString(c.celular)).append(", ")
            sb.append("\"aniversario\": ").append(c.aniversario?.let { jsonString(it.serializar()) } ?: "null").append(", ")
            sb.append("\"ultimaMensagem\": ").append(c.ultimaMensagem?.let { jsonString(it) } ?: "null").append(", ")
            sb.append("\"criadoEm\": ").append(jsonString(c.criadoEm)).append(", ")
            sb.append("\"atualizadoEm\": ").append(jsonString(c.atualizadoEm))
            sb.append("}")
            if (idx < clientes.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append(if (clientes.isNotEmpty()) "  ]\n}\n" else "]\n}\n")
        return sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    /** Gera planilha Excel .xlsx (OOXML) nativa usando ZipOutputStream da JVM, zero dependências externas. */
    fun paraXlsx(clientes: List<Cliente>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            escreverEntrada(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            escreverEntrada(zip, "_rels/.rels", ROOT_RELS_XML)
            escreverEntrada(zip, "xl/workbook.xml", WORKBOOK_XML)
            escreverEntrada(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            escreverEntrada(zip, "xl/worksheets/sheet1.xml", montarPlanilhaXml(clientes))
        }
        return out.toByteArray()
    }

    private fun montarPlanilhaXml(clientes: List<Cliente>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        escreverLinhaXml(sb, 1, CABECALHO)
        clientes.forEachIndexed { index, c ->
            escreverLinhaXml(
                sb,
                index + 2,
                listOf(
                    c.id,
                    c.nome,
                    Telefone.formatar(c.celular),
                    c.aniversario?.serializar().orEmpty(),
                    c.ultimaMensagem.orEmpty(),
                    c.criadoEm,
                    c.atualizadoEm,
                ),
            )
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun escreverLinhaXml(sb: StringBuilder, numeroLinha: Int, valores: List<String>) {
        sb.append("<row r=\"").append(numeroLinha).append("\">")
        valores.forEachIndexed { colIdx, bruto ->
            val col = ('A' + colIdx)
            val seguro = escaparXml(neutralizarFormula(bruto))
            sb.append("<c r=\"").append(col).append(numeroLinha).append("\" t=\"inlineStr\"><is><t>").append(seguro).append("</t></is></c>")
        }
        sb.append("</row>")
    }

    private fun escreverEntrada(zip: ZipOutputStream, nome: String, conteudo: String) {
        zip.putNextEntry(ZipEntry(nome))
        zip.write(conteudo.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun celulaCsv(bruto: String): String {
        val seguro = neutralizarFormula(bruto)
        val precisaAspas = seguro.any { it == ';' || it == '"' || it == '\n' || it == '\r' }
        return if (precisaAspas) "\"${seguro.replace("\"", "\"\"")}\"" else seguro
    }

    private fun jsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        return sb.append('"').toString()
    }

    private fun escaparXml(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    private const val WORKBOOK_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Clientes" sheetId="1" r:id="rId1"/></sheets></workbook>"""

    private const val WORKBOOK_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
}

/**
 * Parser linear O(n) (imune a ReDoS) para restauração de backups JSON e CSV do ZION Clientes.
 * Aplica limites rígidos de quantidade ([MAX_REGISTROS]) e comprimento ([MAX_NOME]) contra DoS/OOM.
 */
object LeitorBackupClientes {
    const val MAX_REGISTROS = 50_000
    const val MAX_NOME = 200
    private val DATA_ISO = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun ler(conteudoBruto: String): List<RegistroBackupCliente> {
        val limpo = conteudoBruto.removePrefix("\uFEFF").trim()
        if (limpo.isEmpty()) return emptyList()
        return if (limpo.startsWith("{") || limpo.startsWith("[")) lerJson(limpo) else lerCsv(limpo)
    }

    fun sanitizarDataIso(valor: String?): String? =
        valor?.trim()?.takeIf { DATA_ISO.matches(it) }

    private fun removerEscapeFormula(s: String): String =
        if (s.length >= 2 && s[0] == '\'' && s[1] in charArrayOf('=', '+', '-', '@', '\t', '\r')) s.substring(1) else s

    private fun lerCsv(texto: String): List<RegistroBackupCliente> {
        val linhas = parseLinhasCsv(texto)
        if (linhas.size < 2) return emptyList()
        val cab = linhas[0].map { it.trim().lowercase() }
        val iNome = cab.indexOf("nome")
        val iCel = cab.indexOf("celular").takeIf { it >= 0 } ?: cab.indexOf("telefone")
        if (iNome < 0 || iCel < 0) return emptyList()
        val iNiver = cab.indexOf("aniversario")
        val iUlt = cab.indexOf("ultima_mensagem").takeIf { it >= 0 } ?: cab.indexOf("ultimamensagem")

        val saida = ArrayList<RegistroBackupCliente>()
        for (idx in 1 until linhas.size) {
            if (saida.size >= MAX_REGISTROS) break
            val cols = linhas[idx]
            val nome = removerEscapeFormula(cols.getOrNull(iNome).orEmpty().trim()).take(MAX_NOME)
            val cel = removerEscapeFormula(cols.getOrNull(iCel).orEmpty().trim())
            val niver = iNiver.takeIf { it >= 0 }?.let { removerEscapeFormula(cols.getOrNull(it).orEmpty().trim()).ifEmpty { null } }
            val ult = iUlt.takeIf { it >= 0 }?.let { sanitizarDataIso(removerEscapeFormula(cols.getOrNull(it).orEmpty())) }
            saida.add(RegistroBackupCliente(nome, cel, niver, ult))
        }
        return saida
    }

    private fun parseLinhasCsv(texto: String): List<List<String>> {
        val primeiraQuebra = texto.indexOf('\n').let { if (it < 0) texto.length else it }
        val primeiraLinha = texto.substring(0, primeiraQuebra)
        val sep = if (primeiraLinha.count { it == ';' } >= primeiraLinha.count { it == ',' }) ';' else ','
        val linhas = mutableListOf<List<String>>()
        val linhaAtual = mutableListOf<String>()
        val campo = StringBuilder()
        var emAspas = false
        var i = 0
        while (i < texto.length) {
            val ch = texto[i]
            if (emAspas) {
                if (ch == '"') {
                    if (i + 1 < texto.length && texto[i + 1] == '"') {
                        campo.append('"'); i += 2; continue
                    } else {
                        emAspas = false
                    }
                } else {
                    campo.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (campo.isEmpty()) emAspas = true else campo.append(ch)
                    sep -> { linhaAtual.add(campo.toString()); campo.setLength(0) }
                    '\r' -> Unit
                    '\n' -> {
                        linhaAtual.add(campo.toString()); campo.setLength(0)
                        if (linhaAtual.any { it.isNotBlank() }) linhas.add(linhaAtual.toList())
                        linhaAtual.clear()
                        if (linhas.size > MAX_REGISTROS + 1) break
                    }
                    else -> campo.append(ch)
                }
            }
            i++
        }
        if (campo.isNotEmpty() || linhaAtual.isNotEmpty()) {
            linhaAtual.add(campo.toString())
            if (linhaAtual.any { it.isNotBlank() }) linhas.add(linhaAtual.toList())
        }
        return linhas
    }

    private fun lerJson(texto: String): List<RegistroBackupCliente> {
        val p = JsonLeitor(texto)
        val raiz = p.lerValor()
        val lista: List<*> = when (raiz) {
            is List<*> -> raiz
            is Map<*, *> -> (raiz["clientes"] as? List<*>) ?: return emptyList()
            else -> return emptyList()
        }
        val saida = ArrayList<RegistroBackupCliente>()
        for (item in lista) {
            if (saida.size >= MAX_REGISTROS) break
            val m = item as? Map<*, *> ?: continue
            val nome = (m["nome"] as? String).orEmpty().trim().take(MAX_NOME)
            val cel = (m["celular"] as? String ?: m["telefone"] as? String).orEmpty().trim()
            val niver = (m["aniversario"] as? String)?.trim()?.ifEmpty { null }
            val ult = sanitizarDataIso(m["ultimaMensagem"] as? String ?: m["ultima_mensagem"] as? String)
            saida.add(RegistroBackupCliente(nome, cel, niver, ult))
        }
        return saida
    }

    /** Parser JSON mínimo, seguro e linear (profundidade limitada a 16 níveis contra stack overflow). */
    private class JsonLeitor(private val s: String) {
        private var pos = 0

        fun lerValor(profundidade: Int = 0): Any? {
            if (profundidade > 16) return null
            pularEspacos()
            if (pos >= s.length) return null
            return when (s[pos]) {
                '{' -> lerObjeto(profundidade + 1)
                '[' -> lerArray(profundidade + 1)
                '"' -> lerString()
                't' -> consumir("true", true)
                'f' -> consumir("false", false)
                'n' -> consumir("null", null)
                else -> lerNumero()
            }
        }

        private fun lerObjeto(prof: Int): Map<String, Any?>? {
            pos++ // '{'
            val map = linkedMapOf<String, Any?>()
            pularEspacos()
            if (pos < s.length && s[pos] == '}') { pos++; return map }
            while (pos < s.length) {
                pularEspacos()
                if (pos >= s.length || s[pos] != '"') return null
                val chave = lerString() ?: return null
                pularEspacos()
                if (pos >= s.length || s[pos] != ':') return null
                pos++
                val valor = lerValor(prof)
                map[chave] = valor
                pularEspacos()
                if (pos >= s.length) return null
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> return null
                }
            }
            return null
        }

        private fun lerArray(prof: Int): List<Any?>? {
            pos++ // '['
            val list = ArrayList<Any?>()
            pularEspacos()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (pos < s.length) {
                list.add(lerValor(prof))
                pularEspacos()
                if (pos >= s.length) return null
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> return null
                }
            }
            return null
        }

        private fun lerString(): String? {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= s.length) return null
                        when (val e = s[pos++]) {
                            '"', '\\', '/' -> sb.append(e)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) return null
                                val code = s.substring(pos, pos + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }

        private fun lerNumero(): String {
            val inicio = pos
            while (pos < s.length && s[pos] in "0123456789+-.eE") pos++
            return s.substring(inicio, pos)
        }

        private fun consumir(literal: String, valor: Any?): Any? {
            if (!s.startsWith(literal, pos)) return null
            pos += literal.length
            return valor
        }

        private fun pularEspacos() {
            while (pos < s.length && s[pos] <= ' ') pos++
        }
    }
}
