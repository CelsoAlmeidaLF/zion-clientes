package com.systekna.zion.clientes

import android.app.Application
import com.systekna.zion.clientes.application.AbrirMensagem
import com.systekna.zion.clientes.application.ExcluirCliente
import com.systekna.zion.clientes.application.ExcluirModelo
import com.systekna.zion.clientes.application.ListarModelos
import com.systekna.zion.clientes.application.SalvarModelo
import com.systekna.zion.clientes.domain.ModeloRepository
import com.systekna.zion.clientes.infrastructure.db.RoomModeloRepository
import com.systekna.zion.clientes.infrastructure.whatsapp.AbridorWhatsAppAndroid
import com.systekna.zion.clientes.application.ImportarContatos
import com.systekna.zion.clientes.application.ListarClientes
import com.systekna.zion.clientes.application.SalvarCliente
import com.systekna.zion.clientes.domain.ClienteRepository
import com.systekna.zion.clientes.infrastructure.contacts.ContactsContractFonte
import com.systekna.zion.clientes.infrastructure.db.AppDatabase
import com.systekna.zion.clientes.infrastructure.db.RoomClienteRepository

/** Raiz de composição (DI manual): liga as portas aos adaptadores concretos. */
class ZionClientesApp : Application() {
    lateinit var container: Container
        private set

    override fun onCreate() {
        super.onCreate()
        container = Container(this)
    }

    class Container(app: Application) {
        private val banco = AppDatabase.criar(app)
        val repositorio: ClienteRepository = RoomClienteRepository(banco.clienteDao())
        val modelos: ModeloRepository = RoomModeloRepository(banco.modeloDao())
        val abridorWhatsApp = AbridorWhatsAppAndroid(app)
        val listarModelos = ListarModelos(modelos)
        val salvarModelo = SalvarModelo(modelos)
        val excluirModelo = ExcluirModelo(modelos)
        val abrirMensagem = AbrirMensagem(repositorio, abridorWhatsApp)
        private val fonteContatos = ContactsContractFonte(app.contentResolver)
        val listarClientes = ListarClientes(repositorio)
        val salvarCliente = SalvarCliente(repositorio)
        val excluirCliente = ExcluirCliente(repositorio)
        val importarContatos = ImportarContatos(fonteContatos, repositorio)
    }
}
