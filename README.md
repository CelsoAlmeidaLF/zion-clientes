# ZION Clientes (Android)

App Android nativo (Kotlin + Jetpack Compose) do estúdio ZION para manter a base de clientes **só no aparelho**. Sem internet, sem telemetria, sem backup em nuvem.

## O que faz
- **Importa os contatos do celular** (nome, celular e aniversário) para o banco local. Pede `READ_CONTACTS` em tempo de execução (a outra permissão do app é `USE_BIOMETRIC`, do atalho de biometria do PIN), com tela explicando o motivo e tratamento de negação (inclusive "não perguntar de novo", com atalho para as configurações).
- Não duplica: compara o celular normalizado (só dígitos, sem +55; celular antigo de 10 dígitos casa com o de 11). Ao fim mostra: importados, já existiam, sem telefone ignorados. Pode reimportar.
- **Lista** clientes com busca por nome (sem acento) ou celular; **edita** (nome e celular obrigatórios, máscara `(DD) 9XXXX-XXXX`, aniversário opcional com calendário, pode limpar ou guardar sem ano); **cria** (botão +) e **exclui** com confirmação.

## Mensagens pelo WhatsApp (0.2.0, base do envio)
O app **não envia nada sozinho**: ele abre o WhatsApp (ou o WhatsApp Business) com a conversa do cliente e o texto já escrito; quem usa toca em **Enviar**. Usa `https://wa.me/55DDNNNNNNNNN?text=...` (o 55 é acrescentado ao número salvo) e **continua sem permissão de internet**. Com os dois WhatsApp instalados, o Android pergunta qual usar; sem nenhum, o app avisa com uma mensagem clara.
- **WhatsApp no cliente:** botão na linha da lista e no formulário. Escolha um modelo ou "Mensagem livre", edite o texto final e abra o WhatsApp.
- **Modelos de mensagem:** tela própria (Configurações > Mensagens > Modelos de mensagem) para criar, editar e excluir (com confirmação). Variáveis: `{nome}` (nome completo), `{primeiro_nome}` e `{aniversario}` (dd/mm); variável desconhecida fica como escrita. Vêm 3 modelos iniciais editáveis: Aniversário, Lembrete de horário e Promoção.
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
- **Dois WhatsApp instalados:** como `setPackage` impede o seletor do sistema, o app pergunta qual usar (WhatsApp ou WhatsApp Business), lembra a escolha e deixa trocar pelo botão **Trocar** da linha "Abrir com" (no envio com imagem e na tela da fila) ou em Configurações > Mensagens > WhatsApp padrão. Os três lugares leem e gravam a mesma preferência.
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
Ícone de engrenagem na barra da lista. **Todo ajuste do app mora aqui**, nesta ordem:
- **Segurança:** bloco "PIN de acesso e biometria" (abaixo).
- **Mensagens:** "Modelos de mensagem" (abre a tela de modelos) e "WhatsApp padrão" (mostra a escolha atual; com os **dois** instalados deixa Escolher/Trocar e "Perguntar de novo", que apaga a escolha; com um só mostra qual está instalado, sem escolha; sem nenhum, avisa). O **Trocar** do envio com imagem e da fila continua como atalho e grava no mesmo lugar (`AbrirMensagem.definirPreferido` sobre a única `PreferenciaWhatsApp`).
- **Contatos:** "Importar contatos do celular" (a tela de permissão e o resumo de sempre) e a linha desabilitada "Exportar clientes (CSV, JSON ou Excel): em breve".
- **Atualização:** mostra versionName e versionCode e o botão "Procurar atualização", que abre `https://celsoalmeidalf.github.io/zion-clientes/` no navegador por `ACTION_VIEW`; o app segue **sem permissão de internet**.
- **Sobre:** privacidade, licença OFL da fonte Nunito Sans em diálogo, novidades da versão.

A **barra da lista** ficou só com o dia a dia: buscar, selecionar, aniversariantes e a engrenagem. (No estado vazio da lista, o botão "Importar contatos" continua como convite de primeiro uso; é um atalho para a mesma tela.)

