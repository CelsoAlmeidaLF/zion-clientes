package com.systekna.zion.clientes.infrastructure.contacts

import android.content.ContentResolver
import android.provider.ContactsContract
import com.systekna.zion.clientes.domain.ContatoBruto
import com.systekna.zion.clientes.domain.FonteDeContatos
import com.systekna.zion.clientes.domain.TelefoneContato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Adaptador da porta [FonteDeContatos] sobre o ContactsContract. Exige READ_CONTACTS já concedida. */
class ContactsContractFonte(private val resolver: ContentResolver) : FonteDeContatos {

    override suspend fun lerContatos(): List<ContatoBruto> = withContext(Dispatchers.IO) {
        val nomes = linkedMapOf<Long, String>()
        resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
        )?.use { c ->
            while (c.moveToNext()) nomes[c.getLong(0)] = c.getString(1).orEmpty()
        }

        val telefones = hashMapOf<Long, MutableList<TelefoneContato>>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val numero = c.getString(1) ?: continue
                val ehCelular = c.getInt(2) == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                telefones.getOrPut(c.getLong(0)) { mutableListOf() }.add(TelefoneContato(numero, ehCelular))
            }
        }

        val aniversarios = hashMapOf<Long, String>()
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.CommonDataKinds.Event.START_DATE),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(
                ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString(),
            ),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val data = c.getString(1) ?: continue
                aniversarios.putIfAbsent(c.getLong(0), data)
            }
        }

        nomes.map { (id, nome) -> ContatoBruto(nome, telefones[id].orEmpty(), aniversarios[id]) }
    }
}
