# Contribuindo com o AudioMux TV

Este repositório (`morbyte1/nuvio-tv-audiomux`) é um fork pessoal de [Nuvio Arc](https://github.com/ysosrs123/NuvioTV-Fork) (baseado em [NuvioTV](https://github.com/NuvioMedia/NuvioTV)), focado na integração dedicada com o servidor [`nuvio-audiomux`](https://github.com/morbyte1/nuvio-audiomux) para Android/Google TV (TCL 43S5K).

## Onde reportar problemas

- **Bugs do AudioMux TV:** abra uma issue neste repositório (`morbyte1/nuvio-tv-audiomux`) informando a versão do app (`Configurações > Sobre`), o modelo da TV, se estava em LAN ou Tailscale e, se possível, logs do servidor `nuvio-audiomux` / `adb logcat`.
- **Não reporte problemas deste fork** no GitHub ou Discord oficiais do NuvioTV nem no repositório do Nuvio Arc.

## Convenções para mudanças

1. Leia [`AGENTS.md`](AGENTS.md), [`GEMINI.md`](GEMINI.md) e as regras em [`.agents/rules/`](.agents/rules/).
2. Para mudanças médias/grandes, siga o fluxo [`/idea`](.agents/skills/idea/SKILL.md) → [`/task-plan`](.agents/skills/task-plan/SKILL.md) → [`/task-run`](.agents/skills/task-run/SKILL.md).
3. Mantenha toda lógica nova isolada em `app/src/main/java/com/nuvio/tv/audiomux/` e minimize edições em arquivos do upstream.
4. Preserve o design system oficial do Nuvio Arc (`androidx.tv.material3`, `NuvioTheme`, `nuvioGlass` / `arcSurface`).
5. Nunca commite keystores, senhas, `.env*` ou `local.properties`.

## Licença

GPL-3.0, seguindo o [NuvioTV](https://github.com/NuvioMedia/NuvioTV) e o [Nuvio Arc](https://github.com/ysosrs123/NuvioTV-Fork). Veja [`LICENSE`](LICENSE).
