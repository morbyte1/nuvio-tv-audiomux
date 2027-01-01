---
name: idea
description: Descoberta e enquadramento de produto/arquitetura para o AudioMux TV sem escrever código. Investiga o problema, levanta evidências reais no app (e no servidor parceiro em modo somente leitura), pesquisa referências oficiais e propõe alternativas com critérios de aceitação. Grava em docs/ideias/ somente após aprovação explícita.
---

# /idea — Descoberta e Enquadramento no AudioMux TV

Transforma uma ideia, dor ou melhoria do **nuvio-tv-audiomux** (**AudioMux TV**) em uma proposta clara e verificável, **sem editar código de produção**. O documento em `docs/ideias/` é gravado somente após aprovação explícita do usuário.

## Pré-requisitos

1. Leia `GEMINI.md`, `AGENTS.md` e `docs/README.md`.
2. Quando o assunto tocar uma área específica, consulte a regra correspondente em `.agents/rules/` (`audiomux-player-hls.md`, `design-nuvio-arc.md`, `build-ci-adb.md`, `testes-e-seguranca.md`).
3. Nunca presuma arquivos, tokens de tema, APIs do Media3, endpoints do `../nuvio-audiomux` ou comportamentos não verificados no repositório ou na documentação oficial.

## Fases do Fluxo

### 1. Enquadramento Inicial
- Formule em poucas linhas: **qual é o problema real**, **em que momento da navegação ou reprodução na TV acontece** e a **restrição principal** (RAM/storage da TCL 43S5K, Wi-Fi 2.4 GHz, harmonia visual com o Nuvio Arc, isolamento do fork, compatibilidade com `../nuvio-audiomux`, segurança).
- Se faltar clareza ou houver decisões de produto/UX abertas, faça perguntas objetivas (ex.: `ask_question`) e aguarde a resposta antes de avançar.

### 2. Ancoragem no Repositório
- Localize os arquivos reais afetados em `app/src/main/java/com/nuvio/tv/audiomux/`, nos pontos de toque do Nuvio Arc e em `app/src/test/java/com/nuvio/tv/audiomux/`.
- Se envolver contrato HTTP/HLS, leia `../nuvio-audiomux` em modo **SOMENTE LEITURA** (sem ler `.env*` nem credenciais).
- Se houver logs da TV (`adb logcat`), confira a versão instalada (`dumpsys package com.nuvio.tv.audiomux`) conforme `.agents/rules/build-ci-adb.md`.
- Separe explicitamente:
  - **Fatos comprovados** (`arquivo:linha`).
  - **Hipóteses**.
  - **Lacunas de informação**.

### 3. Pesquisa de Referências
- Quando envolver AndroidX Media3/ExoPlayer, Jetpack Compose for TV (`androidx.tv.material3`), OkHttp, DataStore, design system do Nuvio Arc ou GitHub Actions, consulte o código real do repo e/ou documentação oficial.
- Registre apenas referências reais consultadas. Se a busca falhar ou estiver indisponível, declare a falha em vez de inventar.

### 4. Proposta de Alternativas
Apresente 2 a 3 abordagens viáveis comparando:
- **Esforço:** baixo, médio ou alto.
- **Risco:** regressão no player, consumo de RAM/storage na TCL 43S5K, conflito em merge futuro do `upstream`, impacto visual ou segurança.
- **Impacto:** benefício real para experiência na TV, estabilidade de playback, clareza da UI ou manutenção do fork.
- **Dependências / custo operacional:** apenas código Kotlin isolado no pacote `audiomux/` vs edição no Nuvio Arc vs alteração no servidor `../nuvio-audiomux` (exige autorização explícita) vs nova dependência Gradle.

### 5. Convergência da Proposta
Consolide a proposta selecionada com:
- Problema e contexto de uso na TCL 43S5K.
- Escopo e **não-escopo** explícito.
- Experiência esperada na TV (estados de carregamento, vazio, erro, foco D-Pad, mensagens em pt-BR, harmonia com o tema Nuvio Arc).
- Critérios de aceitação verificáveis (testáveis via JUnit em `app/src/test/java/com/nuvio/tv/audiomux/`, validação estática de design/contratos ou teste real na TV via APK/ADB).
- Perguntas em aberto ou riscos pendentes.

## Gravação em `docs/ideias/`

A gravação ocorre **exclusivamente após aprovação explícita do usuário**:

1. Use `docs/templates/ideia.md`.
2. Defina a numeração sequencial olhando os arquivos em `docs/ideias/` (`docs/ideias/NNN-slug.md`).
3. Use `status: aprovada` (ou `status: proposta` se ainda houver refinamento pendente).
4. Informe ao usuário o caminho do arquivo e o próximo passo: `/task-plan`.
