# ZION Clientes (Android)

App Android nativo (Kotlin + Jetpack Compose) do estúdio ZION para manter a base de clientes **só no aparelho**. Sem internet, sem telemetria, sem backup em nuvem.

## O que faz
- **Importa os contatos do celular** (nome, celular e aniversário) para o banco local. Pede `READ_CONTACTS` em tempo de execução, com tela explicando o motivo e tratamento de negação (inclusive "não perguntar de novo", com atalho para as configurações).
- Não duplica: compara o celular normalizado (só dígitos, sem +55; celular antigo de 10 dígitos casa com o de 11). Ao fim mostra: importados, já existiam, sem telefone ignorados. Pode reimportar.
- **Lista** clientes com busca por nome (sem acento) ou celular; **edita** (nome e celular obrigatórios, máscara `(DD) 9XXXX-XXXX`, aniversário opcional com calendário, pode limpar ou guardar sem ano); **cria** (botão +) e **exclui** com confirmação.

## Modelo de dados (pronto para a exportação futura)
Cliente: `id` (UUID em texto, estável), `nome`, `celular` (só dígitos nacionais), `aniversario` (ISO `AAAA-MM-DD` ou `--MM-DD` sem ano), `criadoEm` e `atualizadoEm` (ISO-8601 UTC).

## Instalar o APK
`app/build/outputs/apk/debug/app-debug.apk` (depois de compilar). Com o celular em modo desenvolvedor e depurar USB:
```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Ou copie o arquivo para o celular e abra-o (permitir "instalar apps desconhecidos" para o gerenciador de arquivos). Android 8.0+ (API 26).

## Compilar
Requer JDK 17+ (testado com 21) e Android SDK (platform 36). Crie `local.properties` com `sdk.dir=/caminho/do/Sdk` (não versionado), então:
```
./gradlew testDebugUnitTest   # testes unitários (domain/application)
./gradlew assembleDebug       # gera o APK de debug
```

## Arquitetura
Hexagonal, em `com.systekna.zion.clientes`: `domain` (modelo, regras de telefone/aniversário, portas `ClienteRepository` e `FonteDeContatos`), `application` (casos de uso), `infrastructure` (Room + adaptador ContactsContract), `ui` (Compose, ViewModels, tema ZION a partir de `zion-agenda/design-tokens.md`).

## Limitações do MVP
- **Exportação para o ZION Agenda (PWA) não existe ainda.** Está prevista para depois, em CSV, JSON ou Excel (.xlsx), no formato que o gestor escolher; o modelo acima já foi preparado para isso. Hoje os dados ficam apenas neste aparelho (sem backup).
- Só o primeiro número do contato é importado (preferência pelo tipo celular). Contatos já importados não são atualizados na reimportação.
- Aniversário vem apenas do evento "aniversário" do contato.
- APK de debug (não assinado para loja); sem tela de configurações, sem tema escuro (o ZION é claro).
- Fonte: Nunito Sans variável (OFL, ver `OFL.txt`) embarcada em `res/font`; pesos 400 a 900 via variação de eixo (API 26+).
- Testado por testes unitários e compilação; não foi validado em aparelho/emulador nesta entrega.
