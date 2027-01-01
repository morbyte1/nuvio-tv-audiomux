---
name: task-plan
description: Planeja tecnicamente uma tarefa definida no AudioMux TV com investigação real do código, impacto no fork/upstream, estratégia de testes (TDD) e etapas executáveis. Grava docs/planos/NNN-slug.md como aguardando-aprovacao sem editar código de produção.
---

# /task-plan — Planejamento Técnico Verificável (AudioMux TV)

Transforma uma tarefa definida ou ideia aprovada em um plano técnico estruturado e executável. **Não implementa código.** O plano aguarda aprovação humana explícita antes de qualquer execução.

## Argumentos e Pré-requisitos

- `$ARGUMENTS`: Descrição da tarefa ou caminho de uma ideia (`docs/ideias/NNN-*.md`).
- Se a tarefa estiver vaga ou sem escopo fechado, sugira `/idea` antes.
- Leia:
  1. `GEMINI.md`, `AGENTS.md` e `docs/README.md`.
  2. O template em `docs/templates/plano.md`.
  3. As regras em `.agents/rules/` correspondentes aos arquivos envolvidos (`audiomux-player-hls.md`, `design-nuvio-arc.md`, `build-ci-adb.md`, `testes-e-seguranca.md`).

## Fases do Planejamento

### 1. Investigação no Código
- Mapeie o fluxo real em `app/src/main/java/com/nuvio/tv/audiomux/`, nos pontos de toque do Nuvio Arc e, se aplicável, em `../nuvio-audiomux` (SOMENTE LEITURA, sem ler `.env*`).
- **Subagentes na investigação (quando amplo):** se a tarefa atravessar 2+ áreas independentes (ex.: Design System/UI do Nuvio Arc + pipeline Media3/HLS + contrato do backend `../nuvio-audiomux`), dispare até 2–3 subagentes `research` em paralelo (`Model: "flash"`, somente leitura) para mapear consumidores e contratos sem poluir o contexto principal. Para escopos curtos (1–2 arquivos), pesquise diretamente.
- Toda afirmação técnica deve ter evidência (`arquivo:linha`).
- Se o planejamento partir de logs da TV (`adb logcat`), valide antes `versionCode`/`versionName` instalados.
- Separe com rigor: **fato**, **hipótese** e **lacuna**. Nunca presuma nomes de funções, tokens do tema, APIs do Media3 ou endpoints.

### 2. Mapeamento de Consumidores e Efeitos Colaterais
Para cada classe, Composable, contrato HTTP ou configuração alterada:
- Localize todos os consumidores no repositório.
- Avalie se a mudança pode ficar 100% isolada em `app/src/main/java/com/nuvio/tv/audiomux/` ou se exige toque mínimo em arquivo do upstream.
- Verifique impactos em:
  - RAM/storage e desempenho da **TCL 43S5K** (`armeabi-v7a`, 1080p @ 60 Hz).
  - Design system oficial do Nuvio Arc (V2 Glass **e** Original/Arc Surface) e foco D-Pad.
  - Timeouts OkHttp vs. janela de espera de `20s` / `503 Retry-After` do servidor.
  - Auto-update (`UpdateRepository`, `ReleaseSelector`, `VersionUtils`, `build-audiomux-apk.yml`).
  - Segurança (`ADMIN_PIN`, `/api/v2/*`, `network_security_config.xml`, `local.properties`).
  - Compatibilidade com versões anteriores do `../nuvio-audiomux` (fallback gracioso).

### 3. Estratégia de Testes (TDD)
Defina a matriz de testes antes de descrever as etapas:

| Critério de Aceitação | Teste (arquivo/caso) | Tipo (`unit`/`static`/`tv`) | Comando / Validação | Falha Esperada (Red) |
| :--- | :--- | :--- | :--- | :--- |
| Ex.: Deriva URL `/status` | `AudioMuxStatusClientTest.kt` | `unit` | `./gradlew :app:testFullDebugUnitTest --tests "com.nuvio.tv.audiomux.*" --no-daemon` | `AssertionError: esperado X, recebido Y` |

- A falha esperada deve ser sempre de **asserção**, nunca erro de sintaxe, import ou ambiente.
- Considere a limitação de RAM local (`~5,6 GiB`): indique se a validação Gradle roda localmente ou apenas no CI/GitHub Actions, e defina validação estática complementar quando aplicável.
- Casos aceitos como `tdd: exempt`: documentação, copy/strings em pt-BR ou ajustes puramente visuais em Compose. Cada exceção exige justificativa e validação alternativa.

### 4. Etapas Executáveis
Divida o plano em etapas pequenas e atômicas:
- Objetivo em uma frase clara.
- Lista exata de arquivos a criar ou alterar (separando pacote `audiomux/`, upstream e eventual mudança autorizada no `../nuvio-audiomux`).
- Dependências (`Depende de: nenhuma | Etapa X`).
- Modo de execução (`Execução: sequencial | paralela com Etapa X (arquivos disjuntos)`). Só marque como paralela se não compartilhar arquivos nem contratos em edição.
- Nível de risco (`baixo`, `medio`, `alto`).
- Marcação de TDD (`tdd: required` ou `tdd: exempt` com motivo).
- Comando/critério de validação da etapa.
- Critério de conclusão observável.

### 5. Gravação do Plano
- Salve em `docs/planos/NNN-slug.md` (descubra o próximo `NNN` listando `docs/planos/`). Nunca sobrescreva planos existentes.
- **Frontmatter obrigatório:**
  ```yaml
  id: "NNN"
  titulo: "Nome da Tarefa"
  status: aguardando-aprovacao
  risco: baixo | medio | alto
  criado: AAAA-MM-DD
  aprovado_em: null
  aprovado_por: null
  ideia: docs/ideias/NNN-slug.md # ou null
  ```
- **Seções obrigatórias:** Contexto e objetivo, Não-objetivos, Investigação, Mudança proposta, Estratégia de testes, Etapas, Riscos e mitigação, Validação final, Aprovação, Log de execução (inicia vazio) e Resultado.

## Limites e Interrupções

- Não edite código de produção, testes, `app/build.gradle.kts`, workflows ou arquivos protegidos durante o planejamento.
- Não edite `../nuvio-audiomux` sem autorização explícita do usuário.
- Não altere o status para `aprovado` por conta própria; a aprovação é exclusiva do usuário.
- Não crie `TASKS.md` nem checklists paralelos.
- Se houver ambiguidade de produto/UX, mudança no servidor parceiro, nova dependência Gradle ou aumento de RAM/ABI no APK, interrompa e consulte o usuário.
