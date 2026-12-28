# Nomes dos golpes sem acento e diferentes da dublagem; inimigos em inglês

Data: 2026-12-28
Fase: 4 (tradução)
Aparelho / Android / GPU / driver: AYN Odin 2 Portal (0.9.5, discos 1 e 2 traduzidos, pacote HD); investigado no PC

## Sintoma
Relato do Michel na 0.9.5:
1. O quadro "Turnos" mostra os inimigos em inglês
2. O Dart fala "Dois Talhos" e na tela aparece "Corte Duplo"
3. Nomes dos Adicionais com buraco no lugar do acento: "Arpão", do Lavitz, aparece "Arp o"

## Como reproduzir
Idioma pt_BR, discos traduzidos, qualquer batalha: acertar um Adicional e olhar o quadro dos turnos.

## Investigação
1. De onde vem "Corte Duplo"? De `lang/lod.pt_BR.lang`, traduzido por nós em 2026-12-21. A tabela oficial do Projeto Dragoon está em `BTTL.OV_`/`S_ITEM.OV_` do disco 1 traduzido e traz "Dois Talhos". Os outros nomes também não batiam
2. A tradução tem nomes de inimigos? Não: `S_BTLD.OV_` traduzido é idêntico ao inglês. O Severed Chains usa uma lista fixa em inglês no Java (`Battle.java`)
3. O acento some por codificação do `.lang`? Não: a mesma string sai certa nos menus. O nome do golpe na batalha é desenhado por outra fonte, a textura da batalha (4113 do DRGN0), pela `asciiTable_800fa788`, que só tem ASCII. Letra fora da tabela virava espaço
4. O pacote HD (AdditionFX) redesenha essas letras, mas parte da mesma célula e da mesma tabela, então herdava o buraco

## Causa
1. Nomes de inimigos fixos no código, sem passar pelo I18n
2. Nomes dos Adicionais traduzidos por nós sem consultar a tabela oficial do disco
3. A fonte de batalha original não tem letras acentuadas

## Correção
- Patch 0023: `MonsterText` (chaves `lod.monsters.*`, com o inglês como reserva) e os 224 nomes em pt_BR. Termos dos diálogos do Projeto Dragoon quando existem; o resto traduzido por nós
- Patch 0024: os 35 Adicionais com os nomes oficiais; `AdditionLetters` monta as letras acentuadas com a fonte do próprio disco e as põe nas células livres da textura; na lista da batalha, nome que não cabe encolhe

## Prevenção
- Testes `MonsterTextTest` e `AdditionLettersTest`: o segundo falha se algum Adicional em pt_BR usar letra que a fonte de batalha não desenha
- Antes de traduzir um nome por conta própria, procurar o oficial nos arquivos do disco traduzido (os `.OV_` do `OVL/`), não só nos diálogos
