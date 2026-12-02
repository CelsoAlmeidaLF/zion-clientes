package com.systekna.zion.clientes.infrastructure.contacts

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.systekna.zion.clientes.application.ReportarErro
import com.systekna.zion.clientes.domain.AgendaDoCelular
import com.systekna.zion.clientes.domain.Cliente
import com.systekna.zion.clientes.domain.DadosContato
import com.systekna.zion.clientes.domain.ResultadoAgenda
import java.lang.ref.WeakReference

/**
 * Abre a tela "novo contato" do app de Contatos já preenchida (Intents.Insert.ACTION). NÃO grava nada: quem grava é o
 * app de Contatos, depois que o usuário toca em Salvar. Por isso o ZION Clientes não pede WRITE_CONTACTS.
 *
 * Nome e celular (tipo celular) vão pelos extras NAME / PHONE / PHONE_TYPE. O aniversário vai como uma linha de dados
 * extra (Intents.Insert.DATA com Event/TYPE_BIRTHDAY): é um recurso opcional do Contatos e alguns aparelhos o ignoram;
 * nesse caso o usuário só não vê a data e o resto segue normal. Sem app de Contatos: ACTIVITY_NOT_FOUND vira aviso.
 * Usa a Activity visível (o Voltar retorna ao ZION); sem ela, NEW_TASK pelo contexto da aplicação.
 */
class AgendaDoCelularAndroid(private val app: Application, private val reportar: ReportarErro? = null) : AgendaDoCelular {

    @Volatile private var atividade: WeakReference<Activity>? = null

    fun vincular(a: Activity) { atividade = WeakReference(a) }

    fun desvincular(a: Activity) { if (atividade?.get() === a) atividade = null }

    override fun abrirCadastro(cliente: Cliente): ResultadoAgenda {
        val ctx: Context = atividade?.get() ?: app
        val intent = montarIntent(DadosContato.de(cliente)).apply { if (ctx === app) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return try {
            ctx.startActivity(intent)
            ResultadoAgenda.ABERTA
        } catch (_: ActivityNotFoundException) {
            ResultadoAgenda.SEM_APP_DE_CONTATOS
        } catch (e: RuntimeException) {
            // SecurityException etc.: nunca derruba o app. Vai para o registro de erros; a tela já avisa com o texto de "falha".
            reportar?.tratado("Salvar nos contatos do celular", "Não foi possível abrir o app de Contatos.", e, mostrar = false)
            ResultadoAgenda.FALHA
        }
    }

    internal fun montarIntent(d: DadosContato): Intent =
        Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.NAME, d.nome)
            putExtra(ContactsContract.Intents.Insert.PHONE, d.celular)
            putExtra(ContactsContract.Intents.Insert.PHONE_TYPE, Phone.TYPE_MOBILE)
            if (d.aniversario != null) {
                val aniversario = ContentValues().apply {
                    put(ContactsContract.Data.MIMETYPE, Event.CONTENT_ITEM_TYPE)
                    put(Event.START_DATE, d.aniversario)
                    put(Event.TYPE, Event.TYPE_BIRTHDAY)
                }
                putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, arrayListOf(aniversario))
            }
        }
}