## Excluir vários clientes (0.4.0)
Na seleção múltipla (toque longo, "Selecionar", "Selecionar todos os filtrados") há **Excluir selecionados**. A confirmação diz a quantidade ("Excluir 12 clientes? Não dá para desfazer.") e tem botão de perigo. A exclusão roda **numa só transação Room** (`ClienteDao.excluirVarios`, em blocos de 500 ids por causa do limite de parâmetros do SQLite): sai tudo ou nada. Ao final aparece "12 clientes excluídos" e o modo seleção fecha; se falhar, nada é removido e a seleção continua. Fila de envio ativa: a fila **pula** quem foi excluído (o mesmo caminho do cliente apagado um a um) e conta como pulado.

## Salvar nos contatos do celular (0.4.0)
- **Ficha do cliente:** botão "Salvar nos contatos do celular". Usa o que está na tela (exige nome e celular válidos).
- **Cadastro novo:** caixa "Salvar também nos contatos do celular" (desmarcada por padrão): salva no app e depois abre a mesma tela.
- Abre o app de Contatos com `ContactsContract.Intents.Insert.ACTION` (type `RawContacts.CONTENT_TYPE`): **nome**, **celular** com `+55` e máscara (`+55 (11) 91234-5678`, tipo celular) e **aniversário** como uma linha extra de dados (`Intents.Insert.DATA`, `Event` com `TYPE_BIRTHDAY`; `1985-10-20` com ano, `--10-20` sem ano). **Não há `WRITE_CONTACTS`**: quem grava é o app de Contatos, depois do usuário confirmar. Sem app de Contatos, o app avisa (no cadastro novo o cliente já ficou salvo no ZION).
- Limitação conhecida: o aniversário é um recurso opcional do Contatos; alguns aparelhos/apps o ignoram, e então só nome e celular chegam preenchidos (o resto não é afetado). Depende de teste em aparelho.
- **Bloqueio por PIN:** abrir o Contatos tira o ZION da tela, e o relógio do bloqueio corre. Com o padrão de 1 minuto, salvar um contato (poucos toques) volta sem trancar; quem demorar mais que o tempo escolhido volta na tela de PIN (o cliente já está salvo e nada se perde). Quem usa muito esse fluxo pode escolher 5 minutos em Configurações.

## PIN de acesso e biometria (0.4.0)
Mesmo comportamento da ZION Agenda 0.5.0 (RN-41 a RN-46 em `../zion-agenda/REGRAS.md`), adaptado ao Android.

**O PIN é uma tranca de tela, não cifra os dados.** Isso está escrito na interface (bloco das Configurações, tela explicativa e Sobre). Motivo: o PIN tem 10^6 combinações; uma chave derivada dele seria quebrada offline por quem copiasse o armazenamento, e esquecer o PIN destruiria os dados. O que **protege**: outra pessoa abrir o app neste celular (na mão, esquecido na mesa, emprestado). O que **não** protege: quem tem conhecimento técnico e acesso ao armazenamento do aparelho (root, ADB com o celular destrancado, clonagem) ainda lê o banco Room. Para celular perdido ou roubado vale a senha de tela do próprio Android com a criptografia do sistema. O Room continua em texto simples: SQLCipher exigiria uma chave que o PIN de 6 dígitos não protege e acrescentaria dependência nativa (alguns MB por ABI) e risco de perda total de dados; fica como decisão futura, junto com a exportação.

