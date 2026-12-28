# Registro de decisões

Formato: data, decisão, motivo, status. Não apagar entradas antigas: marcar como substituída.

## 2026-11-24: Port de plataforma, não recompilação
- Decisão: tratar como port de engine Java, sem etapa de recompilação
- Motivo: o Severed Chains já é código-fonte Java (AGPL-3.0)
- Status: aceita

## 2026-11-24: Upstream como submódulo + patches
- Decisão: `upstream/` é submódulo intocado, e as alterações ficam em `patches/` (aplicadas no build)
- Motivo: facilita rebase quando o upstream avança (o projeto é muito ativo)
- Status: aceita

## 2026-11-24: Renderer = GlesApi do upstream
- Decisão: usar o backend OpenGL ES 3.2 que já existe no upstream, sem tradutor de GL
- Motivo: `SdlWindow` já tem fallback GLES 3.2, com shaders convertidos via shaderc/spvc
- Status: aceita (validar no Spike 0)

## 2026-11-24: Runtime = JVM HotSpot embarcada
- Decisão: embarcar OpenJDK 25 aarch64 no APK, no estilo PojavLauncher
- Motivo: mantém Java 25 e o mod-loader, e mexe pouco no upstream
- Status: provisória (confirmar no Spike 1)

## 2026-11-24: Seleção de renderer por config (patch 0001)
- Decisão: `RendererMode` (`auto | gl | gles`), lido de `-Dsc.renderer` e, se ausente, de `renderer=` no `config.conf` (padrão `auto`, igual ao upstream). No modo `gles`, as funções GLES vêm de `SDL_GL_GetProcAddress` (`Configuration.OPENGLES_EXPLICIT_INIT`), não do `libGLESv2` que o LWJGL carrega por padrão
- Motivo: no Android o app vai iniciar a JVM e passar `-Dsc.renderer=gles` sem depender de arquivo; no PC dá para testar pelo `config.conf`. O carregamento via SDL funciona com WGL, GLX, EGL, ANGLE e Android; o padrão do LWJGL falha onde não existe `libGLESv2` (desktop sem ANGLE)
- Status: aceita (implementada; validação em PC pendente de provedor ES, ver docs/processos/casos/2026-11-24-gles-indisponivel-no-pc-amd.md)

## 2026-11-24: Patches com CRLF preservado
- Decisão: aplicar com `git am --keep-cr`, marcar `*.patch -text` no `.gitattributes` e manter o submódulo com `core.autocrlf=false`
- Motivo: parte dos arquivos do upstream é CRLF dentro do repositório (ex.: `Config.java`, tocado pelo patch 0001); sem `--keep-cr` o `git am` remove os CR e o patch não aplica. E o checkout precisa ser idêntico ao repositório (o `autocrlf=true` do Git for Windows quebrava os patches de script do jogo)
- Status: aceita

## 2026-11-24: Validação do GLES no aparelho, não no PC
- Decisão: não buscar um provedor de OpenGL ES no PC (driver AMD, WSL2+Mesa, ANGLE). O caminho `renderer=gles` é validado primeiro no Spike 0 (Termux/proot, driver GLES do aparelho) e depois no APK (Fase 3). A Fase 0 fecha com o baseline em GL 3.3 no PC e o patch 0001 pronto
- Motivo: o PC do mantenedor (Ryzen 7 5700U, Vega integrada, driver 2023) não expõe ES e não há ANGLE. O aparelho é o ambiente que importa (EGL + GLES, o mesmo caminho do SDL no Android). Projeto pessoal, sem pressa: evitar mexer em driver e infraestrutura só para um teste intermediário
- Status: aceita. Substitui o item "Rodar no PC forçando GLES" da Fase 0

## 2026-11-25: Pular o Spike 0 (Termux/proot) e ir direto ao APK
- Decisão: a Fase 1 (Termux + proot) é cancelada. O caminho segue direto para um APK independente (Fases 2 e 3), em marcos que geram APKs instaláveis (M1 JVM viva, M2 Tela, M3 Jogo, M4 Completo, M5 Launcher)
- Motivo: o Termux mede outra pilha (proot, X11, Zink) e exige instalar componentes no aparelho. O Michel quer um APK que não dependa de nada externo, mesmo que demore mais
- Status: aceita. Substitui a Fase 1 do roadmap

