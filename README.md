# ZION Clientes (Android)

App Android nativo (Kotlin + Jetpack Compose) do estúdio ZION para manter a base de clientes **só no aparelho**. Sem internet, sem telemetria, sem backup em nuvem.

## O que faz
- **Importa os contatos do celular** (nome, celular e aniversário) para o banco local. Pede `READ_CONTACTS` em tempo de execução, com tela explicando o motivo e tratamento de negação (inclusive "não perguntar de novo", com atalho para as configurações).
- Não duplica: compara o celular normalizado (só dígitos, sem +55; celular antigo de 10 dígitos casa com o de 11). Ao fim mostra: importados, já existiam, sem telefone ignorados. Pode reimportar.
- **Lista** clientes com busca por nome (sem acento) ou celular; **edita** (nome e celular obrigatórios, máscara `(DD) 9XXXX-XXXX`, aniversário opcional com calendário, pode limpar ou guardar sem ano); **cria** (botão +) e **exclui** com confirmação.

## Mensagens pelo WhatsApp (0.2.0, base do envio)
O app **não envia nada sozinho**: ele abre o WhatsApp (ou o WhatsApp Business) com a conversa do cliente e o texto já escrito; quem usa toca em **Enviar**. Usa `https://wa.me/55DDNNNNNNNNN?text=...` (o 55 é acrescentado ao número salvo) e **continua sem permissão de internet**. Com os dois WhatsApp instalados, o Android pergunta qual usar; sem nenhum, o app avisa com uma mensagem clara.
- **WhatsApp no cliente:** botão na linha da lista e no formulário. Escolha um modelo ou "Mensagem livre", edite o texto final e abra o WhatsApp.
- **Modelos de mensagem:** tela própria (ícone de documento na barra da lista) para criar, editar e excluir (com confirmação). Variáveis: `{nome}` (nome completo), `{primeiro_nome}` e `{aniversario}` (dd/mm); variável desconhecida fica como escrita. Vêm 3 modelos iniciais editáveis: Aniversário, Lembrete de horário e Promoção.
- **Enviar para vários (fila):** toque longo numa linha ou botão "Selecionar" na barra; "Selecionar todos os filtrados"; escolha o modelo, veja a prévia e comece. O WhatsApp abre para o 1º cliente; ao voltar, o app pergunta "Enviado para Fulano? Próximo: Beltrano (2 de 15)" com **Próximo**, **Pular** (descarta o próximo) e **Parar**, e mostra o progresso. A fila sobrevive à rotação e ao app ir para o fundo.
- **Aniversariantes:** atalho (bolo) na barra da lista, com a contagem de hoje. Abas "Hoje" e "Esta semana" (hoje + 6 dias, atravessa a virada do ano), botão WhatsApp com o modelo Aniversário já escolhido e "Enviar para todos" pela mesma fila. Funciona com aniversário com e sem ano. Quem nasceu em 29/02 é lembrado em 28/02 nos anos não bissextos.
- **Última mensagem:** a lista mostra "Última mensagem: 02/12". Só a data é gravada, localmente, quando o WhatsApp é aberto; o texto nunca é guardado.

**Limites e limitações conhecidas (0.2.0)**
- A mensagem tem no máximo 2000 caracteres (campo com contador e aviso). Um modelo que, depois de trocar as variáveis, passe disso não abre e o app avisa.
- Celular inválido (por exemplo 11 dígitos sem o nono dígito 9) não gera link: o app avisa e não abre o WhatsApp.
- Com os dois WhatsApp instalados, se o seletor for fechado sem escolher, o Android já informou "aberto": a fila avança e a "Última mensagem" é gravada mesmo sem conversa aberta (o app não consegue saber a escolha).
- "Aniversariantes de hoje" (e a contagem na lista) são calculados quando o banco atualiza; com a tela aberta na virada da meia-noite, só atualizam ao reabrir a tela.
- A fila não tem retomada: "Parar" encerra e "Concluir" descarta.

