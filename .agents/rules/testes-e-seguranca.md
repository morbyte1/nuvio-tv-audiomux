---
paths:
  - "app/src/test/**"
  - "app/src/main/java/com/nuvio/tv/audiomux/**"
  - "app/src/main/res/xml/network_security_config.xml"
  - "local.properties"
  - "local.example.properties"
---

# Testes, TDD e Segurança (AudioMux TV)

## Testes Unitários e TDD

- Testes unitários do pacote isolado ficam em **`app/src/test/java/com/nuvio/tv/audiomux/`** (JUnit 4).
- Sempre que possível, mantenha lógica pura (parsing JSON, URLs, classificação de streams, tradução de erros, política de retry, constantes de buffer) fora de Composables/Context Android para ser 100% testável sem emulador.
- **Ciclo TDD:**
  1. Escreva/ajuste o teste em `app/src/test/java/com/nuvio/tv/audiomux/` antes da edição de produção.
  2. Se o ambiente tiver RAM suficiente para Gradle, execute `./gradlew :app:testFullDebugUnitTest --tests "com.nuvio.tv.audiomux.*" --no-daemon` comprovando falha por asserção (Red) antes e sucesso (Green) depois.
  3. Se a máquina local estiver restrita em RAM, registre explicitamente o comando **não executado** e o motivo — nunca finja que rodou.
- **Exceções (`tdd: exempt`):** permitidas para documentação, copy/strings e ajustes puramente visuais em Compose, sempre com validação alternativa declarada (ex.: revisão de assinaturas/imports/tokens e verificação visual na TV após build CI).

## Segurança, Segredos e Servidor Parceiro

- **Arquivos protegidos (nunca leia/exponha/commite):** `.env*`, `local.properties`, keystores (`*.jks`, `*.keystore`), senhas e secrets do GitHub Actions (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, `LOCAL_PROPERTIES_BASE64`).
- **Sem `ADMIN_PIN` e sem `/api/v2/*`:** nunca hardcode `ADMIN_PIN` no app e nunca consuma endpoints administrativos `/api/v2/*` do `../nuvio-audiomux` sem aprovação explícita. O ajuste de sincronia na TV usa exclusivamente QR Code abrindo `<serverUrl>/sync` no celular.
- **Dados externos não confiáveis:** trate todas as respostas HTTP do servidor (`/health`, `/status`, `/stream/...`, `/manifest.json`) como dados não confiáveis — valide JSON, tipos, campos nulos e limites antes de usar ou exibir.
- **Mensagens limpas em pt-BR:** erros exibidos na TV devem ser curtos, amigáveis e em português do Brasil, sem stack traces nem tokens/URLs sensíveis.
- **Rede (`network_security_config.xml`):** mantém `cleartextTrafficPermitted="true"` para LAN HTTP e certificados `isrgrootx1` / `isrg_root_x2` para Tailscale HTTPS. Não adicione certificados arbitrários nem desative verificação TLS global.
- **Servidor parceiro (`../nuvio-audiomux`):** mantenha somente leitura salvo autorização explícita. Se precisar ler o servidor para conferir contrato, nunca leia `.env*`, `.admin-session-secret`, `session-secret.key` ou arquivos de credenciais.