- **PIN de 6 números**, liga e desliga em Configurações. Antes de ligar, tela em linguagem simples (o que protege, o que não protege, o que acontece se esquecer) que termina na caixa **"Entendi"**: só ela libera o "Continuar". PIN fácil (todos iguais, sequência, par ou trio repetido) é recusado.
- **Trocar e desligar pedem o PIN atual** (também com biometria ligada); a conferência conta nas tentativas. Desligar apaga o verificador, a chave da biometria e a biometria; clientes e modelos não mudam.
- **Tempo até bloquear** (segundo plano, relógio monotônico `elapsedRealtime`, imune a mudar data e hora): **1 min (padrão), 5, 15, 30 min ou "só ao abrir o app do zero"**. Alinhado à agenda. Não há "imediato" nem 30 s: o envio em fila tira o app da tela a cada cliente (WhatsApp e volta; o seletor de fotos também), e com 0 ou 30 s trancaria no meio de quase todo envio. Com o PIN ligado o app **sempre abre trancado** (processo novo, inclusive depois de o sistema matar o app em segundo plano). Girar a tela não conta como sair. "Só ao abrir do zero" significa que, com o app vivo em segundo plano, ele não tranca de novo (o Android pode mantê-lo vivo por dias): escolha com consciência.
- **Espera crescente:** a 5ª falha seguida impõe 30 s; as seguintes, 1, 5, 15 e 30 min (teto). A tentativa é gravada (commit síncrono) **antes** de conferir, a espera sobrevive a fechar o app e só um acerto zera. Conta pelo relógio monotônico e pelo contador de boots: mudar a data não adianta e **reiniciar o celular recomeça a espera inteira**. Durante a espera nem o PIN certo é aceito. **Nunca apaga dados automaticamente.**
- **Esqueci o PIN: sem porta dos fundos, nem pela Systekna.** O caminho é **"Apagar tudo e recomeçar"**, na própria tela de bloqueio: exige marcar a ciência e digitar APAGAR e executa o equivalente a *Configurações do Android > Apps > ZION Clientes > Armazenamento > Limpar dados* (`ActivityManager.clearApplicationUserData`: banco, imagens, preferências e chaves do Keystore). Oferecer isso no app não cria risco novo: quem está com o celular destrancado já pode limpar os dados pelo Android, e o resultado é só perda, nunca leitura. Os contatos do celular continuam na agenda e podem ser importados de novo; clientes só do app e modelos criados são perdidos. Se o sistema recusar, a tela explica o caminho manual.
- **Biometria** (`androidx.biometric` 1.1.0, `BiometricPrompt`): atalho, nunca substituto; o PIN fica sempre na tela ("Usar PIN" no prompt). Só **BIOMETRIC_STRONG** (classe 3): o desbloqueio facial simples (classe 2, `BIOMETRIC_WEAK`) de muitos aparelhos é enganável por foto e derrotaria justamente a ameaça "outra pessoa abre o app". Usa **CryptoObject** com chave AES do Keystore (`setUserAuthenticationRequired` e `setInvalidatedByBiometricEnrollment`): (1) o "ok" vem do hardware, não de um booleano que um hook forçaria; (2) se alguém cadastrar outra digital ou rosto no celular (por exemplo, quem sabe a senha de tela), a chave é invalidada, a biometria do app desliga e só o PIN volta a valer. Sem biometria forte cadastrada, a tela explica como cadastrar; sem sensor, a opção some. **Android 8.0 e 8.1 (API 26-27) ficam só com PIN:** a biblioteca traria a permissão `USE_FINGERPRINT`, que removemos do manifesto para manter `USE_BIOMETRIC` como única permissão nova.
- **Verificador do PIN:** PBKDF2-HMAC-SHA256, 600.000 iterações, sal aleatório de 16 bytes, 256 bits, em preferências próprias (`zion-clientes-pin`), fora do Room, do backup e de qualquer exportação. O hash ainda é **selado por uma chave HMAC-SHA-256 não exportável do Android Keystore** (TEE/StrongBox quando existir): quem copiar o arquivo não ataca o PIN offline sem o aparelho. Comparação em tempo constante. O PIN em claro nunca é gravado e os arrays são zerados depois do uso (o texto do campo, em `String`, fica na memória do processo até o coletor de lixo: só um atacante com root e despejo de memória o alcança). Sem Keystore utilizável ao definir o PIN, grava só o PBKDF2 (mais fraco, dito aqui). Se a chave do Keystore se perder, o PIN não confere mais e só "Esqueci o PIN" resolve.
- **FLAG_SECURE só com o PIN ligado:** esconde o app na lista de recentes e bloqueia captura e gravação de tela. Sem PIN o usuário continua podendo capturar a tela. (Sempre ligado impediria capturas de quem não quer PIN, sem ganho de proteção real.)
- **Tela de desbloqueio:** enquanto trancado o `NavHost` **sai da composição** (não é só coberto): os `AlertDialog` das telas são janelas próprias e apareceriam por cima de qualquer cobertura. A pilha de navegação, os ViewModels e a fila de envio ficam fora dessa composição; só estados locais de tela (rolagem, diálogo aberto) recomeçam. O voltar manda o app para o fundo.
- **Fila de envio e WhatsApp:** voltar do WhatsApp dentro do tempo escolhido não tranca (cada volta reinicia a contagem; testado com uma fila de 15 clientes a 45 s cada). Se trancar (ficou mais que o tempo fora), a fila continua do mesmo ponto depois do desbloqueio, porque o estado dela vive no ViewModel da Activity com `SavedStateHandle`.
- Campo do PIN: teclado numérico (`NumberPassword`), olho `eye`/`eye-off` (Lucide, vetorial), alvos de 48 dp, sem emoji.

