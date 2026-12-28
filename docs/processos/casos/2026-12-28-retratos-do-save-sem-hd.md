# Retratos do cartão de save sem HD no Android

Data: 2026-12-28
Fase: 4
Aparelho / Android / GPU / driver: AYN Odin 2 Portal (0.9.7, pacote HD); investigado e reproduzido no PC

## Sintoma
Na tela Load Game, os retratos dos personagens aparecem na resolução original. Nos outros menus aparecem em HD.

## Como reproduzir
No PC, com o pacote HD: tirar `MenuDetails-v01.jar` de `mods/` e abrir Load Game pela tela título. Só desmarcar o mod na campanha não reproduz: ele já foi carregado no título e continua ativo.

## Investigação
1. O retrato vem do pacote HD? Não: `SeveredSaveCard` desenha uma imagem gravada dentro do save (48x48 por personagem, feita com o retrato do disco)
2. Quem a troca por HD no PC? O `MenuDetails`: compara o hash do retrato gravado com uma lista e usa a arte do `HDMenus`. Os 9 retratos de um save nosso batem com a lista
3. Por que não troca no Android? O mesmo mod desenha o fogo da tela inicial com `org.lwjgl.opengl` (OpenGL de PC). O app separa esses mods em `mods-incompativeis/` na importação, então ele não é carregado
4. Dá para deixar o mod passar? Não: as chamadas de OpenGL dele não têm proteção, e uma falha desliga o mod inteiro
5. Por que o menu principal fica em HD? Ele usa o ícone do atlas do jogo, que o `HDMenus` (compatível) troca

## Causa
O único mod que punha retratos HD no cartão de save não roda no Android por causa de outra função dele.

## Correção
Patch 0028: o cartão usa o retrato do atlas do jogo, como os outros menus. A imagem do save fica de reserva para personagens que não existem mais. Na tela título o atlas só existia depois de carregar um save, então `CampaignSelectionScreen` passa a montá-lo ao abrir a lista (0,02 a 0,14 s no PC).

## Prevenção
- Os outros 6 mods separados (ArenaHD, Cinema, EndinessScenery, FieldFlow, LavaFX, WaterFX) também podem ter funções que não dependem do OpenGL. Quando algo do pacote HD faltar só no Android, olhar primeiro essa lista
- Para imitar o Android no PC, tirar o jar da pasta `mods/`, não só desmarcar o mod
