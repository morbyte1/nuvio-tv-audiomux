---
paths:
  - ".github/workflows/**"
  - "app/build.gradle.kts"
  - "gradle.properties"
  - "app/src/full/java/com/nuvio/tv/updater/**"
  - "app/src/main/java/com/nuvio/tv/updater/**"
---

# Build, GitHub Actions, Auto-Update e ADB (TCL 43S5K)

## Build e Limitação de RAM Local

- A máquina local tem ~**5,6 GiB de RAM total**, enquanto o build release Kotlin/Compose completo exige `-Xmx6144m`.
- O build oficial assinado (`:app:assembleFullRelease`) roda no GitHub Actions em [`.github/workflows/build-audiomux-apk.yml`](../../.github/workflows/build-audiomux-apk.yml) (`ubuntu-latest`) com:
  - `-PaudiomuxAbis=armeabi-v7a` (alvo TCL 43S5K)
  - `-ParcBuiltInUsenet=false`
  - `kotlin.compiler.execution.strategy=in-process` (em runners < 12 GB RAM) e `kotlin.incremental=false`
  - Exclui `lintVitalFullRelease`, `lintVitalAnalyzeFullRelease` e `lintVitalReportFullRelease`.
- Não declare que `:app:assembleFullRelease` ou `:app:testFullDebugUnitTest` passou sem tê-lo executado na sessão atual. Se não puder rodar localmente por RAM, informe explicitamente.

## Gatilhos do Workflow e Auto-Update

- `build-audiomux-apk.yml` dispara automaticamente em:
  1. push na branch **`main`** (ignorando alterações apenas em `docs/**`, `**.md` e `.agents/**`, publicando GitHub Release `--prerelease` para auto-update), ou
  2. `workflow_dispatch` (disparo manual na aba **Actions**, `publish_release = true` por padrão).
- **Auto-update ativo:** `app/build.gradle.kts` define `GITHUB_OWNER = "morbyte1"`, `GITHUB_REPO = "nuvio-tv-audiomux"`, `UPDATE_CHECK_ENABLED = true` e `FEATURE_IN_APP_UPDATES_ENABLED = true`.
- `UpdateRepository.kt` consulta a listagem de releases (incluindo `--prerelease`) e `ReleaseSelector.kt` / `VersionUtils.kt` comparam `<!-- nuvio-fork-version-code: N -->` (`1600 + GITHUB_RUN_NUMBER`) contra `BuildConfig.VERSION_CODE`.
- **Atenção:** builds anteriores ao commit `c47b0f8d4` (`versionCode <= 1568`, `1.1.0-nt.9.2`) estavam com o auto-update desligado e precisam de uma única instalação manual via ADB para entrar no ciclo automático.

## Instalação e Diagnóstico na TCL 43S5K (ADB)

- Em Wi-Fi 2.4 GHz, `adb install` via stream pode falhar após ~2 min. Prefira **`adb push` + `pm install -r`** e sempre remova o arquivo temporário em `/data/local/tmp/`:

```bash
adb mdns services
adb connect 192.168.1.104:5555
adb -s 192.168.1.104:5555 push CAMINHO.apk /data/local/tmp/audiomux.apk
adb -s 192.168.1.104:5555 shell "pm install -r /data/local/tmp/audiomux.apk; rc=\$?; rm -f /data/local/tmp/audiomux.apk; exit \$rc"
adb -s 192.168.1.104:5555 shell "dumpsys package com.nuvio.tv.audiomux | grep -E 'versionCode|versionName|lastUpdateTime'"
```

- Se o dispositivo aparecer como `offline`, rode `adb disconnect <ip>:5555 && adb connect <ip>:5555`.
- Para diagnóstico de reprodução/buffer/erro HTTP na TV:

```bash
adb -s 192.168.1.104:5555 logcat -d -v time | grep -iE "AudioMux|NuvioLoadErrPolicy|BUFFER_GATE|ExoPlayerImplInternal|SocketTimeoutException|503" | tail -n 120
```

- **Nunca** execute `git tag`, `git push`, `gh workflow run` ou publicação de release sem autorização explícita do usuário.
