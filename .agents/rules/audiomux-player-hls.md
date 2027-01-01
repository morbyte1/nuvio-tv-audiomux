---
paths:
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxLoadControl.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxLoadErrorHandlingPolicy.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxPlaybackBridge.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxStatusClient.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxPlayerStatusOverlay.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxErrorTranslator.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/AudioMuxSessionQueue.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerPlaybackNetworking.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt"
---

# Player Media3, HLS, Buffer e Progresso Real

Regras obrigatórias para o pipeline de reprodução do **AudioMux TV** na **TCL 43S5K** (~1–1,5 GB RAM, `armeabi-v7a`, 1080p @ 60 Hz).

## Contrato com o Servidor `../nuvio-audiomux`

- Os segmentos HLS do servidor têm duração padrão de **`4s`**.
- Em modo VOD sob demanda, `GET /proxy/hls/:token/:segment` aguarda até **`20s`** (1º segmento/seek) ou **`18s`** (segmentos seguintes) antes de responder **HTTP `503` com `Retry-After: 1`**.
- `GET /proxy/hls/:token/status` devolve progresso público sanitizado (`ok`, `stage`, `message`, `detail`, `bufferedSegments`, `totalSegments`, `cached`, `firstSegmentServed`) sem URLs, caminhos, headers ou tokens.

## Regras de Buffer e Timeouts

- **Timeout maior que a janela do servidor:** mantenha `useLongReadTimeout = true` (`65s`, `connectTimeout = 5s`) para URLs AudioMux em `PlayerMediaSourceFactory.kt` (HLS/DASH) e `PlayerPlaybackNetworking.kt`. Nunca reduza o `readTimeout` para `<= 25s`, ou o OkHttp dispara `SocketTimeoutException` antes do servidor responder `503 Retry-After: 1`.
- **Buffer calibrado contra oscilações de Wi-Fi 2.4 GHz:** mantenha em `AudioMuxLoadControl.kt` (preset padrão `BALANCED`):
  - `MIN_BUFFER_MS = 50_000`
  - `MAX_BUFFER_MS = 90_000`
  - `BUFFER_FOR_PLAYBACK_MS = 10_000` (~3 segmentos de 4s = 12s reais, evita travamentos em sequência logo no início)
  - `BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 16_000` (4 segmentos completos, evita loops de rebuffer)
  - `TARGET_BUFFER_BYTES = 64 * 1024 * 1024` (64 MB no `BALANCED`, `80 MB` no `HIGH`, `104 MB` no `MAX` — validado na TCL 43S5K com `205 MB` livres durante playback)
- **Teto de HTTP `503` consistente:** `PlayerLoadErrorHandlingPolicy.getMinimumLoadableRetryCount` e `getRetryDelayMsFor` devem ambos usar os tetos do AudioMux (`DEFAULT_START_CEILING_MS = 55_000L`, `DEFAULT_PLAYING_CEILING_MS = 75_000L`) quando o `503` vier de `/proxy/hls/`, nunca o teto genérico de `15s` de rate-limit.
- **Erros definitivos (`410`/`502`):** preserve failover rápido via `AudioMuxErrorTranslator.shouldFailoverImmediately` e tradução amigável em pt-BR via `AudioMuxPlaybackBridge.diagnoseServerAndTranslate`.

## Progresso em Tempo Real na UI

- `AudioMuxBackendStatusPoller` faz polling leve (`1,2s`) em `/proxy/hls/:token/status` **somente** enquanto `showLoadingOverlay || isBuffering` e `error == null`.
- Respostas `404/405/501` interrompem o polling graciosamente (`AudioMuxStatusFetchResult.NotSupported`) para compatibilidade com versões antigas do servidor.
- Durante o carregamento inicial, exiba a mensagem real diretamente em `LoadingOverlay.message`; durante rebuffer com vídeo aberto, use `AudioMuxBufferingStatusBanner` (sem pill preto genérico duplicando o overlay).
- `notifySegmentWait503()` não deve sobrescrever uma mensagem real do backend recebida há menos de `4s`.

## Checklist de Auto-Auditoria

Antes de concluir alterações nestes arquivos, revise o `git diff` verificando:
1. `readTimeout` continua > janela de `20s` do backend e `connectTimeout` continua curto (`5s`).
2. `AudioMuxLoadControl` mantém `BUFFER_FOR_PLAYBACK_MS > 4_000`, `REBUFFER >= 8_000` e heap seguro para TCL 43S5K.
3. `AudioMuxPlaybackBridge.clear()` é chamado ao encerrar/trocar para fonte não-AudioMux (evita mensagem presa de sessão anterior).
4. Nenhum arquivo do player ganhou código AudioMux extenso — toda lógica pesada permanece no pacote `audiomux/`.