## 2026-11-25: Janela e entrada no Android = shim próprio (sem SDL3)
- Decisão: classes novas `AndroidPlatformManager`, `AndroidWindow` e `AndroidInput` (no fork, via patch) implementam `PlatformManager`/`Window` sobre EGL + Surface do app e eventos de entrada do Android repassados por JNI. Um patch pequeno troca a criação fixa `new SdlPlatformManager()` (GameEngine.java:105) por uma escolha por propriedade
- Motivo: o SDL3 está contido em 4 arquivos de `legend/core/platform/` e o jogo só depende das classes abstratas. Os launchers de Minecraft (mesma pilha: Java 25 + LWJGL 3.4.3 + SDL3) usam SDL modificado + bibliotecas próprias do launcher (`libpojavexec`): não há solução pronta, e manter um SDL modificado custa mais que o shim. Ciclo de vida do Android fica sob nosso controle
- Status: aceita (resolve o item "Janela/entrada" em aberto). Substitui a opção A de 03-arquitetura

## 2026-11-25: Java 25 Android pronto nos primeiros marcos, build próprio antes de distribuir
- Decisão: usar o build comunitário `kelvinalumotos/android-openjdk-build-multiarch` release `jre-25.0.5-2` (JRE-25.zip, SHA-256 `2d2ed1cb285ea31fc7cccd20956e68e304ff95fc945b4f877e4f9ccae1e4f884`, CI run 41728698226, commit `de2b663`; fork do QuestCraftPlusPlus). Inspecionado: JDK 25.0.5, AArch64, ligado à bionic (libc.so/libdl.so/libm.so), GNU_HASH presente, LOAD alinhado em 16 KB. Antes de qualquer distribuição, trocar por build nosso no CI (receitas do Amethyst/PojavLauncherTeam)
- Motivo: compilar o OpenJDK exige host Linux (WSL2 ou GitHub Actions); o build pronto destrava M1–M3. Roda dentro da sandbox do app, que não pede acesso ao armazenamento compartilhado (os ISOs entram pelo seletor do Android)
- Status: aceita (provisória até a Fase 6). Reconfirmada em 2026-11-26 pelo Michel: compilar os nossos antes da versão pública, mesmo que demore. Usar os de terceiros com crédito seria permitido (LWJGL: BSD, com o texto da licença; JRE: GPLv2 + Classpath Exception, com o código-fonte exato disponível), mas foi descartado por confiança, continuidade e páginas de 16 KB (medido: `liblwjgl_opengles.so` e `liblwjgl_stb.so` do Open-Launcher-Collective alinhados em 4 KB, `liblwjgl.so` misto; não carregam em aparelhos com páginas de 16 KB)

## 2026-11-25: Ferramentas Android no PC
- Decisão: Android Studio (winget) + SDK em `%LOCALAPPDATA%\Android\Sdk`: Platform android-36, Build-Tools 36.1.0, NDK r30 (30.0.16248370), CMake 3.31.6 (a série 4.x quebra bibliotecas que declaram CMake < 3.5). AGP 9.5.2 + Gradle 9.9.2. Instalação dos pacotes pelo novo Android CLI (`android sdk install`), que substituiu o `sdkmanager`
- Motivo: versões estáveis mais recentes em 2026-11-25; o NDK funciona em host Windows para as bibliotecas C/C++ (LWJGL, OpenAL, opus, assimp, shaderc...)
- Status: aceita

## 2026-11-25: Natives LWJGL Android prontos nos primeiros marcos
- Decisão: `Open-Launcher-Collective/LWJGL3-Android-Builder` release `android-lwjgl-3.4.3` (lwjgl-3.4.3.zip, SHA-256 `dcc658ded7eee2f332ff77afeafb48194fb22b3910180a5e550df8fa3c83a6dd`), compilado no GitHub Actions a partir da tag oficial 3.4.3 com NDK 27.2 e a config Android do próprio LWJGL (ressalva: `libffi.a` pré-compilado do repositório deles). Usados: `liblwjgl.so` e `liblwjgl_opengles.so` (dependem de `libc++_shared.so`, levado do NDK r30). Parte Java do LWJGL vem do Maven (3.4.3, igual ao upstream). Mesma política do JRE: trocar por build nosso antes de distribuir
- Motivo: o LWJGL não publica natives Android; os módulos com cola JNI própria (core, opengles, stb) precisam ser compilados para Android, e este é o único build comunitário encontrado com `opengles`. Os natives estão alinhados em 4 KB: servem no Odin (páginas de 4 KB), mas aparelhos com páginas de 16 KB vão exigir build próprio
- Status: aceita (provisória até a Fase 6). Reconfirmada em 2026-11-26 pelo Michel: compilar os nossos antes da versão pública, mesmo que demore. Usar os de terceiros com crédito seria permitido (LWJGL: BSD, com o texto da licença; JRE: GPLv2 + Classpath Exception, com o código-fonte exato disponível), mas foi descartado por confiança, continuidade e páginas de 16 KB (medido: `liblwjgl_opengles.so` e `liblwjgl_stb.so` do Open-Launcher-Collective alinhados em 4 KB, `liblwjgl.so` misto; não carregam em aparelhos com páginas de 16 KB)

