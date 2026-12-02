package com.systekna.zion.clientes.infrastructure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * QA (Thiago): guarda de regressão de segurança/regras do projeto lendo os arquivos-fonte
 * (manifest, paths do FileProvider, adaptador do WhatsApp e ícones). Roda com o diretório de trabalho = app/.
 */
class QaSegurancaManifestoTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val paths = File("src/main/res/xml/compartilhar_paths.xml").readText()
    private val semComentarios = { s: String -> s.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "") }

    @Test fun permissoes_sao_so_read_contacts_e_use_biometric_sem_internet_nem_midia() {
        // tools:node="remove" tira a permissão do APK final (a biblioteca de biometria traria USE_FINGERPRINT): não conta.
        val perms = Regex("""<uses-permission[^>]*android:name="([^"]+)"[^>]*>""").findAll(semComentarios(manifest))
            .filter { !it.value.contains("""tools:node="remove"""") }.map { it.groupValues[1] }.toList()
        assertEquals(listOf("android.permission.READ_CONTACTS", "android.permission.USE_BIOMETRIC"), perms)
    }

    @Test fun file_provider_nao_exportado_com_grant_e_um_unico_provider() {
        val m = semComentarios(manifest)
        val providers = Regex("""<provider\b.*?</provider>""", RegexOption.DOT_MATCHES_ALL).findAll(m).map { it.value }.toList()
        assertEquals(1, providers.size)
        val p = providers[0]
        assertTrue(p.contains("androidx.core.content.FileProvider"))
        assertTrue(p.contains("""android:exported="false""""))
        assertTrue(p.contains("""android:grantUriPermissions="true""""))
        assertTrue(p.contains("""android:authorities="${'$'}{applicationId}.compartilhar""""))
        assertFalse("provider não pode ter permissões de leitura/escrita abertas", p.contains("readPermission") || p.contains("writePermission"))
    }

    @Test fun so_uma_pasta_exposta_e_e_o_cache_de_compartilhar() {
        val p = semComentarios(paths)
        val entradas = Regex("""<([a-z-]+)\s+[^>]*>""").findAll(p).map { it.groupValues[1] }.filter { it != "paths" }.toList()
        assertEquals(listOf("cache-path"), entradas)
        assertTrue(p.contains("""path="compartilhar/""""))
        // nada de raiz, files, external, media...
        for (proibido in listOf("root-path", "files-path", "external-path", "external-files-path", "external-cache-path", "external-media-path")) {
            assertFalse(proibido, p.contains("<$proibido"))
        }
        assertFalse("modelos nunca exposto", p.contains("modelos"))
        assertFalse("não pode expor a raiz do cache", Regex("""path\s*=\s*"(\.|/|)"""").containsMatchIn(p))
    }

    @Test fun backup_continua_desligado_e_dados_nao_saem_do_aparelho() {
        assertTrue(manifest.contains("""android:allowBackup="false""""))
        val regras = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(regras.contains("""<cloud-backup><exclude domain="root" />"""))
        assertTrue(regras.contains("""<device-transfer><exclude domain="root" />"""))
    }

    @Test fun adaptador_do_whatsapp_concede_so_leitura_e_so_ao_pacote_escolhido() {
        val src = semComentariosKt(File("src/main/java/com/systekna/zion/clientes/infrastructure/whatsapp/AbridorWhatsAppAndroid.kt").readText())
        assertTrue(src.contains("FLAG_GRANT_READ_URI_PERMISSION"))
        for (proibido in listOf("FLAG_GRANT_WRITE_URI_PERMISSION", "FLAG_GRANT_PERSISTABLE_URI_PERMISSION", "FLAG_GRANT_PREFIX_URI_PERMISSION", "grantUriPermission(")) {
            assertFalse(proibido, src.contains(proibido))
        }
        assertTrue("o envio com imagem precisa de setPackage (concessão só ao app escolhido)", src.contains("setPackage(pedido.app.pacote)"))
        assertTrue(src.contains("""${'$'}{app.packageName}.compartilhar"""))
    }

    private fun semComentariosKt(s: String) = s.replace(Regex("(?m)^\\s*/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("//.*"), "")

    @Test fun nenhum_emoji_no_codigo_nem_nos_recursos() {
        val emoji = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B50}\\x{2B55}\\x{2705}\\x{274C}\\x{FE0F}\\x{200D}]")
        val achados = File("src/main").walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml", "html", "txt", "json") }
            .filter { f -> emoji.containsMatchIn(f.readText(Charsets.UTF_8)) }.map { it.path }.toList()
        assertTrue("emoji (regra: ícone é SVG/vetor) em: $achados", achados.isEmpty())
    }

    @Test fun icones_novos_sao_vetores_xml() {
        for (nome in listOf("ic_image", "ic_image_plus")) {
            val x = File("src/main/res/drawable/$nome.xml").readText()
            assertTrue(nome, x.contains("<vector"))
        }
    }
}