> **Aviso:** o envio em massa é feito **um a um**, por regra do WhatsApp e para não bloquear o número. O app nunca abre o próximo cliente sozinho nem envia mensagens automaticamente.

## Imagem na mensagem (0.3.0)
- **Anexar imagem:** no diálogo de envio (um cliente, fila e aniversariantes) há "Anexar imagem", que abre o seletor de fotos do sistema (`PickVisualMedia`, só imagens). **Não há permissão de mídia nem de armazenamento**: no Android 8 a 12 o seletor cai no documento do sistema pelo backport do AndroidX. A miniatura aparece com **Trocar** e **Remover**. A foto escolhida é copiada na hora para `cacheDir/compartilhar`, reduzida a no máximo 1600 px no lado maior e regravada como JPEG ~85 (EXIF aplicado, transparência em branco; HEIC/AVIF viram JPEG), então o envio não depende da URI do seletor.
- **Abrir com imagem:** `ACTION_SEND` (`image/*`) com `EXTRA_STREAM` (URI de um `FileProvider` próprio, só leitura, só a pasta `cache/compartilhar`), o texto como legenda (`EXTRA_TEXT`) e, direto no pacote do WhatsApp, o extra **não oficial** `jid` (`55DDNNNNNNNNN@s.whatsapp.net`) para abrir a conversa do cliente. Sem imagem, continua o `wa.me`.
- **Dois WhatsApp instalados:** como `setPackage` impede o seletor do sistema, o app pergunta qual usar (WhatsApp ou WhatsApp Business), lembra a escolha e deixa trocar pelo botão **Trocar** da linha "Abrir com" (no envio com imagem e na tela da fila).
- **Imagem fixa no modelo:** na edição do modelo, "Anexar imagem". É copiada para `filesDir/modelos/<id>.jpg`, reduzida a no máximo 1600 px no lado maior (JPEG ~85, respeitando a rotação da foto e achatando transparência em branco); só o caminho vai para o Room (banco na versão 3; a migração 2 para 3 preserva clientes e modelos). Excluir o modelo ou a imagem apaga o arquivo. No envio, a imagem do modelo vem pré-anexada e pode ser trocada ou removida só naquele envio.
- **Fila com imagem:** a mesma imagem (do modelo ou escolhida na hora) para todos, um toque por cliente. A fila guarda o caminho da cópia em cache e sobrevive à rotação e à morte do processo.
- **Limpeza:** ao abrir o app, o cache de compartilhar perde os arquivos com mais de 24 h. As imagens de modelo nunca são apagadas pela limpeza.
- A data da "Última mensagem" segue igual; o texto e a imagem enviados não são guardados.

> **Aviso sobre o `jid`:** é um extra **não oficial** do WhatsApp, sem garantia de funcionar em todas as versões. Se o WhatsApp o ignorar, ele abre a **escolha de contato**: o app avisa isso na interface (linha discreta no diálogo e na fila) e a pessoa escolhe o cliente e toca em Enviar.

**Limitações (0.3.0)**
- Com imagem, só o WhatsApp instalado é aberto direto (sem o seletor do sistema); celular inválido não abre, como no `wa.me`.
- Com os dois WhatsApp instalados e a escolha salva, se o salvo for desinstalado o app abre direto o que sobrou (e só volta a perguntar se os dois estiverem instalados de novo).
- Uma fila com imagem aberta por mais de 24 h pode perder a cópia no cache se o app for reaberto nesse intervalo; o app avisa e a tela da fila oferece "Escolher imagem" (substitui a imagem e reabre só o cliente atual) ou "Seguir sem imagem".
- Não validado em aparelho: o `jid`, o `FileProvider` com o WhatsApp real e o seletor de fotos dependem de teste manual.

