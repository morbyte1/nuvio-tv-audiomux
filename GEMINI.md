# GEMINI.md — Arquitetura e Invariantes do AudioMux TV

Fonte enxuta da arquitetura técnica atual do **nuvio-tv-audiomux** (**AudioMux TV**).

- **Regras operacionais, proibições e comandos:** [AGENTS.md](AGENTS.md)
- **Visão geral, instalação e auto-update:** [README.md](README.md)
- **Fluxo documental (`/idea`, `/task-plan`, `/task-run`):** [docs/README.md](docs/README.md)
- **Regras detalhadas por área:** `.agents/rules/` (`audiomux-player-hls.md`, `design-nuvio-arc.md`, `build-ci-adb.md`, `testes-e-seguranca.md`)

---

## Identificadores e Runtime

- **Nome / pacote:** `AudioMux TV` (`applicationId = "com.nuvio.tv.audiomux"`, `app_name` em `values/strings.xml` e `values-pt-rBR/strings.xml`)
- **Base / upstream:** fork pessoal de `ysosrs123/NuvioTV-Fork` (remote `upstream`, push desabilitado)
- **Repositório:** `morbyte1/nuvio-tv-audiomux` (remote `origin`)
- **Servidor parceiro:** `../nuvio-audiomux` (Node.js/FFmpeg; tratar como somente leitura salvo autorização explícita)
- **SDK / stack:** Kotlin, Jetpack Compose + `androidx.tv.material3`, Hilt, DataStore, OkHttp, Media3 `1.8.0` (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 36`)
- **ABI principal:** `armeabi-v7a` (`-PaudiomuxAbis=armeabi-v7a`, `-ParcBuiltInUsenet=false`)
- **TV alvo:** TCL 43S5K (Android/Google TV, ~1–1,5 GB RAM, 8 GB storage, 1080p @ 60 Hz, Wi-Fi 2.4 GHz / Ethernet)
- **Rede:** `app/src/main/res/xml/network_security_config.xml` permite HTTP em LAN (`cleartextTrafficPermitted="true"`) e HTTPS Tailscale (`isrgrootx1` / `isrg_root_x2`)
- **Auto-update:** ativo em `app/build.gradle.kts` (`GITHUB_OWNER = "morbyte1"`, `GITHUB_REPO = "nuvio-tv-audiomux"`, `UPDATE_CHECK_ENABLED = true`, `FEATURE_IN_APP_UPDATES_ENABLED = true`)
- **Versionamento CI:** `versionCode = 1600 + GITHUB_RUN_NUMBER`, `versionName = 1.1.0-audiomux.<N>` (ou nome da tag `v*` sem o prefixo `v`)

---

## Estrutura do Repositório

### `app/src/main/java/com/nuvio/tv/audiomux/` — Pacote Isolado
- `AudioMuxConfigStore.kt` — DataStore `audiomux_config` (`serverUrl`, `fallbackUrl`, `clientId`, `useFallbackAsActive`), normalização e montagem de `/manifest.json`, `/u/:clientId/manifest.json`, `/health` e `/sync`.
- `AudioMuxBootstrap.kt` — Registra/atualiza automaticamente o endpoint do AudioMux no `AddonRepository` preservando addons de catálogo (ex.: Cinemeta, pois o servidor declara `catalogs: []`).
- `AudioMuxHealthClient.kt` — `GET /health` via OkHttp com timeout curto e resumo pt-BR (`AudioMuxHealthStatus`, `summaryPtBr()`).
- `AudioMuxStatusClient.kt` — `GET /proxy/hls/:token/status` via OkHttp com timeout curto (`2,5s`), derivando URL de status a partir de `master.m3u8` ou segmentos HLS e tratando `404/405/501` como `NotSupported`.
- `AudioMuxPlaybackBridge.kt` — Ponte singleton leve entre Media3/OkHttp e a UI do player (`statusMessage`, `statusStage`, `lastActiveUrl`, polling do backend, ocultar fonte na sessão e diagnóstico de erro HTTP).
- `AudioMuxPlayerStatusOverlay.kt` — `AudioMuxBackendStatusPoller` (polling de `1,2s` apenas durante carregamento/rebuffer) e `AudioMuxBufferingStatusBanner` (banner discreto no estilo `GlassRole.HUD` / `SurfaceKind.PLAIN`).
- `AudioMuxStreamClassifier.kt` — Classifica `CACHE`, `DIRECT_PTBR`, `REMUX`, `BR_FALLBACK`, `ORIGINAL_SUBBED` via `bingeGroup` + fallback `name`/`title` e ordena priorizando `1080p`.
- `AudioMuxSessionQueue.kt` — Fila de failover por sessão e ocultação temporária de fontes que falharam ou foram puladas.
- `AudioMuxErrorTranslator.kt` — Tradução amigável em pt-BR para HTTP `503`, `404`, `410`, `502` e servidor offline, além de `shouldFailoverImmediately` e `shouldRefreshStreamsOnHttpError`.
- `AudioMuxLoadErrorHandlingPolicy.kt` — Helpers/política para HTTP `503` + `Retry-After` em `/proxy/hls/` (`DEFAULT_START_CEILING_MS = 55s`, `DEFAULT_PLAYING_CEILING_MS = 75s`, `DEFAULT_RETRY_AFTER_CAP_MS = 5s`).
- `AudioMuxLoadControl.kt` — `DefaultLoadControl` calibrado para estabilidade na TCL 43S5K (`MIN = 16s`, `MAX = 32s`, `PLAYBACK = 4,5s`, `REBUFFER = 8s`, `BACK_BUFFER = 2s`, `TARGET = 28 MB`).
- `AudioMuxStreamsPanel.kt` — Painel unificado de seleção de fontes integrado ao design system oficial do Nuvio Arc (sem abas multi-addon, sem verde neon e sem badges redundantes).
- `AudioMuxSetupScreen.kt` e `AudioMuxSetupViewModel.kt` — Tela única de configuração do servidor (reutilizada no onboarding e em Configurações), incluindo o indicador sutil `AudioMuxStatusBadge`.
- `AudioMuxSyncQrDialog.kt` — Diálogo com QR Code local para `<serverUrl>/sync` (no padrão `NuvioDialog` / `WebLinkDialog`) e `AudioMuxHealthDiagnosticsCard`.

### Pontos de Toque no Código do Nuvio Arc (apenas 9 arquivos)
- `MainActivity.kt` — Fluxo de onboarding direcionando para configuração do servidor AudioMux.
- `ui/screens/addon/AddonManagerScreen.kt` — Substitui a tela multi-addon por `AudioMuxSetupScreen`.
- `ui/screens/settings/ContentDiscoverySettingsContent.kt` — Rótulo da entrada de configurações para `"Servidor AudioMux"`.
- `ui/screens/stream/StreamScreen.kt` — Renderiza `AudioMuxStreamsPanel` dentro de `GlassRole.PANEL` / `SurfaceKind.PANEL` quando `audioMuxConfig.isConfigured`.
- `ui/screens/player/PlayerRuntimeControllerInitialization.kt` — Seleciona `AudioMuxLoadControl.build()` para URLs AudioMux, chama `noteStreamStarted(url)`, limpa ao encerrar e traduz erros em `onPlayerError`.
- `ui/screens/player/PlayerPlaybackNetworking.kt` — Usa `useLongReadTimeout = true` (`65s`, `connectTimeout = 5s`) para URLs AudioMux em `sharedFilmClientFor`.
- `ui/screens/player/PlayerMediaSourceFactory.kt` — Usa `useLongReadTimeout = true` (`65s`) para HLS/DASH AudioMux e integra `AudioMuxLoadErrorHandlingPolicy` (incluindo `getMinimumLoadableRetryCount`) em `PlayerLoadErrorHandlingPolicy`.
- `ui/screens/player/PlayerScreen.kt` — Conecta `AudioMuxBackendStatusPoller`, `AudioMuxBufferingStatusBanner`, `LoadingOverlay.message` e `ErrorOverlay` (com ações de outras fontes e MPV).
- `ui/screens/player/AudioSelectionOverlay.kt` — Botão de abrir `AudioMuxSyncQrDialog` (`/sync`) e ação de pular/ocultar fonte na sessão.

### Auto-update, CI e Testes
- `app/src/full/java/com/nuvio/tv/updater/UpdateRepository.kt` e `UpdateViewModel.kt` — Consulta `GET /repos/morbyte1/nuvio-tv-audiomux/releases` (inclui `--prerelease`).
- `app/src/main/java/com/nuvio/tv/updater/ReleaseSelector.kt` e `VersionUtils.kt` — Compara `<!-- nuvio-fork-version-code: N -->` contra `BuildConfig.VERSION_CODE`.
- `.github/workflows/build-audiomux-apk.yml` — Compila `fullRelease` (`armeabi-v7a`, sem Usenet embutido) e publica GitHub Release (`--prerelease`).
- `app/src/test/java/com/nuvio/tv/audiomux/AudioMuxStatusClientTest.kt` — Testes unitários do pacote `audiomux`.

---

## Contrato Público Consumido do `../nuvio-audiomux`

- `GET /health` — disponibilidade, FFmpeg/FFprobe, jobs ativos, caches, disco livre e uptime.
- `GET /manifest.json` e `GET /u/:clientId/manifest.json` — manifesto do addon (com suporte ao Modo 2 Pessoas).
- `GET /stream/:type/:id.json` e `GET /u/:clientId/stream/:type/:id.json` — lista de streams (Cache, Direto PT-BR, Remux, Fallback BR, Original + Leg.).
- `GET /proxy/hls/:token/master.m3u8` e segmentos `/proxy/hls/:token/:segment` — playback HLS (retorna `503 Retry-After: 1` se o segmento ainda estiver sendo gerado em até ~20s).
- `GET /proxy/hls/:token/status` — progresso público sanitizado (`resolving_sources`, `probing_media`, `extracting_audio`, `syncing_audio`, `preparing_subtitles`, `generating_segments`, `seeking`, `recovering_stream`, `cached`, `ready`, `error`), sem URLs/caminhos/credenciais.
- `GET /proxy/direct/:token` e `GET /proxy/smart/:token` — redirecionamento direto/inteligente.
- `GET /sync` — página web de sincronia de áudio aberta via QR Code no celular.

---

## Invariantes Técnicos

- **Isolamento estrito:** lógica nova fica em `app/src/main/java/com/nuvio/tv/audiomux/`. Mudanças em arquivos do Nuvio Arc devem ser mínimas e fáceis de reconciliar com `upstream`.
- **Harmonia visual:** toda UI AudioMux reutiliza tokens e superfícies oficiais do Nuvio Arc (`NuvioTheme`, `androidx.tv.material3`, `nuvioGlass`, `nuvioV2Focus`, `arcSurface`, `NuvioDialog`, `SettingsDialogActionButton`) — detalhes em `.agents/rules/design-nuvio-arc.md`.
- **Timeouts vs. 503:** o `readTimeout` para URLs AudioMux (`65s`) deve permanecer sempre **maior** que a janela de espera do backend por segmento (~`20s`), para receber `503 Retry-After: 1` limpo em vez de `SocketTimeoutException` — detalhes em `.agents/rules/audiomux-player-hls.md`.
- **Buffer calibrado:** `BUFFER_FOR_PLAYBACK_MS` (`10s`) e `BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS` (`16s`) ficam bem acima da duração de 1 segmento HLS (`4s`) do servidor, com teto padrão `64 MB` (`50s–90s` no preset `BALANCED`) validado na TCL 43S5K.
- **Auto-update e CI:** o workflow dispara automaticamente em push na `main` (ignorando docs/markdown/`.agents/**`) ou via `workflow_dispatch` (detalhes em `.agents/rules/build-ci-adb.md`).
- **Segurança:** sem `ADMIN_PIN` no app, sem chamadas a `/api/v2/*` sem aprovação explícita, e zero segredos/keystores no Git (detalhes em `.agents/rules/testes-e-seguranca.md`).