## 2026-11-25: Ponte ART <-> HotSpot numa única biblioteca
- Decisão: `libscjvm.so` é carregada pelo ART (`System.loadLibrary`) e pela HotSpot (`System.load` do mesmo caminho em `nativeLibraryDir`); o linker devolve a mesma cópia, então Surface, contexto EGL e fila de eventos são memória compartilhada. O EGL (display, config ES3, contexto 3.2, superfície) é feito em C na thread de render da HotSpot; as chamadas GL vêm do LWJGL (`org.lwjgl.opengles.libname=libGLESv2.so`, `org.lwjgl.egl.libname=libEGL.so`). Em `surfaceDestroyed`, o lado ART espera (até 2 s) a HotSpot destruir a EGLSurface; o contexto sobrevive à pausa
- Motivo: base do `AndroidWindow` do shim (M3) sem SDL e sem um segundo canal de IPC
- Status: aceita (validar no M2)

## 2026-11-25: Natives de terceiros compilados por nós, nos commits do LWJGL
- Decisão: OpenAL Soft, opus (+opusfile+ogg), SPIRV-Cross e shaderc são compilados neste repositório (`natives/build-android.sh`, NDK r30 no Windows) a partir dos mesmos commits dos natives oficiais do LWJGL 3.4.3 (lidos dos arquivos `*.so.git` nos jars `natives-linux-arm64`). OpenAL com backend OpenSL. opus sem DRED/OSCE. Páginas de 16 KB
- Motivo: são bibliotecas C/C++ comuns que o NDK compila em host Windows; evita depender de mais binários comunitários e garante que o binding Java bate com a biblioteca. assimp, mimalloc, JNA, OpenGL desktop e SDL3 não são necessários no Android (ver natives/README.md)
- Status: aceita

## 2026-11-25: Discos copiados pelo seletor do Android
- Decisão: os 4 `.bin` entram pelo seletor do Android (SAF, `ACTION_OPEN_DOCUMENT` com seleção múltipla, sem permissão de armazenamento). O app lê o PVD de cada arquivo como o `Unpacker` (setor 16 cru, "PLAYSTATION", ID SCUS94491/94584/94585/94586) e copia só os discos válidos para `filesDir/jogo/isos/discoN.bin` (via `.parte` + rename). Os originais só são lidos
- Motivo: o `Unpacker` exige os 4 discos em toda abertura (não só na extração), então o jogo precisa de acesso permanente a eles. Alternativas descartadas: "acesso a todos os arquivos" (permissão ampla de leitura e escrita em todo o armazenamento do aparelho pessoal do Michel) e leitura pelo descritor do SAF sem cópia (a HotSpot reabriria `/proc/self/fd/N`, que o FUSE do Android pode negar). Custo: ~2,7 GB extras enquanto as cópias existirem. Escolha do Michel
- Futuro: patch para dispensar os discos depois de uma extração completa (`files/version` igual ao `Unpacker.VERSION`), e então apagar as cópias
- Status: aceita

## 2026-11-26: Contexto EGL de debug e diagnóstico GLES ligado no M3
- Decisão: o `ponte.c` cria o contexto GLES 3.2 com `EGL_CONTEXT_OPENGL_DEBUG` (EGL 1.5), com volta ao contexto comum se o driver recusar. O app passa `-Dsc.gles.diag=true` (patch 0005) enquanto os bugs visuais do M3 estiverem abertos
- Motivo: o upstream sempre pede contexto de debug no PC (`SDL_GL_CONTEXT_DEBUG_FLAG`) e o GlesApi só registra erros do driver nesse caso; no Android os erros de renderização não apareciam no log. Custo: alguma validação extra no driver
- Futuro: desligar os dois por padrão quando os bugs visuais fecharem, deixando a sonda da VRAM como teste do botão "Diagnóstico"
- Status: substituída em 2026-11-26 (0.5.4-m3c): contexto de debug e diagnóstico passam a ser uma chave na tela Diagnóstico ("Diagnóstico GLES"), desligada por padrão. O Jvm.kt lê a chave, passa `-Dsc.gles.diag=true` e define `SC_GL_DEBUG=1` para o ponte.c. Motivo: com o diagnóstico ligado, as mensagens graves do driver viram notificação no topo da tela do jogo

