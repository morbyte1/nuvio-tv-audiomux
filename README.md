# AudioMux TV

Fork pessoal de [**Nuvio Arc**](https://github.com/ysosrs123/NuvioTV-Fork) (baseado em [NuvioTV](https://github.com/NuvioMedia/NuvioTV)) dedicado **100% ao servidor [`nuvio-audiomux`](https://github.com/morbyte1/nuvio-audiomux)**, otimizado para rodar na TV **TCL 43S5K** (Android/Google TV, `armeabi-v7a`, 1080p @ 60 Hz, ~1–1,5 GB RAM).

> O objetivo deste projeto é ter uma experiência **limpa, nativa e sem aparência de gambiarra**: toda a integração com o AudioMux segue o design system oficial do Nuvio Arc, esconde fluxos multi-addon desnecessários e prioriza estabilidade de reprodução (buffer, timeouts, `503 Retry-After` e progresso real do backend em português do Brasil).

---

## O que muda em relação ao Nuvio Arc oficial

- **Identidade própria:** `applicationId = "com.nuvio.tv.audiomux"`, nome **AudioMux TV** (instala lado a lado com o Nuvio/Nuvio Arc oficial sem conflito).
- **Fluxo 100% focado no AudioMux:**
  - Tela única de configuração (`AudioMuxSetupScreen`) com suporte a URL primária (LAN), URL alternativa (Tailscale/HTTPS) e `clientId` opcional (*Modo 2 Pessoas*).
  - Registro automático do manifesto preservando addons de catálogo (ex.: Cinemeta).
  - Lista de fontes unificada e ordenada (`Cache` → `Direto PT-BR` → `Remux` → `Fallback BR` → `Original + Leg.`), sem abas multi-addon, sem badges redundantes e integrada ao visual *glass/arc* do tema ativo.
- **Reprodução HLS calibrada para TCL 43S5K:**
  - `AudioMuxLoadControl`: buffer enxuto e estável (`MIN = 16s`, `MAX = 32s`, início `4,5s`, pós-rebuffer `8s`, teto de `28 MB` RAM) acima da duração de 1 segmento HLS (`4s`) do servidor.
  - `readTimeout` estendido (`65s`, `connectTimeout = 5s`) para URLs AudioMux, evitando `SocketTimeoutException` enquanto o FFmpeg gera segmentos e permitindo retries suaves via HTTP `503 Retry-After: 1`.
  - Teto de retries HTTP `503` ampliado (`55s` antes do 1º frame, `75s` durante reprodução) e failover automático de fontes com mensagens amigáveis em pt-BR.
- **Progresso real do backend em tempo real:**
  - Polling leve em `GET /proxy/hls/:token/status` durante carregamento e rebuffer, exibindo etapas reais como *"Extraindo faixa de áudio PT-BR..."*, *"Sincronizando áudio com o vídeo..."* e *"Preparando legendas..."* diretamente no `LoadingOverlay` nativo e em um banner discreto no rebuffer.
- **Ajuste de sincronia por QR Code (`/sync`):**
  - Diálogo nativo (`AudioMuxSyncQrDialog`) acessível pelo overlay de áudio do player para abrir o ajuste de sincronia pelo celular — sem armazenar `ADMIN_PIN` na TV.
- **Auto-update próprio:**
  - Aponta exclusivamente para [`morbyte1/nuvio-tv-audiomux`](https://github.com/morbyte1/nuvio-tv-audiomux/releases) (incluindo prereleases), notificando novas versões direto na TV sem precisar de ADB.
- **Isolamento do código:**
  - Toda lógica nova vive em `app/src/main/java/com/nuvio/tv/audiomux/`, com apenas 9 pontos de toque mínimos no restante do app para facilitar merges do `upstream`.

---

## Perfil da TV Alvo (TCL 43S5K)

| Item | Especificação |
| --- | --- |
| **Sistema** | Android / Google TV (`armeabi-v7a`, 32-bit) |
| **Memória / Storage** | ~1–1,5 GB RAM / 8 GB armazenamento |
| **Tela** | Full HD `1920x1080` @ 60 Hz, HDR10 |
| **Rede** | Wi-Fi 2.4 GHz / Ethernet (cabo recomendado) |

---

## Build, Release e Auto-Update

O APK assinado (`fullRelease`, `armeabi-v7a`, sem Usenet embutido) é compilado pelo GitHub Actions em [`.github/workflows/build-audiomux-apk.yml`](.github/workflows/build-audiomux-apk.yml) (runner `ubuntu-latest` com `-Xmx6144m`).

### Disparar um novo build + Release (ativa auto-update na TV)
O workflow **não** roda em push comum na `main`. Ele dispara por:
1. **GitHub → Actions → Build AudioMux TV APK → Run workflow** (`publish_release = true` por padrão), **ou**
2. **Push de uma tag `v*`:**
   ```bash
   git tag v1.1.0-audiomux.11
   git push origin v1.1.0-audiomux.11
   ```

Cada release gera `versionCode = 1600 + GITHUB_RUN_NUMBER` e grava `<!-- nuvio-fork-version-code: N -->` nas notas, lido automaticamente pelo app na TV.

### Chaves de API no Build (`LOCAL_PROPERTIES_BASE64`)
Copie [`local.example.properties`](local.example.properties) para `local.properties` (nunca commite), preencha as chaves essenciais (**`TMDB_API_KEY`**, **`IMDB_RATINGS_API_BASE_URL`**, **`INTRODB_API_URL`**, **`TVDB_API_KEY`**, **`TRAILER_API_URL`**) e **`MDBLIST_CLIENT_ID`** (rastreamento OAuth). Gere o secret do GitHub Actions com:

```bash
base64 -w 0 local.properties
```

As notas agregadas do MDBList (API Key) e o template de pôsteres customizados (RPDB/Top Posters) são configurados diretamente dentro do app, sem rebuild.

### Instalação inicial via ADB (somente uma vez)
Depois de instalar a versão `v1.1.0-audiomux.10` (ou mais recente), as próximas atualizações aparecem automaticamente no app.

```bash
adb connect <IP_DA_TV>:5555
adb -s <IP_DA_TV>:5555 push app-full-armeabi-v7a-release.apk /data/local/tmp/audiomux.apk
adb -s <IP_DA_TV>:5555 shell "pm install -r /data/local/tmp/audiomux.apk; rc=\$?; rm -f /data/local/tmp/audiomux.apk; exit \$rc"
adb -s <IP_DA_TV>:5555 shell "dumpsys package com.nuvio.tv.audiomux | grep -E 'versionCode|versionName|lastUpdateTime'"
```

> Em TVs com Wi-Fi 2.4 GHz e pouca RAM, `adb push` + `pm install -r` é mais confiável que `adb install` em stream.

---

## Servidor Parceiro (`nuvio-audiomux`)

Este app espera um servidor [`nuvio-audiomux`](https://github.com/morbyte1/nuvio-audiomux) acessível via LAN (`http://192.168.x.x:7000`) ou Tailscale HTTPS (`https://seu-host.ts.net`). Endpoints públicos consumidos:

- `GET /health`
- `GET /manifest.json` e `GET /u/:clientId/manifest.json`
- `GET /stream/:type/:id.json` e `GET /u/:clientId/stream/:type/:id.json`
- `GET /proxy/hls/:token/master.m3u8`, `/proxy/hls/:token/:segment` e `/proxy/hls/:token/status`
- `GET /proxy/direct/:token` e `GET /proxy/smart/:token`
- `GET /sync`

O app **não** usa `/api/v2/*` nem armazena `ADMIN_PIN`.

---

## Documentação e Fluxo para Agentes de IA

- [`AGENTS.md`](AGENTS.md) — regras do projeto, isolamento, proibições e comandos.
- [`GEMINI.md`](GEMINI.md) — arquitetura, pacote `audiomux/`, pontos de toque, contrato com o servidor e invariantes.
- [`.agents/rules/`](.agents/rules/) — regras modulares por domínio (`audiomux-player-hls.md`, `design-nuvio-arc.md`, `build-ci-adb.md`, `testes-e-seguranca.md`).
- [`.agents/skills/`](.agents/skills/) — fluxos `/idea`, `/task-plan` e `/task-run`.
- [`docs/README.md`](docs/README.md) — sistema documental (`docs/ideias/`, `docs/planos/`, `docs/templates/`).

---

## Documentação Herança do Nuvio Arc (Upstream)

Os arquivos abaixo vêm do projeto base `ysosrs123/NuvioTV-Fork` e foram preservados como referência dos recursos herdados do player/biblioteca (não refletem as decisões específicas do AudioMux TV):

- [`docs/FEATURES.md`](docs/FEATURES.md) — lista completa de recursos do Nuvio Arc.
- [`BUILT_IN_USENET.md`](BUILT_IN_USENET.md) — motor Usenet (desativado por padrão nos builds AudioMux TV com `-ParcBuiltInUsenet=false`).
- [`STREAM_FALLBACK.md`](STREAM_FALLBACK.md) — documentação upstream de fallback de streams.
- [`PRIVACY.md`](PRIVACY.md) — política upstream do Nuvio Arc.

---

## Aviso Legal e Licença

**AudioMux TV** é um reprodutor de mídia pessoal sem qualquer conteúdo, catálogo ou link embutido. Você é responsável pelas fontes que conecta ao seu servidor.

Não reporte bugs ou dúvidas deste fork nos repositórios ou canais oficiais do **NuvioTV** ou do **Nuvio Arc**.

Licenciado sob a [**GNU General Public License v3.0**](./LICENSE), mantendo integralmente os créditos e avisos de direitos autorais do [NuvioTV](https://github.com/NuvioMedia/NuvioTV), do [Nuvio Arc](https://github.com/ysosrs123/NuvioTV-Fork) e das bibliotecas de terceiros originais (FFmpeg, dav1d, libdovi, AndroidX Media3, TRaSH Guides, fontes SIL OFL, etc.).
