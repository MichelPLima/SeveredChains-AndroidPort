# patches/

Alterações sobre o upstream, aplicadas em ordem por `scripts/aplicar-patches.sh`.

Convenção: `NNNN-assunto-curto.patch`, um assunto por patch.

Os patches podem conter linhas CRLF (parte dos arquivos do upstream, como `Config.java`, é CRLF no repositório). Não abrir/salvar em editor que converta fim de linha; o `.gitattributes` marca `*.patch -text`.

Patches:

| Nº | Assunto | Fase |
|---|---|---|
| 0001 | Forçar contexto GLES 3.2 (`-Dsc.renderer=gles` ou `renderer=gles` no config.conf) ✅ | 0 |
| 0002 | Plataforma Android (`-Dsc.platform=android`): `AndroidPlatformManager`, `AndroidWindow`, `AndroidInput`, `AndroidBridge` (natives da ponte, `libscjvm.so`) ✅ | 3 (M3) |
| 0003 | GLES: depth buffer em `DEPTH_COMPONENT32F` (DEPTH_COMPONENT + FLOAT é inválido no GLES) | 3 (M3) |
| 0004 | GLES: samplers sem `layout(location/binding)` no GLSL ES; `-Dsc.gles.samplerLayout=keep` volta ao anterior | 3 (M3) |
| 0005 | GLES: diagnóstico do renderer (`-Dsc.gles.diag=true`): mensagens do driver, `glGetError`, uniforms por programa, conferência de upload, sonda da VRAM | 3 (M3) |
| 0006 | Android: sair sem chamar o JavaFX (`Platform.exit()` derrubava o Voltar) | 3 (M3) |
| 0007 | Port: sem o selo anti-slop (`gfx/textures/noslop.png` + legenda "Made by Monoxide and other humans") na tela de abertura | 3 (M3) |
| 0008 | GLES: pular desenho com menos vértices que uma primitiva (a Adreno reportava como erro grave, que virava notificação na batalha) | 3 (M3) |
| 0009 | Android: identidade do port (`AndroidPort`): versão "3.0.0 - Android X" na tela título e no log, crash e link de problemas do "About" apontando para o port, `openUrl` pelo app | 3 (M3) |
| 0010 | Android: sem Discord Rich Presence e sem o depurador JavaFX ("Debug: open debugger") | 3 (M3) |
| 0011 | Tradução PT-BR do Projeto Dragoon nos discos: `PtBrDiscText` (tabela de caracteres e detecção), `PtBrScriptMemory` (textos realocados pelos tradutores), `SharedDiscFiles` (dublagem LODXA00-02 do disco mais antigo), `;` tolerado no `ScriptPatcher` | 4 |
| 0012 | Idioma pt_BR: `lang/*.pt_BR.lang`, `LocalizedGfx` + `gfx/ui/title_menu.pt_BR.png` (menu da tela título), título da ordem de turnos pelo I18n | 4 |
| 0013 | Mods por categoria: `ModCategories` + `lod_core/mod_categories.txt` (pacote HD), grupos recolhíveis na `ModsScreen`, `lang/pacotehd.pt_BR.lang` | 4 |
| 0014 | Listas com linhas ocultas: `VerticalLayoutScreen` navega e rola contando só as linhas visíveis (cursor em linha em branco, toque destacando a linha de cima); A abre/fecha a categoria na `ModsScreen`, Select marca o grupo | 4 |
| 0015 | Quadros por segundo, fase 1: opção Original/60/120 FPS; `FramePacer` decide pelo relógio quais quadros rodam um passo da lógica; os quadros extras redesenham o último passo; `AndroidBridge.setFrameRate` pede a taxa da tela | 4 |
| 0016 | Idioma: recarregar as traduções depois de ler o `config.dcnf` (os menus da tela título ficavam no idioma padrão da JVM, inglês no Android) | 4 |
| 0017 | Mapa-múndi traduzível: `WmapText` (chaves `lod.wmap.*` pelo texto em inglês, com o original como reserva) nos nomes dos lugares, "Entrar / Não entrar", serviços, regiões dos postos de barreira, rótulos e pergunta do Coolon; nomes em pt_BR conforme os diálogos do Projeto Dragoon | 4 |
| 0018 | Android: `Version.isRelease()` verdadeiro no Android (sem avisos "Leaked texture" na tela, FPS no título nem teclas de depuração em build local; os avisos seguem no log) | 4 |
| 0019 | Saves: `SaveText` traduz na tela (chaves `lod.names.*`) locais, capítulos e "New Campaign" no cartão do save, nas listas e no menu principal; saves e pastas seguem com o nome em inglês; título "Load Game" pelo I18n | 4 |
| 0020 | Mapa-múndi: faixa do continente por `LocalizedGfx` (`gfx/wmap/continent_N.<idioma>.png`) num quad próprio, acima da textura do pacote HD; imagens pt_BR geradas por `scripts/gerar-nomes-continente.py` (Noto Serif, OFL) | 4 |
| 0021 | Créditos do Projeto Dragoon nos nomes de lugares: ajuda da opção Idioma e comentário no `lod.pt_BR.lang` | 4 |
| 0022 | Dublagem dos golpes: `SharedDiscFiles` pega do disco mais antigo, entrada por entrada, os bancos de som do `SECT/DRGN0.BIN` (gritos de ataque, ataque Dragoon e transformação; a tradução os reempacotou, maiores) e as imagens de mesmo tamanho; os scripts seguem do disco 4 por causa dos patches de lógica; `Unpacker.VERSION` 6 refaz a extração | 4 |
| 0023 | Nomes dos inimigos traduzíveis: `MonsterText` (chaves `lod.monsters.*` pelo nome em inglês, com o original como reserva) no quadro dos turnos e na seta de alvo; 224 nomes em pt_BR, com os termos dos diálogos do Projeto Dragoon quando existem | 4 |
| 0024 | Adicionais na batalha: os 35 nomes oficiais do Projeto Dragoon (iguais aos da dublagem); `AdditionLetters` monta as letras acentuadas com a fonte do próprio disco nas células livres da textura da batalha (vale também para o pacote HD); na lista da batalha, nome que não cabe encolhe | 4 |
| 0025 | Alvos ("Todos os inimigos") e estados ("Veneno") traduzíveis na batalha e no cartão do personagem: chaves `lod.battle.target.*`, `lod.status.*.battle` e `lod.status.*.menu` | 4 |
| 0026 | Nomes em pt_BR iguais aos da lista dos menus do Projeto Dragoon (equipamentos, itens, bens, lugares, capítulos, "Shena"); faixas do mapa-múndi para Mir Sezô e Finiterra | 4 |
| 0027 | Quadros por segundo, fase 2 (batalha): os quadros extras mostram câmera, modelos 3D, fundo, partículas, faíscas e sprites entre os dois últimos passos; `FrameInterpolator`/`BatchInterpolation`/`PoseInterpolation` no renderer, sem tocar na lógica nem nos campos do `QueuedModel` (os mods HD os copiam); corte de cena não desliza; `-Dsc.interpolate=false` desliga. Corrige a ajuda da opção (mapa a 60 passos/s) | 4 |
| 0028 | Cartão do save: retratos do atlas do jogo (o `HDMenus` os troca por HD), com a cópia gravada no save de reserva; atlas montado também na lista de saves da tela título | 4 |

Diretório base configurável (`-Dsc.gameDir`): provavelmente desnecessário, porque o app faz `chdir` para a pasta do jogo antes de criar a JVM e o jogo usa caminhos relativos.