## 2026-11-26: Port sem o selo anti-slop do upstream
- Decisão: o patch 0007 tira da tela de abertura o selo `gfx/textures/noslop.png` ("SLOP" riscado) e a legenda `unpacker.made_by_humans` ("Made by Monoxide and other humans"), e apaga o PNG
- Motivo: este port é feito com ajuda de IA; manter o selo seria incoerente (pedido do Michel). Os créditos do Severed Chains continuam em credits.txt, README e LICENSE (AGPL-3.0)
- Status: aceita

## 2026-11-26: Idioma das telas do app
- Decisão: textos do app em recursos Android: `values` (inglês, padrão para qualquer outro idioma), `values-pt` (português do Brasil, vale para qualquer português) e `values-es`. Segue o idioma do Android; a pessoa pode fixar um dos três pelo botão "Idioma" do launcher. Android 13+: idioma por app do sistema (`LocaleManager`, `res/xml/locales_config.xml`, aparece em Configurações > Idiomas do app); Android 9 a 12: preferência do app aplicada no `attachBaseContext`. As telas do processo `:jvm` declaram `configChanges=locale` para a troca de idioma não recriar o jogo
- Fora do escopo: o log continua em português (é para análise), e o jogo usa os próprios idiomas (o Severed Chains traz inglês e polonês)
- Status: aceita

## 2026-11-26: Atualizações pelo launcher (Releases do GitHub)
- Decisão: o launcher mostra versão instalada, canal (Estável/Teste) e consulta os Releases do repositório público do port (`api.github.com`, User-Agent genérico, no máximo a cada 6 h ao abrir, ou pelo botão Verificar). O APK é baixado direto numa sessão do `PackageInstaller`, conferido pelo SHA-256 que o GitHub publica (`digest`) e instalado com a confirmação do Android. Canal Teste = releases marcados como *pre-release*. Processo em `docs/processos/publicar-versao.md`
- Consequência: o app deixa de ser "sem permissões": `INTERNET` e `REQUEST_INSTALL_PACKAGES` (a pessoa ainda precisa permitir "instalar apps desconhecidos" para o app). O armazenamento compartilhado continua sem acesso. Todas as versões precisam da mesma chave de assinatura (`docs/processos/assinatura.md`)
- Motivo: pedido do Michel para a versão pública (atualizar sem sair do app)
- Status: aceita (não testada de ponta a ponta: depende do repositório público e do primeiro release)

## 2026-11-26: Identidade do port e créditos
- Decisão: patch 0009 mostra "3.0.0 - Android X" no jogo (o `Version.VERSION` interno continua 3.0.0 para os mods), e crash e "About" mandam problemas para o rastreador do port. O launcher ganhou a tela Créditos (port, Severed Chains, aviso da Sony, OpenJDK, LWJGL, OpenAL Soft, Xiph, shaderc/glslang/SPIRV, FFmpeg/JavaCPP, libc++), com os textos das licenças em `assets/licencas` e links para o código-fonte. A apresentação diz que o port é feito com ajuda de IA
- Motivo: AGPL 5(a) (aviso de versão modificada) e 13 (código para quem usa), obrigações das licenças dos componentes, e não sobrecarregar a equipe do Severed Chains com problemas do Android
- Pendente: lista completa das bibliotecas Java do jogo com licenças (gerar dos POMs do Maven)
- Status: aceita

## 2026-11-26: Logo do Severed Chains no launcher
- Decisão: manter o logo do Severed Chains (`gfx/ui/logo.png`, com o letreiro "The Legend of Dragoon") no launcher. Substitui a regra antiga do README ("não usar nome, logo nem arte da Sony no app")
- Motivo: é a arte do próprio Severed Chains, que a mostra no repositório e na tela título do jogo; o port corre o mesmo risco que o projeto original. Escolha do Michel
- Status: aceita

