package com.systekna.zion.clientes.application

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/**
 * Protege a leitura contínua do banco (Flow do Room): se a leitura falhar (banco ilegível, disco com erro), o erro
 * vai para o registro de erros e [aoFalhar] avisa a tela, em vez de subir até o UncaughtExceptionHandler e fechar o app.
 * Não mostra o diálogo "Algo deu errado": a tela mostra o próprio estado de erro, com "Tentar de novo".
 * O operador [catch] não captura cancelamento, então cancelar a coleta continua funcionando.
 */
fun <T> Flow<T>.protegidoNaLeitura(reportar: ReportarErro?, origem: String, frase: String, aoFalhar: () -> Unit = {}): Flow<T> =
    catch { e ->
        aoFalhar()
        try { reportar?.tratado(origem, frase, e, mostrar = false) } catch (_: Throwable) { /* registrar nunca derruba */ }
    }

const val FRASE_LEITURA = "Não foi possível ler os dados."
