---
name: task-run
description: Executa um plano aprovado em docs/planos/ do AudioMux TV, etapa por etapa, com TDD comprovado quando o ambiente permitir, checagens estáticas do design system Nuvio Arc, registro de evidências no próprio plano e fechamento transparente. Não altera escopo, não lê segredos e não faz commit/push/tag/release/install sem autorização explícita.
---

# /task-run — Execução Coordenada de Plano Aprovado (AudioMux TV)

Executa **estritamente** o que está especificado em um plano previamente aprovado pelo usuário. O agente implementa, valida e registra evidências reais; o usuário decide commits, pushes, tags/releases no GitHub Actions e instalação na TV via ADB.

## Argumentos e Pré-condições

- `$ARGUMENTS`: Identificador `NNN` ou caminho `docs/planos/NNN-slug.md`.
- Sem argumento: liste os planos em `docs/planos/` e aguarde a escolha do usuário.

### Pré-condições Obrigatórias (todas devem ser checadas):
1. **Existência do Plano:** o arquivo existe em `docs/planos/` e é único para o `NNN`.
2. **Aprovação Explícita:** `status: aprovado`, com `aprovado_por` e `aprovado_em` preenchidos. Se estiver como `aguardando-aprovacao`, pare imediatamente e peça aprovação.
3. **Leitura de Contexto:** leia `GEMINI.md`, `AGENTS.md`, `docs/README.md` e as regras de `.agents/rules/` correspondentes às áreas tocadas.
4. **Verificação do Repositório:** rode `git status -s`. Se houver alterações não commitadas prévias não relacionadas ao plano, **pause e consulte o usuário**.
5. **Autorização para o Servidor Parceiro:** se o plano envolver qualquer arquivo em `../nuvio-audiomux`, confirme que há autorização explícita registrada na aprovação do plano.
6. **Capacidade do Ambiente:** verifique `free -h` antes de tentar qualquer comando Gradle.

## Execução com Subagentes (quando houver etapas disjuntas)

O agente principal atua como **coordenador único**:
- **Ondas paralelas:** se o plano marcar 2–3 etapas como paralelas com **arquivos 100% disjuntos** (ex.: UI isolada em `audiomux/`, testes unitários, ou backend `../nuvio-audiomux` quando autorizado), invoque subagentes `self` em paralelo (`Workspace: "inherit"`). Use `Model: "flash"` para etapas simples/mecânicas e `Model: "inherit"` para integração complexa (Media3, Compose TV, contratos HTTP).
- **Escopo fechado no prompt do subagente:** informe objetivo, **lista exata de arquivos permitidos**, exigência de TDD (ou `tdd: exempt` declarado) e comando de verificação. Proíba o subagente de: editar outros arquivos, editar `docs/planos/NNN-slug.md`, ler `.env*`/`local.properties`/keystores, operar a TV via ADB, fazer commit/push/tag ou reiniciar serviços.
- **Consolidação no coordenador:** após os subagentes concluírem, revise o diff integrado, registre os logs reais de cada etapa em `docs/planos/NNN-slug.md` e só então avance para a próxima onda.
- **Quando não delegar:** etapas pequenas, sequenciais ou que compartilham contratos rodam diretamente no agente principal.

## Ciclo de Execução e TDD

Para cada etapa do plano:

1. **Início:** marque a etapa como `[~] em-andamento` no próprio plano (mantendo o plano em `status: em-execucao`).
2. **Quando `tdd: required`:**
   - Escreva ou atualize o teste em `app/src/test/java/com/nuvio/tv/audiomux/` (e/ou em `../nuvio-audiomux/test/` quando autorizado) antes de editar o código de produção.
   - Se o backend `../nuvio-audiomux` for alterado: rode `node --import ./test/helpers/quietLogs.js --test test/ARQUIVO.test.js` (Red por asserção → Green).
   - No Android: se houver RAM suficiente, rode `./gradlew :app:testFullDebugUnitTest --tests "com.nuvio.tv.audiomux.*" --no-daemon` (Red → Green). Se não houver RAM disponível na sessão (~`5,6 GiB` total), declare explicitamente que o Gradle **não rodou localmente** e o motivo.
3. **Implementação mínima:** faça a menor alteração necessária, mantendo toda lógica nova isolada em `app/src/main/java/com/nuvio/tv/audiomux/`.
4. **Quando `tdd: exempt`:** execute a validação alternativa declarada (ex.: checagem de imports/assinaturas do design system Nuvio Arc, `git diff --check`, revisão de tokens/foco D-Pad).
5. **Conclusão da Etapa:** registre comandos, códigos de saída e evidências reais no Log de execução e marque `[x] concluida` no plano.

## Fechamento do Plano

1. **Verificações Finais:**
   - Se tocou em `../nuvio-audiomux` (autorizado): execute `node --check` nos arquivos alterados e `npm run test:fast` (ou `npm test` se FFmpeg disponível e aplicável).
   - No Android: execute `git diff --stat` e `git diff --check`. Execute testes Gradle se a máquina suportar ou registre explicitamente a pendência de build no GitHub Actions (`build-audiomux-apk.yml`).
2. **Auto-auditoria do Diff:** revise o `git diff` inteiro verificando:
   - Isolamento do fork (toque mínimo em arquivos originais do Nuvio Arc).
   - Design system Nuvio Arc (zero verde neon, zero badges redundantes, zero `androidx.compose.material3` cru desnecessário, suporte a V2 Glass + Original/Arc Surface).
   - Player/HLS (`readTimeout` > `20s`, `AudioMuxLoadControl` seguro para TCL 43S5K, `503 Retry-After`, `AudioMuxPlaybackBridge.clear()`).
   - Segurança (nenhum `ADMIN_PIN`, `/api/v2/*`, keystore, senha, `.env*` ou `local.properties`).
3. **Registro no Plano:** preencha `Log de execução` e `Resultado`.
4. **Status:** marque `status: concluido` apenas quando todas as etapas estiverem verificadas (registrando validação pendente de CI/TV se ainda não tiver sido compilado e testado na TCL 43S5K).
5. **Entrega:** apresente resumo objetivo por arquivo alterado, comandos executados com saídas reais, o que não pôde ser verificado localmente e próximos passos (commit/push/tag para disparar o GitHub Actions e validar na TV). Nunca execute `git commit`, `git push`, `git tag`, `adb install`/`pm install` ou `systemctl --user restart` sem autorização explícita.