## Configurações (0.4.0)
Ícone de engrenagem na barra da lista. Seções: **Segurança** (bloco "Bloqueio do app (PIN e biometria)" desabilitado, só a estrutura; o PIN e a biometria vêm na próxima versão), **Atualização** (mostra versionName e versionCode e o botão "Procurar atualização", que abre `https://celsoalmeidalf.github.io/zion-clientes/` no navegador por `ACTION_VIEW`; o app segue **sem permissão de internet**) e **Sobre** (privacidade, licença OFL da fonte Nunito Sans em diálogo, novidades da versão).
Ponto de extensão do bloqueio: `domain/Seguranca.kt` (`EstadoBloqueio`, `BloqueioRepositorio`, `BloqueioGate`, `ServicoPin`), `application/Bloqueio.kt` (`BloqueioGatePadrao`, `ServicoPinNaoImplementado`), `infrastructure/seguranca/BloqueioPreferencias.kt` (SharedPreferences `zion-clientes-seguranca`, fora do Room e de qualquer exportação) e `MainActivity.onStart/onStop`. Marcador `PEDRO:` no código.

## Modelo de dados (pronto para a exportação futura)
Cliente: `id` (UUID em texto, estável), `nome`, `celular` (só dígitos nacionais), `aniversario` (ISO `AAAA-MM-DD` ou `--MM-DD` sem ano), `criadoEm` e `atualizadoEm` (ISO-8601 UTC), `ultimaMensagem` (data ISO, opcional). Modelos de mensagem: `id`, `titulo`, `corpo`, `criadoEm`, `atualizadoEm`, `imagem` (caminho opcional). Banco Room na versão 3 (migração 1 para 2 preserva os clientes e semeia os 3 modelos iniciais; 2 para 3 só acrescenta a coluna `imagem`).

## Instalar o APK
`app/build/outputs/apk/debug/app-debug.apk` (depois de compilar). O de release assinado é `app/build/outputs/apk/release/zion-clientes-0.4.0.apk`. Com o celular em modo desenvolvedor e depurar USB:
```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Ou copie o arquivo para o celular e abra-o (permitir "instalar apps desconhecidos" para o gerenciador de arquivos). Android 8.0+ (API 26).

## Compilar
Requer JDK 17+ (testado com 21) e Android SDK (platform 36). Crie `local.properties` com `sdk.dir=/caminho/do/Sdk` (não versionado), então:
```
./gradlew testDebugUnitTest   # testes unitários (domain/application/migração em SQLite real)
./gradlew assembleDebug       # gera o APK de debug
```

## Arquitetura
Hexagonal, em `com.systekna.zion.clientes`: `domain` (modelo, regras de telefone/aniversário/aniversariantes, variáveis e link wa.me, fila de envio, portas `ClienteRepository`, `ModeloRepository`, `FonteDeContatos`, `AbridorWhatsApp`, `ArquivosImagem`, `PreferenciaWhatsApp`, `BloqueioRepositorio`, `AbridorLink` e `LeitorVersao`), `application` (casos de uso), `infrastructure` (Room + adaptadores ContactsContract, WhatsApp por Intent e arquivos de imagem), `ui` (Compose, ViewModels, tema ZION a partir de `zion-agenda/design-tokens.md`).

## Limitações do MVP
- **Exportação para o ZION Agenda (PWA) não existe ainda.** Está prevista para depois, em CSV, JSON ou Excel (.xlsx), no formato que o gestor escolher; o modelo acima já foi preparado para isso. Hoje os dados ficam apenas neste aparelho (sem backup).
- Só o primeiro número do contato é importado (preferência pelo tipo celular). Contatos já importados não são atualizados na reimportação.
- Aniversário vem apenas do evento "aniversário" do contato.
- APK de release assinado, instalado por fora da loja (arquivo baixado do site ou do GitHub; o Android pede para liberar "instalar apps desconhecidos"); sem tema escuro (o ZION é claro).
- Fonte: Nunito Sans variável (OFL, ver `OFL.txt`) embarcada em `res/font`; pesos 400 a 900 via variação de eixo (API 26+).
- Testado por testes unitários e compilação; não foi validado em aparelho/emulador nesta entrega (o fluxo do WhatsApp e a fila precisam de teste manual em aparelho).