**STRIDE resumido (bloqueio):** *Spoofing*: PIN fácil recusado, biometria só forte com CryptoObject e chave invalidada por novo cadastro. *Tampering*: verificador selado pelo Keystore, hash e iterações adulterados nunca aceitam. *Repudiation*: fora de escopo (app local, um usuário). *Information disclosure*: FLAG_SECURE, NavHost fora da composição, sem log do PIN, `allowBackup=false`; **residual aceito e informado: dados do Room em texto simples** (ADB/root). *Denial of service*: espera crescente limitada a 30 min e nunca apaga dados por erro; o "Apagar tudo" exige ciência e digitação. *Elevation of privilege*: biometria nunca troca nem desliga o PIN.

**O que só dá para validar no aparelho:** `BiometricPrompt` e `CryptoObject` (digital e rosto, Android 9 a 16), invalidação ao cadastrar outra digital, Keystore (TEE e StrongBox), `clearApplicationUserData`, `FLAG_SECURE` nos recentes e na captura, retomar a navegação e a fila depois de desbloquear (NavHost sai e volta da composição), WhatsApp real indo e voltando dentro do tempo e fora dele, tempo de 600 mil iterações em aparelho de entrada, TalkBack e alvos de toque.

## Registro de erros (0.5.1)

Configurações > Diagnóstico > Registro de erros. Todo erro que o app trata (importar contatos, salvar nos contatos, exportar, backup, exclusão em lote, envio pelo WhatsApp, modelos com imagem) abre o diálogo "Algo deu errado" e vai para o registro, em vez de fechar o app. Se o app fechar mesmo assim, o próximo início avisa "O app fechou da última vez".

- Cada item tem data e hora, versão (nome e código), fluxo, tipo da exceção, mensagem, pilha e se foi "Tratado" ou "Fechou o app". O topo mostra modelo do aparelho, Android/API e se PIN e biometria estão ligados.
- Ações: ver detalhes, copiar um, copiar tudo, compartilhar (só quando você toca; o app continua sem permissão de internet) e apagar tudo (com confirmação).
- Privacidade: nunca entram nomes, telefones, aniversários, texto de mensagens nem PIN. Sequências de 8 ou mais dígitos são mascaradas, `ContentValues` e valores de `SQLiteConstraintException` são omitidos. Limite de 200 registros ou 1 MB (os mais antigos saem). Fica em `filesDir/diagnostico`, fora do Room, do backup do sistema e das exportações. A tela só abre com o app destrancado.

- Banco ilegível: as telas Lista, Modelos e Aniversariantes não fecham o app; mostram "Não foi possível ler..." com "Tentar de novo", a barra continua dando acesso a Configurações (Diagnóstico e backup) e o motivo vai para o registro. "Apagar tudo" relê o disco e, se algo não foi apagado, avisa e mantém a lista.

### Pilha legível no release (R8) e o mapping.txt
O release usa minify/shrink. O `proguard-rules.pro` mantém `SourceFile` e `LineNumberTable` (arquivo e linha na pilha; o nome do arquivo vira `SourceFile`) e os nomes das classes e membros de `com.systekna.zion.clientes.**`, então a pilha do app já sai legível (custo medido: cerca de 80 KB, 3% do APK; o código não tem segredo). Classes de bibliotecas (Room, Compose, kotlinx) continuam ofuscadas: para elas é preciso o `mapping.txt`.