## 2026-11-26: Build próprio das dependências no GitHub Actions
- Decisão: workflows `.github/workflows/dep-jre.yml` e `dep-lwjgl.yml`, disparados à mão, publicam releases `deps-jre-*` e `deps-lwjgl-*` (pré-lançamento, fora do "latest"; o atualizador do app só considera tags `vX.Y.Z`). O build do APK passa a baixar desses releases, com SHA-256 fixo
- JRE 25: os mesmos scripts que geraram o JRE comunitário (kelvinalumotos/android-openjdk-build-multiarch @ `de2b663`, OpenJDK `jdk-25.0.5-ga`, NDK r28), rodando no nosso CI. O `termux-elf-cleaner`, que os scripts baixariam sem versão, é fixado em `f9273bc`. Os scripts não declaram licença; como fazem parte do código-fonte correspondente de um binário GPL, o release leva um snapshot deles junto com o OpenJDK modificado, FreeType e CUPS (`fontes-jre-25.tar`)
- LWJGL 3.4.3: código oficial + configuração Android do LWJGL3-Android-Builder (Open-Launcher-Collective @ `0770b1d`; o LWJGL não traz configuração para Android) + libffi 3.8.0 (pacote oficial, SHA-256 fixo) compilado no próprio workflow (no lugar do `libffi.a` pré-compilado deles) + NDK r30 (alinhamento de 16 KB, conferido no workflow)
- Motivo: decisão de 2026-11-25 reconfirmada pelo Michel (confiança, continuidade, 16 KB)
- Resultado (2026-11-26): releases `deps-lwjgl-3.4.3-1` (zip 1,3 MB; todas as bibliotecas com LOAD em 0x4000) e `deps-jre-25.0.5-1` (JRE 48,8 MB, código-fonte 147 MB; JAVA_VERSION 25.0.5, GNU_HASH presente, nada em 4 KB). Build do JRE: ~25 min no runner. O APK 0.6.1 já usa os dois
- Status: aceita, em uso desde 0.6.1

## 2026-11-26: APK de release gerado no PC
- Decisão: o APK de release é gerado e publicado deste PC (`scripts/publicar-versao.sh`), não pelo GitHub Actions. A chave de assinatura não vai para os secrets do GitHub
- Motivo: a chave nunca sai da máquina do Michel; o custo é um passo manual por versão. Escolha do Michel
- Status: aceita

## 2026-12-21: Tradução PT-BR dos discos, idioma pt_BR e mods no Android
- Decisão (tradução): o motor reconhece os discos da tradução PT-BR do Projeto Dragoon pelo texto dos scripts (PtBrDiscText) e só então usa a tabela de acentos dela; os scripts traduzidos levam junto o resto do MRG (PtBrScriptMemory, os tradutores realocaram textos e caixas para lá); as faixas de voz XA LODXA00-02 vêm do primeiro disco que as tiver (SharedDiscFiles, para a dublagem). Os bancos de som do SECT/DRGN0.BIN (gritos de golpes) também, entrada por entrada (2026-12-22); o resto do DRGN0 e o DRGN1 ficam do disco 4, porque os scripts traduzidos não aceitam os patches de lógica do Severed Chains. O port não traz a tradução: o jogador aplica os patches do Projeto Dragoon
- Decisão (idioma): arquivos `lang/*.pt_BR.lang` (menus, itens, magias, nomes dos mods do pacote HD) e imagem `gfx/ui/title_menu.pt_BR.png` escolhida por LocalizedGfx
- Decisão (mods): no Android, o launcher só importa e remove mods (um .jar ou um .zip de pacote, lido em sequência do seletor). Ligar e desligar fica no jogo, na tela Mods da campanha, agora agrupada por categoria (catálogo `lod_core/mod_categories.txt` no jar + `mods/categories.txt` opcional). Mods com referência a `org/lwjgl/opengl/` vão para `mods-incompativeis/` na importação, porque o OpenGL de PC não existe no contexto GLES e travaria o jogo
- Motivo: pedidos do Michel (tradução + pacote HD no Odin); escolher mods por campanha já é o modelo do Severed Chains e funciona com o controle
- Pendente: autorização/créditos do Projeto Dragoon antes de publicar; teste no Odin (memória com -Xmx2048m e texturas 4K)
- Status: aceita, em teste

