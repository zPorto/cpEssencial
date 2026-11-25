# cpEssencial 1.0-SNAPSHOT-b4

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Módulos | 0 novos · **3 atualizados** (Mensagens de Eventos, ex-"Entrada e Saída"; Warps; Inventário) · **1 incorporado** (Reparar agora faz parte do Inventário) | **17** (b3: 18) |
> | Comandos | **1 novo** (`/portal`, que substitui `/portalwarp` e `/delportal`) · **1 renomeado** (`/entradasaida` → `/msgeventos`) | **83** (b3: 84) |
> | Permissões | 0 novas · **4 renomeadas** (`cpessencial.entrada-saida.*` → `cpessencial.eventos.*`; `cpessencial.reparar.*` → `cpessencial.inventario.reparar*`) | **101** ¹ |
> | Pacotes de permissões | `/voltar` e voltar após a morte saíram dos pacotes **jogador** e **vip** e foram para o **moderador** | **4** |
> | Opções de configuração | **+9** (`mortes` no `eventos.yml`) | — |
> | Mensagens de morte | **+22 causas** e **4 mobs** com mensagem própria, mais sequência de abates e local da morte | **26** |
> | Idiomas | — | **2** (pt_BR e en_US) |
>
> ¹ Permissões individuais, sem contar os curingas `.*`; é o número que a documentação mostra. Os release notes anteriores informavam 79 por um erro de contagem: o total real já era 101.

Mudanças desde o **1.0-SNAPSHOT-b3**.

## Reparar agora faz parte do Inventário

O `/reparar` mexe nos itens do inventário, então saiu do módulo próprio e foi para o módulo **Inventário**. O comando não mudou.

| | Antes (b3) | Agora (b4) |
|---|---|---|
| Módulo | Reparar | **Inventário** (aparece em `/inventario ?`) |
| Arquivo | `modulos/reparar.yml` | `modulos/inventario.yml` |
| Itens que não podem ser reparados | `itens-bloqueados` | `reparar.itens-bloqueados` |
| Tempos de recarga | `cooldowns.mao` / `cooldowns.todos` | `cooldowns.reparar-mao` / `cooldowns.reparar-todos` |
| Permissão: `/reparar` | `cpessencial.reparar.mao` | `cpessencial.inventario.reparar` |
| Permissão: `/reparar todos` | `cpessencial.reparar.todos` | `cpessencial.inventario.reparar.todos` |
| Ligar/desligar | `modulos.reparar` no `config.yml` | `comandos.reparar` no `inventario.yml` (lista vazia `[]` desliga) |

## Módulo renomeado: Entrada e Saída → Mensagens de Eventos

O módulo cuida de várias mensagens de eventos do servidor (entrada, saída, primeira entrada, boas-vindas e, agora, mortes). Por isso o nome, o comando e as permissões foram trocados.

O comando é `/msgeventos`, e não `/eventos`, para não brigar com plugins de criação e gerenciamento de eventos.

| | Antes (b3) | Agora (b4) |
|---|---|---|
| Nome do módulo | Entrada e Saída | **Mensagens de Eventos** |
| Arquivo | `modulos/entrada-saida.yml` | `modulos/eventos.yml` |
| Comando | `/entradasaida` (joinmsg) | **`/msgeventos`** (eventmsg) |
| Ajuda do módulo | `/entrada-saida ?` | `/msgeventos ?` |
| Permissão para editar | `cpessencial.entrada-saida.editar` | `cpessencial.eventos.editar` |
| Entrar, sair e morrer sem anunciar | `cpessencial.entrada-saida.silencioso` | `cpessencial.eventos.silencioso` |
| Formatos por grupo (padrão) | `cpessencial.entrada-saida.grupo.<grupo>` | `cpessencial.eventos.grupo.<grupo>` |
| Ligar/desligar no `config.yml` | `modulos.entrada-saida` | `modulos.eventos` |

## Novo: mensagens de morte (módulo Mensagens de Eventos)

As mensagens de morte do Minecraft são substituídas pelas do plugin.

- **Uma mensagem por causa de morte.** São 22 causas:
  - Morto por jogador (com ou sem item na mão) e por mob.
  - Queda, esmagamento, lava, fogo, magma, afogamento, explosão, void e borda do mundo.
  - Fome, sufocamento, raio, magia, wither, espinhos, congelamento e elytra.
  - `/kill` e uma mensagem genérica para o resto.
- **Variações:** cada causa aceita várias linhas, e uma é sorteada a cada morte.
- **Mensagem própria por mob** em `mortes.mensagens.mobs.<mob>`. Já vêm creeper, skeleton, warden e ender_dragon.
- **Variáveis:** `{jogador}`, `{assassino}`, `{mob}`, `{arma}`, `{mundo}`, `{x}`, `{y}`, `{z}` e `{sequencia}`.
  - `{arma}` mostra o item de quem matou, e passar o mouse mostra o item completo.
  - `{mob}` aparece no idioma do Minecraft de cada jogador.
  - `{jogador}` e `{assassino}` usam o apelido do `/nick`.
- **Quem vê** (`quem-ve`): todos, o mesmo mundo, quem está perto (`raio`), só os envolvidos ou ninguém.
- **Tela de morte:** a mesma mensagem aparece no "Você morreu!" de quem morreu.
- **Local da morte:** quem morreu recebe só para ele as coordenadas.
  - O botão **[voltar]** só aparece para quem tem permissão de usar o `/voltar` e de voltar após morrer. Por padrão, só moderadores.
- **Sequência de abates (PvP):**
  - Anuncia quando alguém chega a 3, 5, 10, 15, 20, 30 ou 50 abates seguidos, e quando alguém encerra a sequência de outro jogador.
  - Os números e o zerar ao sair do servidor são configuráveis.
  - Também há um som para quem matou.
