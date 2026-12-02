package com.systekna.zion.clientes.application

import com.systekna.zion.clientes.domain.BloqueioRepositorio
import com.systekna.zion.clientes.domain.LeitorAparelho
import com.systekna.zion.clientes.domain.LeitorVersao
import com.systekna.zion.clientes.domain.RegistroErro
import com.systekna.zion.clientes.domain.RegistroErros
import com.systekna.zion.clientes.domain.SituacaoAparelho
import com.systekna.zion.clientes.domain.TextoDiagnostico

/**
 * Casos de uso da tela Configurações > Diagnóstico > Registro de erros: lista, textos para copiar/compartilhar e apagar.
 * Nenhum dado de cliente passa por aqui (o registro já nasce filtrado); o PIN nunca é lido, só se está ligado.
 */
class ConsultarDiagnostico(
    private val registro: RegistroErros,
    private val versao: LeitorVersao,
    private val aparelho: LeitorAparelho,
    private val bloqueio: BloqueioRepositorio,
) {
    fun registros(): List<RegistroErro> = registro.listar()

    fun situacao(): SituacaoAparelho {
        val v = versao.ler()
        val b = bloqueio.ler().normalizado()
        return SituacaoAparelho(v.nome, v.codigo, aparelho.modelo(), aparelho.api(), pinLigado = b.ativo, biometriaLigada = b.ativo && b.biometriaAtiva)
    }

    /** Texto de um registro, com o cabeçalho do aparelho (para colar numa conversa de suporte). */
    fun textoUm(r: RegistroErro): String = situacao().cabecalho() + "\n\n" + r.texto()

    fun textoTudo(): String = TextoDiagnostico.tudo(situacao().cabecalho(), registro.listar())

    fun apagarTudo() { registro.apagarTudo() }

    fun quedaPendente(): Boolean = registro.quedaPendente()

    fun marcarQuedaVista() { registro.marcarQuedaVista() }
}