Guarde o `app/build/outputs/mapping/release/mapping.txt` de **cada versionCode publicado** (versionCode 8 = 0.5.1, 9 = próximo, ...), fora do repositório e fora do APK, por exemplo em `Obsidian Vault/90. CLAUDE/mapping-zion-clientes/<versionCode>/mapping.txt` junto com o APK entregue. O registro de erros traz versão e código, que dizem qual mapping usar. Traduzir uma pilha: `retrace mapping.txt pilha.txt` (cmdline-tools do Android SDK).

## Modelo de dados (pronto para a exportação futura)
Cliente: `id` (UUID em texto, estável), `nome`, `celular` (só dígitos nacionais), `aniversario` (ISO `AAAA-MM-DD` ou `--MM-DD` sem ano), `criadoEm` e `atualizadoEm` (ISO-8601 UTC), `ultimaMensagem` (data ISO, opcional). Modelos de mensagem: `id`, `titulo`, `corpo`, `criadoEm`, `atualizadoEm`, `imagem` (caminho opcional). Banco Room na versão 3 (migração 1 para 2 preserva os clientes e semeia os 3 modelos iniciais; 2 para 3 só acrescenta a coluna `imagem`).

## Instalar o APK
`app/build/outputs/apk/debug/app-debug.apk` (depois de compilar). O de release assinado gerado pelo Gradle é `app/build/outputs/apk/release/app-release.apk`; `zion-clientes-0.4.0.apk` é só o nome de publicação (uma cópia desse arquivo feita ao publicar), não sai do build. Com o celular em modo desenvolvedor e depurar USB:
```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Ou copie o arquivo para o celular e abra-o (permitir "instalar apps desconhecidos" para o gerenciador de arquivos). Android 8.0+ (API 26).

## Compilar
Requer JDK 17+ (testado com 21) e Android SDK (platform 36). Crie `local.properties` com `sdk.dir=/caminho/do/Sdk` (não versionado), então:
```
./gradlew testDebugUnitTest   # testes unitários (domain/application/migração em SQLite real)
./gradlew assembleDebug       # gera o APK de debug
./gradlew assembleRelease     # APK release (R8) e o mapping.txt: guardar por versionCode
```

## Arquitetura
Hexagonal, em `com.systekna.zion.clientes`: `domain` (modelo, regras de telefone/aniversário/aniversariantes, variáveis e link wa.me, fila de envio, portas `ClienteRepository`, `ModeloRepository`, `FonteDeContatos`, `AbridorWhatsApp`, `ArquivosImagem`, `PreferenciaWhatsApp`, `BloqueioRepositorio`, `BloqueioGate`, `ServicoPin`, `Selador`, `Biometria`, `TentativasRepositorio`, `RelogioSeguranca`, `ApagadorDeDados`, `AbridorLink` e `LeitorVersao`), `application` (casos de uso), `infrastructure` (Room + adaptadores ContactsContract, WhatsApp por Intent, arquivos de imagem, PIN/Keystore/biometria), `ui` (Compose, ViewModels, tema ZION a partir de `zion-agenda/design-tokens.md`).

## Limitações do MVP
- **Exportação para o ZION Agenda (PWA) não existe ainda.** Está prevista para depois, em CSV, JSON ou Excel (.xlsx), no formato que o gestor escolher; o modelo acima já foi preparado para isso. Hoje os dados ficam apenas neste aparelho (sem backup).
- Só o primeiro número do contato é importado (preferência pelo tipo celular). Contatos já importados não são atualizados na reimportação.
- Aniversário vem apenas do evento "aniversário" do contato.
- APK de release assinado, instalado por fora da loja (arquivo baixado do site ou do GitHub; o Android pede para liberar "instalar apps desconhecidos"); sem tema escuro (o ZION é claro).
- Fonte: Nunito Sans variável (OFL, ver `OFL.txt`) embarcada em `res/font`; pesos 400 a 900 via variação de eixo (API 26+).
- Testado por testes unitários e compilação; não foi validado em aparelho/emulador nesta entrega (o fluxo do WhatsApp e a fila precisam de teste manual em aparelho).