- **No `/msgeventos`:**
  - `testar mortes`: mostra uma variação de cada causa, com você no lugar de quem morreu e de quem matou.
  - `ligar mortes` e `desligar mortes`: ligam e desligam as mensagens de morte.
- **Onde ficam:**
  - Opções em `modulos/eventos.yml > mortes`.
  - Textos em `idiomas/<idioma>.yml > opcoes.eventos.mortes`, ou escritos no próprio `eventos.yml` para valer no lugar do idioma.
  - Tudo também aparece no configurador e na documentação.
- Quem tem `cpessencial.eventos.silencioso` também morre sem anunciar.

## Portais: comando `/portal` e lista de portais (Warps)

- **Um comando só.** `/portalwarp` e `/delportal` viraram partes do `/portal` (apelido `/portais`):

| Antes (b3) | Agora (b4) | O que faz |
|---|---|---|
| `/portalwarp warp <warp> [nether\|agua] [jogador]` | `/portal criar warp <warp> [nether\|agua] [jogador]` | Item que cria um portal para uma warp |
| `/portalwarp comando <comando> ...` | `/portal criar comando <comando> ...` | Item que cria um portal que executa um comando de teleporte |
| — | **`/portal lista [warp\|comando] [página]`** | **Novo:** lista todos os portais |
| `/delportal [warp\|comando] [destino]` | `/portal remover [warp\|comando] [destino]` | Remove o portal à frente, ou todos de uma warp ou de um comando |
| — | **`/portal ir <portal>`** | **Novo:** vai até um portal da lista |

- **`/portal lista`:**
  - Separa os **portais de warps** dos **portais de comandos**, com a contagem de cada um.
  - Para cada portal, mostra o destino, o preenchimento (Nether ou água), o tamanho, o mundo, as coordenadas e um botão **[ir]**.
  - Só vira páginas se não couber no chat aberto.
- **`/portal ir`:** para na frente do portal, nunca dentro dele, para não ser levado pelo portal.
- **Tamanho mínimo:** o miolo do portal agora pode ser **1x2**, o espaço de um jogador em pé. Antes, o mínimo era 2x3. O máximo continua 21x21.
- **A moldura tem 1 bloco de espessura:** a base, as duas laterais e o topo, ligados entre si.
- **Os 4 cantos são livres:** podem ficar vazios ou ter qualquer bloco decorativo (escada, lanterna, laje...), mesmo que não esteja em `molduras-permitidas`. Para exigir bloco nos cantos, ligue `exigir-cantos`.
- A permissão continua a mesma: `cpessencial.warps.portal`.

## `/voltar` fora dos pacotes de jogador e VIP

- Voltar rápido ao local da morte ou a um ponto anterior dá vantagem demais: o jogador recupera os itens perdidos ou volta direto para uma luta.
- Por isso, `cpessencial.teleporte.voltar` saiu do pacote **jogador** e `cpessencial.teleporte.voltar.morte` saiu do **vip**. Os dois agora vêm no pacote **moderador**.
- O botão [voltar] da mensagem de morte e o `/voltar` na lista de comandos só aparecem para quem tem a permissão.

## Atualizando do b3

- Troque o .jar e reinicie. Na primeira vez, o plugin leva sozinho para os nomes novos:
  - O `modulos/entrada-saida.yml` vira `modulos/eventos.yml`, com as suas mensagens e opções.
  - O `modulos.entrada-saida` do `config.yml` vira `modulos.eventos` (ligado ou desligado, como estava).
  - Os textos personalizados em `idiomas/<idioma>.yml > opcoes.entrada-saida` passam para `opcoes.eventos`.
  - **Reparar:** as opções do `modulos/reparar.yml` (itens bloqueados, tempos de recarga e nome do comando) passam para o `modulos/inventario.yml`, e o `reparar.yml` é apagado.
    - Se o módulo Reparar estava desligado no `config.yml`, o `/reparar` fica desligado no `inventario.yml`.
    - As permissões `cpessencial.reparar.*` no seu `pacotes.yml` são trocadas pelas novas, inclusive as que tiram permissão (`-...`).
    - Mensagens de reparo personalizadas no idioma passam para a seção `inventario`.
  - Os nomes padrão antigos de `/entradasaida`, `/portalwarp` e `/delportal` saem dos arquivos dos módulos. Nomes que você personalizou ficam no arquivo, mas não valem mais, porque os comandos mudaram.
- **Permissões dadas pelo LuckPerms:** o plugin não consegue trocá-las sozinho. Troque:
  - `cpessencial.entrada-saida.editar` e `.silencioso` por `cpessencial.eventos.editar` e `cpessencial.eventos.silencioso`.
  - `cpessencial.reparar.mao` e `.todos` por `cpessencial.inventario.reparar` e `cpessencial.inventario.reparar.todos`.
  - As de eventos que estiverem no `pacotes.yml` também precisam ser trocadas à mão. As de reparo no `pacotes.yml` já são trocadas sozinhas.
- **`/voltar`:** o seu `pacotes.yml` não é alterado. Para seguir o novo padrão, tire `cpessencial.teleporte.voltar` do pacote `jogador` e `cpessencial.teleporte.voltar.morte` do pacote `vip`, e coloque os dois no `moderador`.
- **Formatos por grupo:** os que já estão no seu arquivo continuam com as permissões que você escreveu; só os novos usam `cpessencial.eventos.grupo.<grupo>`.
- **Mortes e portais:**
  - As mensagens de morte já vêm ligadas. Para voltar às do Minecraft, use `/msgeventos desligar mortes`.
  - O portal mínimo passa para 1x2 se você usava o padrão.

---

cpEssencial — feito por **zPorto**. © 2026 zPorto. Todos os direitos reservados.
