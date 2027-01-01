---
paths:
  - "app/src/main/java/com/nuvio/tv/audiomux/*Screen.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/*Panel.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/*Dialog.kt"
  - "app/src/main/java/com/nuvio/tv/audiomux/*Overlay.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/settings/ContentDiscoverySettingsContent.kt"
  - "app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt"
---

# Design System Oficial do Nuvio Arc (TV)

Toda interface do **AudioMux TV** deve parecer **nativa do Nuvio Arc** — sem aparência de tela adicionada por fora, sem verde neon e sem poluição visual.

## Componentes e Tokens Obrigatórios

- **Prefira `androidx.tv.material3.*`** (`Text`, `MaterialTheme`, `Card`, `CardDefaults`, `Border`) em vez de `androidx.compose.material3.*`.
- **Use os tokens do tema ativo:** `NuvioTheme.colors` (`Background`, `BackgroundElevated`, `BackgroundCard`, `PlayerOverlay`, `TextPrimary`, `FocusRing`, `BorderMuted`, `Secondary`, `Error`, `Warning`, `Info`, `Success`), `NuvioTheme.extendedColors` (`textSecondary`, `textTertiary`), `NuvioTheme.focusRing`, `NuvioTheme.radii` e `NuvioTheme.spacing`.
- **Suporte os dois visuais do Nuvio Arc (V2 Glass e Original/Arc Surface):**
  - Painéis externos: `GlassRole.PANEL` (`stoneCard = true`) ou `SurfaceKind.PANEL`.
  - Cards/linhas de fonte: `GlassRole.CONTROL` + `nuvioV2Focus` + `nuvioRemoteClick` (V2) ou `androidx.tv.material3.Card` com `arcSurfaceColor`, `arcControlLine`, `ObsidianGlass.originalCutRing` e `NuvioTheme.focusRing.border(...)` (Original).
  - HUD/banners sobre o vídeo: `GlassRole.HUD` ou `SurfaceKind.PLAIN`.
  - Diálogos: `NuvioDialog` (seguindo `WebLinkDialog`) com ações via `SettingsDialogActionRow` / `SettingsDialogActionButton`.
- **Não invente cores fixas** (ex.: `Color(0xFF00FF00)`, verde neon em bordas/fundos de card, `Color.Black.copy(0.78f)` com borda branca em pill avulso).

## Diretrizes de Produto (AudioMux TV)

- **Lista de fontes limpa:** mantenha cabeçalhos discretos por categoria (`textTertiary`), título claro e descrição concisa. **Não** adicione badges redundantes como `"1080p • Recomendado"`, `"Remux"`, `"Direto"` ou `"4K pesado"`.
- **Indicador de status sutil:** `AudioMuxStatusBadge` usa ponto discreto de `6.dp` + texto em `textSecondary`, nunca pill chamativo.
- **Sem fluxos multi-addon:** não exponha abas, chips ou gerenciador de múltiplos addons.
- **Navegação D-Pad obrigatória:** todo elemento clicável precisa ter foco visível usando o anel/superfície padrão do app, tamanho legível a distância de sofá (1080p) e textos em **português do Brasil**.
- **QR Code (`/sync`):** siga o padrão de `WebLinkDialog` (`180.dp` / `168.dp`, `margin = 1`, fundo branco com `NuvioTheme.radii.sm`).

## Verificação Estática Recomendada

Quando não for possível compilar localmente por falta de RAM, confira com `grep`:
- Zero imports indevidos de `androidx.compose.material3.Button`/`Surface`/`Text`/`MaterialTheme` nos componentes AudioMux.
- Assinaturas e enums reais (`GlassRole`, `SurfaceKind`, `nuvioGlass`, `nuvioV2Focus`, `arcSurface`, `SettingsDialogActionButton`) verificados diretamente em `ui/v2/` e `ui/screens/settings/`.