## 2026-12-22: 60/120 FPS próprio, em fases (fase 1: quadros extras sem interpolação)
- Decisão: separar o desenho da lógica dentro do RenderEngine, no nosso upstream (edcf232), sem adotar o fork Limitless-Dragoon (1 dia de vida, +12 mil linhas, base 37 commits à frente). A lógica continua no ritmo original (passos por segundo = 60 / vsyncMode); a opção "Quadros por segundo" (Original/60/120) desenha quadros extras entre os passos. Fase 1: os quadros extras redesenham o último passo (os lotes ficam guardados até o próximo passo, como no modo pausa do upstream). Fases seguintes: interpolar câmera e modelos 3D, depois efeitos e cortes de cena
- Ritmo pelo relógio (FramePacer), não por contagem de quadros: com a tela abaixo do pedido o jogo não entra em câmera lenta. Entrada de um quadro extra fica para o próximo passo. Desligado com turbo (>1x) e em callbacks que não são o loop do jogo (FMV, Dabas). No Android, ANativeWindow_setFrameRate pede a taxa da tela
- Motivo: pedido do Michel; o código do Limitless (AGPL) pode servir de referência, com crédito se algum trecho for aproveitado
- Quadros extras rodam pre() (viewport e projeção de renderização) como os quadros de passo; só a lógica, o reset dos lotes e o movimento ficam restritos aos passos (sem isso a imagem tremia no Odin, 0.9.1)
- Status: fase 1 implementada (patch 0015), testada no PC (título: 120 quadros/s e 30 passos/s estáveis); tremor da 0.9.1 corrigido na 0.9.2; falta confirmar no Odin

## 2026-12-28: fase 2 do 60/120 FPS, interpolação dentro do renderer, começando pela batalha
- Decisão: a cada passo, o renderer guarda a pose de cada modelo da fila e da câmera; em cada quadro extra desenha um ponto entre os dois últimos passos e devolve a câmera ao lugar. A lógica não sabe disso. O último quadro antes de um passo mostra o estado exato
- Por que não interpolar nos objetos do jogo: seriam centenas de pontos do upstream alterados. No renderer são 3 classes novas e poucas linhas no resto
- Os dados ficam fora do QueuedModel: os mods do pacote HD copiam os campos dele por reflexão e trocam entradas da fila
- Identidade de cada modelo: malha + dono (`ScriptState.render`). Elementos 2D presos à cena e malhas refeitas a cada passo são nomeados um a um (`beginInterpolatedElement`). O que não é reconhecido fica como estava
- Corte de cena: câmera posta por script que gira mais de 15° ou anda mais de 1200 unidades num passo (cortes reais medidos: 52° ou mais; movimentos: até 8° e 836 unidades)
- Custo aceito: a imagem da batalha aparece até um passo (50 ms) depois, porque o passo seguinte ainda não existe. Menus, textos e a mira dos Adicionais não atrasam. A opção Original não muda nada
- Fica para a fase 3: rastro da arma, eletricidade, explosão do Adicional e outros efeitos que refazem a malha na tela; submaps, mapa-múndi e menus. Fase 4: custo no Odin
- Status: implementado (patch 0027), testado no PC; falta o Odin

## 2026-12-22: textos fixos do executável traduzidos na tela, pela chave do texto em inglês
- Decisão: nomes do mapa-múndi (WmapText, lod.wmap.*) e de saves (SaveText, lod.names.*) são traduzidos só na hora de desenhar, com a chave tirada do próprio texto em inglês; sem tradução, fica o original. O que é gravado (saves, nomes de arquivo, pastas) e as comparações do jogo continuam em inglês
- Motivo: saves antigos e troca de idioma funcionam sem migrar nada; mudança pequena nos arquivos do upstream
- Nomes: os que aparecem nos diálogos da tradução do Projeto Dragoon seguem o texto deles (lidos dos DRGN21/22 extraídos, sem distribuir nada); os outros, tradução nossa
- Atualização (2026-12-28, pedido do Michel): vale a lista oficial dos menus do disco 1 traduzido (S_ITEM.OV_) para equipamentos, itens, bens, estados, lugares e capítulos, e a do BTTL.OV_ para os Adicionais; os diálogos vêm em seguida, e só o que não está em nenhum dos dois é tradução nossa (magias, inimigos, nomes compridos do mapa-múndi). Os textos ficam em `lang/*.pt_BR.lang`; nenhum dado do disco é distribuído. Patches 0023 a 0026
- Faixa do continente: imagem própria por idioma (LocalizedGfx) desenhada num quad com outro nome, para não ser coberta pelo WarpFX do pacote HD; arte nossa com fonte OFL (Noto Serif), gerada por script
- Status: implementado (patches 0017, 0019, 0020); falta conferir no Odin

## Em aberto
- Shaders: conversão em runtime ou pré-conversão no build
