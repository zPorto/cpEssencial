<p align="center">
  <img src="logo/cpessencial-escuro.png" alt="cpEssencial" width="520">
</p>

<h3 align="center">Todos os comandos essenciais do seu servidor Minecraft, em português, num plugin só.</h3>

<p align="center">
  <img src="https://img.shields.io/badge/Paper-1.21.1%20a%2026.4-2ea44f?style=for-the-badge" alt="Paper 1.21.1 a 26.4">
  <img src="https://img.shields.io/badge/Java-21%20%7C%2025-e76f00?style=for-the-badge" alt="Java 21 ou 25">
  <img src="https://img.shields.io/badge/idioma-Portugu%C3%AAs%20%7C%20English-3fc8d0?style=for-the-badge" alt="Português e Inglês">
</p>

<p align="center">
  <a href="https://github.com/zPorto/cpEssencial/releases/latest"><b>⬇️ Baixar</b></a> ·
  <a href="#instalar"><b>📥 Como instalar</b></a> ·
  <a href="#modulos"><b>🧩 Módulos</b></a> ·
  <a href="#comandos"><b>⌨️ Comandos</b></a> ·
  <a href="#permissoes"><b>🔑 Permissões</b></a> ·
  <a href="#duvidas"><b>❓ Dúvidas</b></a>
</p>

<p align="center">
<!-- gerado:totais -->
**Versão 1.0.1 · 21 módulos · 120 comandos · 165 permissões · Português e Inglês**
<!-- /gerado:totais -->
</p>

---

## 👋 O que é o cpEssencial?

O **cpEssencial** reúne num único plugin tudo o que um servidor de Minecraft precisa no dia a dia: teleporte e
pedidos de TPA, casas, spawn, warps com menu, kits, punições, cadeia, ferramentas da equipe (vanish, voo, modo
deus...), apelidos com cores, mensagens de entrada e morte, login com senha para servidores em offline-mode, a aparência do servidor
na lista de servidores, a ligação com o Discord e muito mais.

Tudo vem **em português**, organizado em **módulos** que você liga e desliga como quiser, e pode ser configurado
por uma **página visual**, sem precisar abrir arquivo nenhum.

<a id="destaques"></a>
## ✨ Por que usar

<table>
<tr>
<td width="33%" valign="top">

### 🇧🇷 Feito em português
Comandos, mensagens, menus e documentação em português de verdade. Prefere inglês? Troque com uma opção.

</td>
<td width="33%" valign="top">

### 🧩 Só o que você precisa
Cada função é um módulo. Ligue só os que fizerem sentido para o seu servidor e desligue o resto.

</td>
<td width="33%" valign="top">

### 🖱️ Configuração visual
O **Configurador** é uma página onde você muda tudo com cliques, com explicação de cada opção e prévia das cores. [Veja como é](#configurador).

</td>
</tr>
<tr>
<td valign="top">

### 📘 Manual do seu servidor
O plugin cria sozinho uma **Documentação** com os comandos, permissões e opções do jeito que estão no seu servidor. [Veja como é](#documentacao).

</td>
<td valign="top">

### 📦 Permissões prontas
Quatro pacotes prontos (Jogador, VIP, Moderador e Admin). Com o LuckPerms, é um comando por grupo.

</td>
<td valign="top">

### ⚡ Leve
Feito para não pesar no servidor: trabalho pesado fora do tick, salvamentos em segundo plano e opções padrão
equilibradas.

</td>
</tr>
<tr>
<td valign="top">

### 🎨 Com a cara do seu servidor
Escolha o nome e as cores do servidor uma vez, e todas as mensagens do plugin passam a usar essas cores.

</td>
<td valign="top">

### 🔄 Atualiza sem dor de cabeça
Avisa quando sai uma versão nova e, se você quiser, instala sozinho ao reiniciar. Suas configurações são
atualizadas sozinhas, com cópia de segurança, sem perder nada que você mudou.

</td>
<td valign="top">

### 🤝 Funciona com seus plugins
Compatível com LuckPerms, PlaceholderAPI, TAB e qualquer plugin de chat (inclusive os com canais): o apelido do
`/nick`, o chat travado, o chat lento e o `/silenciar` valem em todos eles.

</td>
</tr>
</table>

<a id="modulos"></a>
## 🧩 Módulos

Cada módulo tem o próprio arquivo de configuração e pode ser ligado ou desligado em `config.yml` (ou no Configurador).

<!-- gerado:modulos -->
### 🧍 Jogador

*Comandos para você mesmo: teleporte e casas, kits, cura, reparo, inventário e itens, tempo de jogo e apelido.*

| Módulo | O que faz | Comandos |
|---|---|---|
| 🧭 **Teleporte** | Teleporte administrativo, pedidos de TPA entre jogadores e /voltar. Casas (/casa, /sethome) com menu. | `/tp` `/tphere` `/tpall` `/tppos` `/tpa` `/tpahere` <sub>+9</sub> |
| ❤️ **Cura e Fome** | /curar e /alimentar, para você ou para outros jogadores. | `/curar` `/alimentar` |
| 🎒 **Inventário** | Ver/editar inventários e baús do fim de outros jogadores, limpar inventário, reparar itens (/reparar), apagar itens na lixeira (/lixeira) e ferramentas de itens para admins: /dar, /item (com a sintaxe completa do Minecraft), /encantar, /renomear, /lore, /editaritem (todas as propriedades do item) e /tiraritem. | `/invsee` `/endersee` `/enderchest` `/bancada` `/bigorna` `/encantamento` <sub>+15</sub> |
| ⏱️ **Tempo de Jogo** | Tempo de jogo de cada jogador e ranking dos mais ativos. | `/playtime` |
| 🏷️ **Nick** | Apelidos no chat e no TAB: cores, hex, formatação e gradiente por permissão (até cor por cor), prefixo de apelido, regras contra nomes falsos ou proibidos e o apelido valendo nos comandos (/tp Pedrinho). | `/nick` `/nomereal` `/nicks` |
| 🎁 **Kits** | Kits de itens com menu, tempo de espera, uso único e permissão própria por kit; admins montam os itens num editor dentro do jogo. | `/kit` `/kits` `/criarkit` `/editarkit` `/delkit` |

### 🌍 Mundo

*Mexem no mundo: horário e clima, warps, Cluster (veios e árvores inteiras) e entidades.*

| Módulo | O que faz | Comandos |
|---|---|---|
| ☀️ **Tempo e Clima** | Horário e clima com comandos simples: /dia, /noite, /sol, /chuva, /tempo 18:30… | `/dia` `/noite` `/tempo` `/sol` `/chuva` `/tempestade` <sub>+1</sub> |
| 🌀 **Warps** | Warps com menu (GUI), personalização completa e portais que levam até a warp. | `/warp` `/warps` `/setwarp` `/delwarp` `/editwarp` `/portal` |
| ⛏️ **Cluster** | Quebra o veio de minério inteiro, a árvore inteira (com replantio) ou outros grupos de blocos de uma vez, com a ferramenta certa. Cada jogador escolhe no /cluster. | `/cluster` |
| 🧹 **Entidades** | Remove de uma vez mobs, itens no chão, xp, flechas, barcos… no mundo, num raio ou em todos os mundos, protegendo pets e mobs com nome. | `/remover` |

### 🛡️ Moderação

*Ferramentas da equipe para punir, prender e manter a ordem.*

| Módulo | O que faz | Comandos |
|---|---|---|
| 🔨 **Punições** | Kick, ban, tempban e ban de IP com telas personalizadas e modo silencioso. | `/kick` `/ban` `/tempban` `/unban` `/banip` `/unbanip` <sub>+1</sub> |
| 🔒 **Cadeia** | Prenda jogadores em celas, com tempo, motivo, restrições configuráveis, histórico e menus para a equipe. | `/prender` `/soltar` `/presos` `/celas` `/setcela` `/delcela` <sub>+1</sub> |
| 🛡️ **Gestão** | Comandos da equipe para cuidar dos jogadores: invisível (/vanish), modo deus, voo, velocidade, modo de jogo, silenciar no chat, /visto, /info, /sudo, anúncios, tirar todos do servidor, jogadores por perto e mais. | `/vanish` `/deus` `/voar` `/velocidade` `/modojogo` `/silenciar` <sub>+11</sub> |
| 🗨️ **Chat** | Ferramentas para organizar e acompanhar o chat, sem mudar o formato das mensagens (funciona com qualquer plugin de chat): limpar o chat (o seu ou o de todos), travar, chat lento, bloquear repetição, ver os comandos que os outros digitam e as últimas mensagens de um jogador. | `/limparchat` `/travarchat` `/chatlento` `/espiarcomandos` `/historicochat` |

### 🖥️ Servidor

*Login, spawn, ajuda, tutorial, mensagens de entrada, saída e morte, atalhos, Discord e o próprio plugin.*

| Módulo | O que faz | Comandos |
|---|---|---|
| 🔐 **Autenticação** <sub>(vem desligado)</sub> | Registro e login com senha para servidores offline-mode: tela de senha antes de entrar no mundo (ou dentro dele, com o jogador travado), sessão por IP, recuperação por e-mail e /contas para admins. | `/login` `/registrar` `/recuperarsenha` `/trocarsenha` `/email` `/logout` <sub>+1</sub> |
| 📣 **Mensagens de Eventos** | Mensagens de entrada e saída por grupo, boas-vindas, título e som, e mensagens de morte por causa, com variações, a arma de quem matou, quem vê e sequências de abates. | `/msgeventos` |
| 🔗 **Aliases** | Atalhos para qualquer comando do servidor (Minecraft, Paper ou plugins), como /gm para /gamemode. | `/aliases` |
| 🏠 **Spawn** | Spawn principal, de novatos e por grupo, com menu, o que fazer ao entrar e ao renascer e resgate do void. | `/spawn` `/setspawn` `/delspawn` `/spawns` |
| 📖 **Tutorial e Ajuda** | /ajuda com menu ou texto do jeito que você quiser e /tutorial: um passeio guiado com câmera pelos pontos do servidor. | `/ajuda` `/tutorial` `/pulartutorial` |
| 💬 **Discord** <sub>(vem desligado)</sub> | Liga o servidor a um Discord: chat dos dois lados (com a cabeça do jogador), entradas, saídas, mortes e conquistas no Discord, status do bot, comandos no Discord (/lista, /vincular, /executar), cópia do console e vínculo de contas com cargos. | `/discord` `/vincular` `/desvincular` |

### 🎨 Identidade visual

*A cara do servidor na lista de servidores do Minecraft: MOTD, ícone, contagem e o popup da contagem.*

| Módulo | O que faz | Comandos |
|---|---|---|
| 🖼️ **Vitrine** | Como o servidor aparece na lista de servidores: vários MOTDs centralizados, ícones, contagem personalizada, o popup ao passar o mouse na contagem (um texto com as informações do servidor ou a lista de quem está online, com apelidos, tags e ordem por grupo) e modo manutenção. | `/vitrine` `/manutencao` |
<!-- /gerado:modulos -->

<a id="instalar"></a>
## 📥 Instalação passo a passo

Nunca instalou um plugin? Sem problema: siga os passos na ordem.

### Antes de começar

| Você precisa de | Como saber |
|---|---|
| Um servidor **Paper** ou **Purpur** (versão **1.21.1 até 26.4**) ou **Folia** (1.21.4 até 26.3) | Ao ligar o servidor, o console mostra o nome e a versão. Em hospedagens, escolha **Paper** no painel (às vezes chamado de "tipo de servidor" ou "jar"). |
| **Java 21** (Minecraft 1.21.x) ou **Java 25** (Minecraft 26.x) | Se o seu servidor Paper já liga, o Java certo já está instalado. |

> [!NOTE]
> O cpEssencial **não funciona** em servidores Vanilla, Spigot ou Bukkit. O Paper é gratuito e roda os mesmos
> mundos: baixe em [papermc.io](https://papermc.io/downloads/paper).

### 1. Baixe o plugin

Abra a [**versão mais recente**](https://github.com/zPorto/cpEssencial/releases/latest) e, em **Assets**, baixe o arquivo
`cpEssencial-....jar`.

### 2. Desligue o servidor

Use o comando `stop` no console (ou o botão **Parar** do painel da hospedagem).

### 3. Coloque o arquivo na pasta `plugins`

<table>
<tr><th>Servidor no seu computador</th><th>Servidor numa hospedagem</th></tr>
<tr>
<td valign="top">

Abra a pasta do servidor e arraste o `.jar` para dentro da pasta **`plugins`**.

```
📁 meu-servidor
 ├─ 📁 plugins
 │   └─ 📄 cpEssencial-....jar   ← aqui
 ├─ 📁 world
 └─ 📄 paper.jar
```

</td>
<td valign="top">

1. No painel, abra o **Gerenciador de arquivos** (File Manager).
2. Entre na pasta **`plugins`**.
3. Clique em **Enviar** (Upload) e escolha o `.jar`.

</td>
</tr>
</table>

### 4. Ligue o servidor

No console vai aparecer um quadro do cpEssencial com **✔ carregado sem erros**. Pronto: o plugin está funcionando e
criou a pasta `plugins/cpEssencial`, com as configurações, a **Documentação** e o **Configurador**.

### 5. Teste no jogo

Entre no servidor e digite:

| Comando | O que acontece |
|---|---|
| `/cpe` | Mostra a versão do plugin e o que você pode usar. |
| `/cpe comandos` | Abre um menu com todos os comandos que você tem permissão de usar. |
| `/ajuda` | Abre a ajuda do servidor (você pode personalizar). |

### 6. Dê as permissões aos seus grupos

Os jogadores comuns já recebem o pacote **Jogador** sozinhos, e quem é OP já tem tudo. Para VIPs e para a equipe,
entregue o pacote ao grupo certo do seu plugin de permissões. Com o **LuckPerms**:

```
/lp group vip permission set cpessencial.pacote.vip true
/lp group moderador permission set cpessencial.pacote.moderador true
/lp group admin permission set cpessencial.pacote.admin true
```

> [!TIP]
> O comando `/cpe pacotes` mostra cada pacote com o comando do LuckPerms pronto para clicar. Troque `vip`,
> `moderador` e `admin` pelos nomes dos grupos do seu servidor.

### 7. Personalize

Abra a pasta `plugins/cpEssencial` e dê dois cliques em:

- **`CONFIGURADOR.html`** — para mudar opções, mensagens, cores e pacotes ([veja como](#configurador)).
- **`DOCUMENTACAO.html`** — para ler tudo o que o plugin faz no seu servidor ([veja como é](#documentacao)).

### Atualizar para uma versão nova

Desligue o servidor, apague o `.jar` antigo da pasta `plugins`, coloque o novo e ligue de novo. Suas configurações
são atualizadas sozinhas: uma cópia de cada arquivo antigo fica em `plugins/cpEssencial/backups`, e nada do que
você mudou é perdido.

O plugin avisa no console, no chat dos admins e na documentação e no configurador (com um botão **Atualizar**)
quando sai uma versão nova. Se não tiver, ele diz que você está na versão mais recente. Quer que ele mesmo atualize? Em
`config.yml > atualizacoes`, coloque `instalar-sozinho: true`: ele baixa a versão nova, confere o arquivo e troca o
`.jar` sozinho na próxima vez que o servidor reiniciar. Em `versoes` você escolhe entre só as versões estáveis
(`estaveis`, o padrão) ou também as de teste (`todas`).

<a id="configurador"></a>
## 🛠️ Configurador e 📘 Documentação

O plugin cria duas páginas na pasta `plugins/cpEssencial`. Elas abrem no navegador, funcionam sem internet e trazem
um botão no alto do menu para ir de uma para a outra.

### 🛠️ Configurador
Muda **tudo** sem abrir os arquivos `.yml`: opções, nomes dos comandos, mensagens (com prévia das cores), pacotes
de permissões, a identidade visual e a aparência do servidor na lista de servidores.

<p align="center">
  <img src="imagens/configurador.png" alt="Configurador: prévia da lista de servidores" width="100%"><br>
  <sub>A página da <b>Vitrine</b> no Configurador, com a prévia exata de como o servidor aparece na lista de servidores.</sub>
</p>

1. Abra o `CONFIGURADOR.html` no **Google Chrome** ou no **Microsoft Edge**, no computador do servidor.
2. Clique em **Conectar à pasta** e escolha `plugins/cpEssencial`.
3. Mude o que quiser e clique em **Salvar e aplicar**. O servidor aplica as mudanças em 1 ou 2 segundos.

Criou algo por comando no jogo (um atalho, uma warp)? Clique em **⟳ Atualizar dados**, no pé do menu, e a
novidade aparece. Atalho no jogo: `/cpe configurador` mostra um link para abrir a página no navegador.

**Servidor numa hospedagem?** Baixe o `CONFIGURADOR.html` pelo painel, faça as mudanças, clique em
**Baixar alterações** e envie o arquivo baixado para `plugins/cpEssencial/editor/`.

<a id="documentacao"></a>
### 📘 Documentação
O manual completo do **seu** servidor, refeito toda vez que o servidor liga ou você usa `/cpe recarregar`. Tem
busca: digite um comando ou uma permissão e encontre na hora.

<p align="center">
  <img src="imagens/documentacao.png" alt="Documentação: página inicial" width="100%"><br>
  <sub>A página inicial da <b>Documentação</b>, com o resumo do servidor e todos os módulos.</sub>
</p>

- uma página por módulo, com explicação de como funciona;
- cada comando com os parâmetros explicados e exemplos prontos;
- todas as permissões e em qual pacote cada uma está;
- gerador de comandos do LuckPerms;
- lista das variáveis das mensagens e um testador de cores;
- **IDs do Minecraft**: todos os itens, blocos, mobs, encantamentos, efeitos e biomas, com o nome, o ID e o número
  antigo, para usar nos comandos (clique para copiar).

<p align="center">
  <img src="imagens/documentacao-modulo.png" alt="Documentação: página de um módulo" width="100%"><br>
  <sub>A página de um módulo (<b>Teleporte</b>): como funciona, comandos com exemplos, permissões e opções.</sub>
</p>

<a id="comandos"></a>
## ⌨️ Comandos

Como ler: `<obrigatório>` precisa ser informado, `[opcional]` pode ficar de fora e `a|b` quer dizer "um ou outro".
Clique num módulo para ver os comandos dele.

> [!TIP]
> No jogo, `/cpe comandos` mostra só os comandos que **você** pode usar, e qualquer comando seguido de `?` explica
> como usar (ex.: `/tpa ?`, `/teleporte ?`). Todos os nomes de comandos podem ser trocados no Configurador.

<!-- gerado:comandos -->
<details>
<summary><b>🧭 Teleporte</b> — 15 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/tp <jogador> [alvo]`<br><sub>também: /teleportar</sub> | Teleporta até um jogador (ou um jogador até outro) | `cpessencial.teleporte.tp` |
| `/tphere <jogador>`<br><sub>também: /puxar, /s</sub> | Puxa um jogador até você | `cpessencial.teleporte.tphere` |
| `/tpall`<br><sub>também: /puxartodos</sub> | Puxa todos os jogadores até você | `cpessencial.teleporte.tpall` |
| `/tppos <x> <y> <z> [mundo]`<br><sub>também: /tpcoords</sub> | Teleporta para coordenadas | `cpessencial.teleporte.tppos` |
| `/tpa <jogador>` | Pede para se teleportar até um jogador | `cpessencial.teleporte.tpa` |
| `/tpahere <jogador>`<br><sub>também: /tpaqui</sub> | Pede para um jogador se teleportar até você | `cpessencial.teleporte.tpahere` |
| `/tpaceitar [jogador]`<br><sub>também: /tpaccept, /tpac</sub> | Aceita um pedido de teleporte | `cpessencial.teleporte.tpaceitar` |
| `/tpnegar [jogador]`<br><sub>também: /tpdeny, /tpn</sub> | Recusa um pedido de teleporte | `cpessencial.teleporte.tpaceitar` |
| `/tpacancelar`<br><sub>também: /tpacancel</sub> | Cancela seus pedidos de teleporte | `cpessencial.teleporte.tpa` |
| `/tptoggle`<br><sub>também: /tpabloquear</sub> | Bloqueia/desbloqueia pedidos de TPA | `cpessencial.teleporte.tptoggle` |
| `/voltar`<br><sub>também: /back</sub> | Volta para o local anterior | `cpessencial.teleporte.voltar` |
| `/casa [casa]`<br><sub>também: /home</sub> | Vai para uma das suas casas (sem nome: abre o menu) | `cpessencial.teleporte.casa` |
| `/casas [jogador]`<br><sub>também: /homes</sub> | Abre o menu com as suas casas | `cpessencial.teleporte.casa` |
| `/sethome [nome]`<br><sub>também: /definircasa, /setcasa</sub> | Cria (ou muda de lugar) uma casa onde você está | `cpessencial.teleporte.casa` |
| `/delhome <casa>`<br><sub>também: /delcasa, /apagarcasa</sub> | Apaga uma das suas casas | `cpessencial.teleporte.casa` |

</details>
<details>
<summary><b>❤️ Cura e Fome</b> — 2 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/curar [jogador]`<br><sub>também: /heal</sub> | Recupera vida, fome e remove efeitos ruins | `cpessencial.cura.curar` |
| `/alimentar [jogador]`<br><sub>também: /comer, /feed</sub> | Enche a barra de fome | `cpessencial.cura.alimentar` |

</details>
<details>
<summary><b>🎒 Inventário</b> — 21 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/invsee <jogador>`<br><sub>também: /verinv</sub> | Vê (e edita) o inventário de um jogador | `cpessencial.inventario.ver` |
| `/endersee <jogador>`<br><sub>também: /verender</sub> | Vê (e edita) o baú do fim de um jogador | `cpessencial.inventario.ender` |
| `/enderchest`<br><sub>também: /ec, /bau</sub> | Abre o seu baú do fim | `cpessencial.inventario.enderchest` |
| `/bancada [jogador]`<br><sub>também: /workbench, /wb, /craft</sub> | Abre uma mesa de trabalho | `cpessencial.inventario.bancada` |
| `/bigorna [jogador]`<br><sub>também: /anvil</sub> | Abre uma bigorna | `cpessencial.inventario.bigorna` |
| `/encantamento [jogador]`<br><sub>também: /mesadeencantamento, /enchantingtable</sub> | Abre uma mesa de encantamento (sem estantes por perto, os níveis são os mais baixos) | `cpessencial.inventario.encantamento` |
| `/rebolo [jogador]`<br><sub>também: /grindstone</sub> | Abre um rebolo (tira encantamentos e conserta) | `cpessencial.inventario.rebolo` |
| `/cortador [jogador]`<br><sub>também: /stonecutter</sub> | Abre um cortador de pedras | `cpessencial.inventario.cortador` |
| `/tear [jogador]`<br><sub>também: /loom</sub> | Abre um tear (estandartes) | `cpessencial.inventario.tear` |
| `/cartografia [jogador]`<br><sub>também: /cartographytable</sub> | Abre uma mesa de cartografia | `cpessencial.inventario.cartografia` |
| `/ferraria [jogador]`<br><sub>também: /smithingtable</sub> | Abre uma mesa de ferraria (melhorias e acabamentos) | `cpessencial.inventario.ferraria` |
| `/limpar [jogador]`<br><sub>também: /clear, /ci</sub> | Limpa o inventário | `cpessencial.inventario.limpar` |
| `/reparar [todos]`<br><sub>também: /repair, /fix</sub> | Repara o item da mão (ou todos) | `cpessencial.inventario.reparar` |
| `/lixeira`<br><sub>também: /lixo, /disposal, /trash</sub> | Abre uma lixeira: os itens colocados nela são apagados | `cpessencial.inventario.lixeira` |
| `/dar <jogador\|todos> <item> [quantidade]`<br><sub>também: /give</sub> | Dá um item a um jogador (ou a todos) | `cpessencial.inventario.dar` |
| `/item <item> [quantidade]`<br><sub>também: /i</sub> | Pega um item para você | `cpessencial.inventario.item` |
| `/encantar <encantamento\|remover\|lista> [nivel]`<br><sub>também: /enchant</sub> | Encanta o item da mão | `cpessencial.inventario.encantar` |
| `/renomear <nome\|limpar>`<br><sub>também: /rename</sub> | Muda o nome do item da mão (aceita cores) | `cpessencial.inventario.renomear` |
| `/lore <adicionar\|definir\|inserir\|remover\|limpar> [linha] [texto]` | Edita a descrição (lore) do item da mão | `cpessencial.inventario.lore` |
| `/editaritem <propriedade> [valor]`<br><sub>também: /itemedit, /ie</sub> | Edita qualquer propriedade do item da mão | `cpessencial.inventario.editaritem` |
| `/tiraritem <jogador> <item> [quantidade]`<br><sub>também: /removeritem</sub> | Tira itens do inventário de um jogador | `cpessencial.inventario.tiraritem` |

</details>
<details>
<summary><b>⏱️ Tempo de Jogo</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/playtime [jogador\|top] [página]`<br><sub>também: /tempodejogo, /pt</sub> | Mostra o tempo de jogo | `cpessencial.playtime.ver` |

</details>
<details>
<summary><b>🏷️ Nick</b> — 3 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/nick [jogador] <apelido\|off>`<br><sub>também: /apelido, /nickname</sub> | Muda o seu nome no chat e na lista do TAB | todos |
| `/nomereal <apelido>`<br><sub>também: /realname</sub> | Mostra o nome verdadeiro de quem usa um apelido | `cpessencial.nick.nomereal` |
| `/nicks`<br><sub>também: /apelidos</sub> | Menu com os apelidos de quem está online e o nome real de cada um | `cpessencial.nick.nomereal` |

</details>
<details>
<summary><b>🎁 Kits</b> — 5 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/kit [kit] [jogador]` | Pega um kit (sem nome abre o menu) | `cpessencial.kits.usar` |
| `/kits [página]` | Abre o menu de kits | `cpessencial.kits.usar` |
| `/criarkit <nome>`<br><sub>também: /createkit</sub> | Cria um kit e abre o editor de itens | `cpessencial.kits.criar` |
| `/editarkit <kit> [itens\|nome\|descricao\|icone\|espera\|uso-unico\|permissao\|renomear\|info\|zerar] [valor]`<br><sub>também: /editkit</sub> | Edita um kit (sem campo: abre o editor de itens) | `cpessencial.kits.editar` |
| `/delkit <kit>`<br><sub>também: /deletarkit</sub> | Apaga um kit | `cpessencial.kits.deletar` |

</details>
<details>
<summary><b>☀️ Tempo e Clima</b> — 7 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/dia [mundo\|todos]`<br><sub>também: /day</sub> | Muda para o dia | `cpessencial.tempo.horario` |
| `/noite [mundo\|todos]`<br><sub>também: /night</sub> | Muda para a noite | `cpessencial.tempo.horario` |
| `/tempo <período\|HH:MM\|ticks\|congelar\|descongelar> [mundo\|todos]`<br><sub>também: /horario</sub> | Define o horário do mundo | `cpessencial.tempo.horario` |
| `/sol [duração] [mundo\|todos]`<br><sub>também: /sun</sub> | Deixa o céu limpo | `cpessencial.tempo.clima` |
| `/chuva [duração] [mundo\|todos]`<br><sub>também: /rain</sub> | Faz chover | `cpessencial.tempo.clima` |
| `/tempestade [duração] [mundo\|todos]`<br><sub>também: /storm</sub> | Faz uma tempestade com raios | `cpessencial.tempo.clima` |
| `/clima <sol\|chuva\|tempestade> [duração] [mundo\|todos]`<br><sub>também: /weather</sub> | Define o clima do mundo | `cpessencial.tempo.clima` |

</details>
<details>
<summary><b>🌀 Warps</b> — 6 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/warp [warp] [jogador]`<br><sub>também: /w</sub> | Vai para uma warp (sem nome abre o menu) | `cpessencial.warps.usar` |
| `/warps [página]` | Abre o menu de warps | `cpessencial.warps.usar` |
| `/setwarp <nome>`<br><sub>também: /criarwarp</sub> | Cria uma warp no seu local | `cpessencial.warps.criar` |
| `/delwarp <warp>`<br><sub>também: /deletarwarp</sub> | Apaga uma warp (e os portais dela) | `cpessencial.warps.deletar` |
| `/editwarp <warp> <nome\|icone\|descricao\|local\|privada\|renomear\|info> [valor]`<br><sub>também: /editarwarp</sub> | Personaliza uma warp | `cpessencial.warps.editar` |
| `/portal <criar\|lista\|remover\|ir> [warp\|comando] [destino\|portal] [nether\|agua] [jogador]`<br><sub>também: /portais</sub> | Cria, lista e remove portais (para warps e para comandos de teleporte) | `cpessencial.warps.portal` |

</details>
<details>
<summary><b>⛏️ Cluster</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/cluster [ligar\|desligar]` | Menu do Cluster: liga/desliga, escolhe os grupos e como ativar | `cpessencial.cluster.usar` |

</details>
<details>
<summary><b>🧹 Entidades</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/remover <tipo> [raio\|mundo\|todos]`<br><sub>também: /eliminar, /killall</sub> | Remove todas as entidades de um tipo (mobs, itens no chão, xp...) no mundo | `cpessencial.entidades.remover` |

</details>
<details>
<summary><b>🔨 Punições</b> — 7 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/kick <jogador> [motivo] [-s]`<br><sub>também: /expulsar</sub> | Expulsa um jogador | `cpessencial.punicoes.kick` |
| `/ban <jogador> [motivo] [-s]`<br><sub>também: /banir</sub> | Bane um jogador permanentemente | `cpessencial.punicoes.ban` |
| `/tempban <jogador> <tempo> [motivo] [-s]`<br><sub>também: /banirtemp</sub> | Bane um jogador por um tempo (ex: 1d, 12h, 30m) | `cpessencial.punicoes.tempban` |
| `/unban <jogador>`<br><sub>também: /desbanir, /pardon</sub> | Remove o banimento de um jogador | `cpessencial.punicoes.unban` |
| `/banip <jogador\|ip> [motivo] [-s]`<br><sub>também: /banirip, /ban-ip</sub> | Bane o IP de um jogador | `cpessencial.punicoes.banip` |
| `/unbanip <ip\|jogador>`<br><sub>também: /desbanirip, /pardon-ip, /unban-ip</sub> | Remove o banimento de um IP (ou dos IPs banidos ligados a um jogador) | `cpessencial.punicoes.unbanip` |
| `/verban <jogador>`<br><sub>também: /checkban</sub> | Mostra as informações de banimento de um jogador | `cpessencial.punicoes.verban` |

</details>
<details>
<summary><b>🔒 Cadeia</b> — 7 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/prender <jogador> [cela] [tempo] [motivo] [-s]`<br><sub>também: /jail</sub> | Prende um jogador numa cela (com tempo e motivo opcionais) | `cpessencial.cadeia.prender` |
| `/soltar <jogador>`<br><sub>também: /unjail</sub> | Solta um jogador da cadeia | `cpessencial.cadeia.soltar` |
| `/presos [jogador]`<br><sub>também: /jails</sub> | Menu com os presos (ou detalhes e histórico de um jogador) | `cpessencial.cadeia.ver` |
| `/celas` | Menu com as celas: ir até elas, ver quem está preso ou apagar | `cpessencial.cadeia.celas` |
| `/setcela <nome>`<br><sub>também: /setjail, /criarcela</sub> | Cria uma cela (ou muda de lugar) onde você está | `cpessencial.cadeia.celas` |
| `/delcela <cela>`<br><sub>também: /deljail</sub> | Apaga uma cela (quem estava nela vai para outra) | `cpessencial.cadeia.celas` |
| `/pena`<br><sub>também: /tempopreso</sub> | Mostra quanto tempo falta da sua pena na cadeia | `cpessencial.cadeia.pena` |

</details>
<details>
<summary><b>🛡️ Gestão</b> — 17 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/vanish [jogador]`<br><sub>também: /v, /sumir, /invisivel</sub> | Fica invisível para os jogadores (a equipe continua vendo) | `cpessencial.gestao.vanish` |
| `/deus [jogador]`<br><sub>também: /god, /godmode</sub> | Modo deus: não leva dano nem sente fome | `cpessencial.gestao.deus` |
| `/voar [jogador]`<br><sub>também: /fly</sub> | Liga/desliga o voo (no modo sobrevivência) | `cpessencial.gestao.voar` |
| `/velocidade <1-10\|padrao> [voo\|andar] [jogador]`<br><sub>também: /speed</sub> | Muda a velocidade de voo ou de andar | `cpessencial.gestao.velocidade` |
| `/modojogo <criativo\|sobrevivencia\|aventura\|espectador> [jogador]`<br><sub>também: /modo</sub> | Troca o modo de jogo (aceita também 0-3, c, s, a e sp) | `cpessencial.gestao.modojogo` |
| `/silenciar <jogador> [tempo] [motivo]`<br><sub>também: /mute, /mutar</sub> | Impede o jogador de falar no chat (por um tempo ou para sempre) | `cpessencial.gestao.silenciar` |
| `/dessilenciar <jogador>`<br><sub>também: /unmute, /desmutar</sub> | Deixa o jogador falar no chat de novo | `cpessencial.gestao.silenciar` |
| `/visto <jogador>`<br><sub>também: /seen</sub> | Mostra quando o jogador foi visto pela última vez | `cpessencial.gestao.visto` |
| `/info <jogador>`<br><sub>também: /whois</sub> | Mostra tudo sobre um jogador online: vida, posição, modo, voo, invisível, silenciado... | `cpessencial.gestao.info` |
| `/sudo <jogador> <comando\|c:mensagem>` | Faz o jogador usar um comando (ou falar no chat, com c: na frente) | `cpessencial.gestao.sudo` |
| `/anunciar <mensagem>`<br><sub>também: /broadcast, /bc</sub> | Envia um anúncio para todo o servidor (aceita cores) | `cpessencial.gestao.anunciar` |
| `/expulsartodos [motivo]`<br><sub>também: /kickall</sub> | Tira do servidor todos os jogadores (menos você e a equipe com permissão) | `cpessencial.gestao.expulsartodos` |
| `/perto [raio]`<br><sub>também: /near</sub> | Lista os jogadores perto de você, com a distância | `cpessencial.gestao.perto` |
| `/posicao [jogador]`<br><sub>também: /getpos, /coords</sub> | Mostra as coordenadas de um jogador | `cpessencial.gestao.posicao` |
| `/apagarfogo [jogador]`<br><sub>também: /ext, /extinguish</sub> | Apaga o fogo de um jogador | `cpessencial.gestao.apagarfogo` |
| `/queimar <jogador> [segundos]`<br><sub>também: /burn</sub> | Põe fogo num jogador por alguns segundos | `cpessencial.gestao.queimar` |
| `/relampago [jogador]`<br><sub>também: /smite, /raio</sub> | Faz cair um raio num jogador (ou onde você está olhando) | `cpessencial.gestao.relampago` |

</details>
<details>
<summary><b>🗨️ Chat</b> — 5 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/limparchat [todos]` | Limpa o seu chat | `cpessencial.chat.limpar` |
| `/travarchat [motivo]` | Trava ou destrava o chat (só a equipe fala com ele travado) | `cpessencial.chat.travar` |
| `/chatlento <tempo\|desligar>` | Liga um tempo mínimo entre as mensagens de cada jogador | `cpessencial.chat.lento` |
| `/espiarcomandos` | Mostra (ou para de mostrar) os comandos que os outros jogadores digitam | `cpessencial.chat.espiar` |
| `/historicochat <jogador> [quantidade]` | Mostra as últimas mensagens de um jogador no chat | `cpessencial.chat.historico` |

</details>
<details>
<summary><b>🔐 Autenticação</b> — 7 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/login <senha>`<br><sub>também: /logar, /l</sub> | Entra na sua conta com a sua senha | todos |
| `/registrar <senha> <senha>`<br><sub>também: /register, /reg</sub> | Cria a sua conta no servidor (digite a senha duas vezes) | todos |
| `/recuperarsenha [codigo] [nova-senha]`<br><sub>também: /recuperar, /esqueciasenha</sub> | Recupera a senha com um código enviado ao seu e-mail | todos |
| `/trocarsenha <senha-atual> <nova-senha>`<br><sub>também: /mudarsenha, /changepassword</sub> | Troca a sua senha | `cpessencial.autenticacao.conta` |
| `/email [vincular\|confirmar\|remover] [email\|codigo]` | Vincula um e-mail à sua conta para recuperar a senha | `cpessencial.autenticacao.conta` |
| `/logout`<br><sub>também: /deslogar</sub> | Sai da sua conta (vai pedir a senha de novo) | `cpessencial.autenticacao.conta` |
| `/contas <senha\|apagar\|logar\|deslogar\|info\|ip\|email\|local> [jogador\|ip] [valor]`<br><sub>também: /auth, /authadmin</sub> | Gerencia senhas e acessos dos jogadores | `cpessencial.autenticacao.admin` |

</details>
<details>
<summary><b>📣 Mensagens de Eventos</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/msgeventos <ver\|definir\|testar\|ligar\|desligar> [entrada\|saida\|primeira-entrada\|mortes] [texto]`<br><sub>também: /eventmsg</sub> | Configura as mensagens de entrada, saída e morte | `cpessencial.eventos.editar` |

</details>
<details>
<summary><b>🔗 Aliases</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/aliases [lista\|criar\|editar\|remover\|forcar\|verificar\|info] [nome] [comando]`<br><sub>também: /atalhos</sub> | Cria e gerencia atalhos para qualquer comando do servidor | `cpessencial.aliases.gerenciar` |

</details>
<details>
<summary><b>🏠 Spawn</b> — 4 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/spawn [jogador]` | Vai para o spawn do servidor | `cpessencial.spawn.usar` |
| `/setspawn [tipo]`<br><sub>também: /definirspawn</sub> | Define o spawn onde você está (principal, de novatos ou de um pacote de permissões) | `cpessencial.spawn.definir` |
| `/delspawn <tipo>`<br><sub>também: /apagarspawn</sub> | Apaga o spawn de novatos ou de um pacote de permissões | `cpessencial.spawn.definir` |
| `/spawns` | Menu com todos os spawns definidos (ir, mudar ou apagar) | `cpessencial.spawn.definir` |

</details>
<details>
<summary><b>📖 Tutorial e Ajuda</b> — 3 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/ajuda [secao\|pagina]` | Mostra a ajuda do servidor | `cpessencial.tutorial.ajuda` |
| `/tutorial [iniciar\|pular\|cena\|fim] [jogador\|acao] [numero] [novo-numero]` | Começa o tutorial guiado do servidor (admins: configuram as cenas) | `cpessencial.tutorial.ver` |
| `/pulartutorial`<br><sub>também: /skiptutorial</sub> | Sai do tutorial que está sendo exibido | `cpessencial.tutorial.ver` |

</details>
<details>
<summary><b>💬 Discord</b> — 3 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/discord` | Mostra o link do Discord do servidor | `cpessencial.discord.ver` |
| `/vincular`<br><sub>também: /link</sub> | Mostra o código para vincular sua conta ao Discord | `cpessencial.discord.vincular` |
| `/desvincular [jogador]`<br><sub>também: /unlink</sub> | Desfaz o vínculo da sua conta com o Discord | `cpessencial.discord.vincular` |

</details>
<details>
<summary><b>🖼️ Vitrine</b> — 2 comandos</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/vitrine`<br><sub>também: /motd</sub> | Abre um menu com a prévia dos MOTDs, do popup da contagem, da contagem de jogadores e da manutenção | `cpessencial.vitrine.gerenciar` |
| `/manutencao [ligar\|desligar]`<br><sub>também: /maintenance</sub> | Liga ou desliga o modo manutenção (só a equipe entra; MOTD de manutenção) | `cpessencial.vitrine.manutencao` |

</details>
<details>
<summary><b>⚙️ Administração do plugin</b> — 1 comando</summary>

| Comando | Para que serve | Permissão |
|---|---|---|
| `/cpessencial [comandos\|recarregar\|modulos\|pacotes\|versao] [modulo] [pagina]`<br><sub>também: /cpe, /essencial</sub> | Mostra a versão do plugin e os argumentos que você pode usar | todos |

</details>
<!-- /gerado:comandos -->

<a id="permissoes"></a>
## 🔑 Permissões

Você não precisa dar permissão por permissão: o cpEssencial já vem com **pacotes prontos**. Cada pacote inclui o
anterior.

| Pacote | Permissão para dar ao grupo | Para quem | O que libera |
|---|---|---|---|
| 🙂 **Jogador** | `cpessencial.pacote.jogador` | todos os jogadores (já vem automático) | TPA, casas, spawn, warps, kits, tempo de jogo, lixeira e o básico do dia a dia |
| 💎 **VIP** | `cpessencial.pacote.vip` | VIPs | + curar, alimentar, reparar o item da mão, baú do fim, mais casas e `/nick` com cores |
| 🛡️ **Moderador** | `cpessencial.pacote.moderador` | equipe | + teleporte da equipe, `/voltar`, kick, tempban, cadeia, ver inventários, vanish, voo, silenciar, `/info` e sem tempo de espera |
| 👑 **Admin** | `cpessencial.pacote.admin` | administradores (OPs já têm) | tudo do plugin (`cpessencial.*`) |

O que cada pacote libera pode ser mudado no Configurador (página **Pacotes de permissões**) ou no arquivo
`pacotes.yml`. Para liberar um módulo inteiro use `cpessencial.<módulo>.*` (ex.: `cpessencial.teleporte.*`).

<details>
<summary><b>Ver todas as permissões, módulo por módulo</b></summary>

<br>

<!-- gerado:permissoes -->
<details>
<summary><b>🧭 Teleporte</b> — 16 permissões · tudo do módulo: <code>cpessencial.teleporte.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.teleporte.tp` | /tp &lt;jogador&gt; — também ignora o /tptoggle dos outros | Moderador |
| `cpessencial.teleporte.tp.outros` | /tp &lt;jogador&gt; &lt;alvo&gt; | Admin |
| `cpessencial.teleporte.tphere` | /tphere &lt;jogador&gt; | Moderador |
| `cpessencial.teleporte.tpall` | /tpall | Admin |
| `cpessencial.teleporte.tppos` | /tppos &lt;x&gt; &lt;y&gt; &lt;z&gt; | Moderador |
| `cpessencial.teleporte.tpa` | /tpa e /tpacancelar | Jogador |
| `cpessencial.teleporte.tpahere` | /tpahere | Jogador |
| `cpessencial.teleporte.tpaceitar` | /tpaceitar e /tpnegar | Jogador |
| `cpessencial.teleporte.tptoggle` | /tptoggle | Jogador |
| `cpessencial.teleporte.voltar` | /voltar após teleportes | Moderador |
| `cpessencial.teleporte.voltar.morte` | /voltar para o local da morte | Moderador |
| `cpessencial.teleporte.casa` | /casa, /casas, /sethome e /delhome (as próprias casas) | Jogador |
| `cpessencial.teleporte.casa.outros` | Ver, ir e apagar casas de outros jogadores (/casa jogador:nome, /casas jogador) | Moderador |
| `cpessencial.teleporte.casas.vip` | Limite de casas "vip" (configuracoes.casas.limites no teleporte.yml) | VIP |
| `cpessencial.teleporte.casas.moderador` | Limite de casas "moderador" (configuracoes.casas.limites no teleporte.yml) | Moderador |
| `cpessencial.teleporte.casas.ilimitado` | Casas sem limite | Admin |

</details>
<details>
<summary><b>❤️ Cura e Fome</b> — 4 permissões · tudo do módulo: <code>cpessencial.cura.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.cura.curar` | /curar | VIP |
| `cpessencial.cura.curar.outros` | /curar &lt;jogador&gt; | Moderador |
| `cpessencial.cura.alimentar` | /alimentar | VIP |
| `cpessencial.cura.alimentar.outros` | /alimentar &lt;jogador&gt; | Moderador |

</details>
<details>
<summary><b>🎒 Inventário</b> — 30 permissões · tudo do módulo: <code>cpessencial.inventario.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.inventario.ver` | /invsee (somente olhar) | Moderador |
| `cpessencial.inventario.editar` | /invsee podendo mexer nos itens | Admin |
| `cpessencial.inventario.ender` | /endersee (somente olhar) | Moderador |
| `cpessencial.inventario.ender.editar` | /endersee podendo mexer nos itens | Admin |
| `cpessencial.inventario.enderchest` | /ec (o próprio baú do fim) | VIP |
| `cpessencial.inventario.limpar` | /limpar | Admin |
| `cpessencial.inventario.limpar.outros` | /limpar &lt;jogador&gt; | Admin |
| `cpessencial.inventario.imune` | Inventário não pode ser editado/limpo por quem não é imune | Admin |
| `cpessencial.inventario.reparar` | /reparar (item da mão) | VIP |
| `cpessencial.inventario.reparar.todos` | /reparar todos (inventário inteiro e armadura vestida) | Moderador |
| `cpessencial.inventario.lixeira` | /lixeira: abre uma lixeira que apaga os itens colocados nela | Jogador |
| `cpessencial.inventario.dar` | /dar (give): dá itens a um jogador ou a todos | Admin |
| `cpessencial.inventario.item` | /item (i): pega itens para si | Admin |
| `cpessencial.inventario.encantar` | /encantar (enchant): encanta o item da mão dentro dos limites normais | Admin |
| `cpessencial.inventario.encantar.inseguro` | /encantar acima do nível máximo, encantamentos que não servem no item ou que não combinam | Admin |
| `cpessencial.inventario.renomear` | /renomear (rename): muda o nome do item da mão | Admin |
| `cpessencial.inventario.lore` | /lore: edita a descrição do item da mão | Admin |
| `cpessencial.inventario.editaritem` | /editaritem (itemedit): edita as propriedades, mostra, duplica e apaga o item da mão | Admin |
| `cpessencial.inventario.tiraritem` | /tiraritem: tira itens do inventário de um jogador | Admin |
| `cpessencial.inventario.itens-proibidos` | Dar itens da lista itens-proibidos do inventario.yml (bloco de comando, barreira...) | Admin |
| `cpessencial.inventario.sem-limite` | Ignora a quantidade-maxima do inventario.yml | Admin |
| `cpessencial.inventario.bancada` | /bancada: abre uma mesa de trabalho em qualquer lugar | VIP |
| `cpessencial.inventario.bigorna` | /bigorna: abre uma bigorna em qualquer lugar | Admin |
| `cpessencial.inventario.encantamento` | /encantamento: abre uma mesa de encantamento em qualquer lugar | Admin |
| `cpessencial.inventario.rebolo` | /rebolo: abre um rebolo em qualquer lugar | Admin |
| `cpessencial.inventario.cortador` | /cortador: abre um cortador de pedras em qualquer lugar | Admin |
| `cpessencial.inventario.tear` | /tear: abre um tear em qualquer lugar | Admin |
| `cpessencial.inventario.cartografia` | /cartografia: abre uma mesa de cartografia em qualquer lugar | Admin |
| `cpessencial.inventario.ferraria` | /ferraria: abre uma mesa de ferraria em qualquer lugar | Admin |
| `cpessencial.inventario.virtual.outros` | Abrir uma bancada, bigorna... para outro jogador (/bigorna Steve) | Admin |

</details>
<details>
<summary><b>⏱️ Tempo de Jogo</b> — 3 permissões · tudo do módulo: <code>cpessencial.playtime.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.playtime.ver` | /playtime | Jogador |
| `cpessencial.playtime.ver.outros` | /playtime &lt;jogador&gt; | Jogador |
| `cpessencial.playtime.top` | /playtime top | Jogador |

</details>
<details>
<summary><b>🏷️ Nick</b> — 15 permissões · tudo do módulo: <code>cpessencial.nick.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.nick.usar` | /nick (o próprio apelido) | VIP |
| `cpessencial.nick.outros` | /nick &lt;jogador&gt; &lt;apelido&gt; (o apelido de outro jogador) | Admin |
| `cpessencial.nick.so-cores` | /nick só para mudar as cores do próprio nome (sem trocar as letras) | Admin |
| `cpessencial.nick.cores` | Todas as cores no apelido (&amp;a, &lt;red&gt;, &lt;#FF8800&gt;). Uma cor só: cpessencial.nick.cor.&lt;cor&gt; | VIP |
| `cpessencial.nick.hex` | Cores hex no apelido (&amp;#FF8800, &lt;#FF8800&gt;) | Admin |
| `cpessencial.nick.formatacao` | Negrito, itálico, sublinhado e riscado no apelido. Um só: cpessencial.nick.formato.&lt;formato&gt; | Moderador |
| `cpessencial.nick.magico` | Letras embaralhadas (&amp;k, &lt;obfuscated&gt;) no apelido | Admin |
| `cpessencial.nick.sem-prefixo` | O apelido aparece sem o prefixo-de-apelido (o "~") | Admin |
| `cpessencial.nick.caracteres-livres` | Ignora caracteres-permitidos (acentos, símbolos...) no apelido | Admin |
| `cpessencial.nick.ignorar-proibidas` | Ignora as palavras-proibidas no apelido | Admin |
| `cpessencial.nick.gradiente` | Gradiente e arco-íris no apelido | Admin |
| `cpessencial.nick.livre` | Ignora as regras de caracteres, palavras proibidas e nomes repetidos | Admin |
| `cpessencial.nick.nomereal` | /nomereal e /nicks | Jogador |
| `cpessencial.nick.cor.<cor>` | Só uma cor no apelido (ex.: cpessencial.nick.cor.red, .gold, .aqua; os nomes das 16 cores do Minecraft) | — <sub>(dar à parte)</sub> |
| `cpessencial.nick.formato.<formato>` | Só um formato no apelido: negrito, italico, sublinhado ou riscado (ex.: cpessencial.nick.formato.negrito) | — <sub>(dar à parte)</sub> |

</details>
<details>
<summary><b>🎁 Kits</b> — 6 permissões · tudo do módulo: <code>cpessencial.kits.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.kits.usar` | /kit e /kits (cada kit ainda pede a própria permissão) | Jogador |
| `cpessencial.kits.dar` | /kit &lt;kit&gt; &lt;jogador&gt; (dá sem esperar e sem a permissão do kit) | Moderador |
| `cpessencial.kits.criar` | /criarkit | Admin |
| `cpessencial.kits.editar` | /editarkit (editor de itens e propriedades) | Admin |
| `cpessencial.kits.deletar` | /delkit | Admin |
| `cpessencial.kits.bypass.espera` | Pega kits sem esperar o tempo de espera (uso único continua valendo) | Admin |

</details>
<details>
<summary><b>☀️ Tempo e Clima</b> — 3 permissões · tudo do módulo: <code>cpessencial.tempo.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.tempo.horario` | /dia, /noite, /tempo | Admin |
| `cpessencial.tempo.clima` | /sol, /chuva, /tempestade, /clima | Admin |
| `cpessencial.tempo.congelar` | /tempo congelar\|descongelar | Admin |

</details>
<details>
<summary><b>🌀 Warps</b> — 7 permissões · tudo do módulo: <code>cpessencial.warps.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.warps.usar` | /warp, /warps e portais | Jogador |
| `cpessencial.warps.usar.outros` | /warp &lt;warp&gt; &lt;jogador&gt; | Admin |
| `cpessencial.warps.criar` | /setwarp | Admin |
| `cpessencial.warps.deletar` | /delwarp | Admin |
| `cpessencial.warps.editar` | /editwarp | Admin |
| `cpessencial.warps.portal` | /portal: criar (item Criador de Portal), lista, remover e ir; e quebrar portais | Admin |
| `cpessencial.warps.warp.<nome>` | Acesso a uma warp privada específica (ex.: cpessencial.warps.warp.loja) | Admin |

</details>
<details>
<summary><b>⛏️ Cluster</b> — 2 permissões · tudo do módulo: <code>cpessencial.cluster.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.cluster.usar` | Quebrar o veio de minério ou a árvore inteira de uma vez (Cluster) e usar o /cluster | Jogador |
| `cpessencial.cluster.quebrar-mudas` | Quebrar as mudas replantadas pelo Cluster (quando estão protegidas) | Admin |

</details>
<details>
<summary><b>🧹 Entidades</b> — 1 permissão · tudo do módulo: <code>cpessencial.entidades.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.entidades.remover` | /remover: remove mobs, itens no chão, xp... | Admin |

</details>
<details>
<summary><b>🔨 Punições</b> — 9 permissões · tudo do módulo: <code>cpessencial.punicoes.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.punicoes.kick` | /kick | Moderador |
| `cpessencial.punicoes.ban` | /ban | Admin |
| `cpessencial.punicoes.tempban` | /tempban | Moderador |
| `cpessencial.punicoes.unban` | /unban | Admin |
| `cpessencial.punicoes.banip` | /banip | Admin |
| `cpessencial.punicoes.unbanip` | /unbanip | Admin |
| `cpessencial.punicoes.verban` | /verban | Moderador |
| `cpessencial.punicoes.notificar` | Vê os avisos de punições (inclusive silenciosas) | Moderador |
| `cpessencial.punicoes.imune` | Não pode ser punido por outros jogadores | Admin |

</details>
<details>
<summary><b>🔒 Cadeia</b> — 7 permissões · tudo do módulo: <code>cpessencial.cadeia.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.cadeia.prender` | /prender e mudar o tempo de quem está preso | Moderador |
| `cpessencial.cadeia.soltar` | /soltar (e prender sem tempo, "para sempre") | Moderador |
| `cpessencial.cadeia.ver` | /presos (menu e histórico) | Moderador |
| `cpessencial.cadeia.celas` | /celas, /setcela e /delcela | Admin |
| `cpessencial.cadeia.notificar` | Recebe os avisos silenciosos (-s) e vê o chat dos presos | Moderador |
| `cpessencial.cadeia.imune` | Não pode ser preso por outros jogadores | Admin |
| `cpessencial.cadeia.pena` | /pena (o preso vê quanto falta) | Jogador |

</details>
<details>
<summary><b>🛡️ Gestão</b> — 29 permissões · tudo do módulo: <code>cpessencial.gestao.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.gestao.vanish` | /vanish: ficar invisível | Moderador |
| `cpessencial.gestao.vanish.outros` | /vanish &lt;jogador&gt;: deixar outro jogador invisível | Admin |
| `cpessencial.gestao.vanish.ver` | Ver os jogadores invisíveis | Moderador |
| `cpessencial.gestao.deus` | /deus: não levar dano nem sentir fome | Admin |
| `cpessencial.gestao.deus.outros` | /deus &lt;jogador&gt; | Admin |
| `cpessencial.gestao.voar` | /voar: voar no modo sobrevivência | Moderador |
| `cpessencial.gestao.voar.outros` | /voar &lt;jogador&gt; | Admin |
| `cpessencial.gestao.velocidade` | /velocidade: mudar a velocidade de voo e de andar | Admin |
| `cpessencial.gestao.velocidade.outros` | /velocidade ... &lt;jogador&gt; | Admin |
| `cpessencial.gestao.modojogo` | /modojogo: trocar o modo de jogo | Admin |
| `cpessencial.gestao.modojogo.outros` | /modojogo &lt;modo&gt; &lt;jogador&gt; | Admin |
| `cpessencial.gestao.silenciar` | /silenciar e /dessilenciar | Moderador |
| `cpessencial.gestao.silenciar.imune` | Não pode ser silenciado | Moderador |
| `cpessencial.gestao.visto` | /visto: quando o jogador foi visto pela última vez | Moderador |
| `cpessencial.gestao.info` | /info: tudo sobre um jogador online | Moderador |
| `cpessencial.gestao.info.ip` | Ver o IP no /info | Admin |
| `cpessencial.gestao.sudo` | /sudo: fazer um jogador usar um comando ou falar no chat | Admin |
| `cpessencial.gestao.sudo.imune` | Não pode ser alvo do /sudo | Moderador |
| `cpessencial.gestao.anunciar` | /anunciar: anúncio para todo o servidor | Admin |
| `cpessencial.gestao.expulsartodos` | /expulsartodos: tirar todos do servidor | Admin |
| `cpessencial.gestao.expulsartodos.imune` | Não é tirado pelo /expulsartodos | Moderador |
| `cpessencial.gestao.perto` | /perto: jogadores perto de você | Moderador |
| `cpessencial.gestao.perto.sem-limite` | /perto com qualquer raio | Admin |
| `cpessencial.gestao.posicao` | /posicao: as próprias coordenadas | Moderador |
| `cpessencial.gestao.posicao.outros` | /posicao &lt;jogador&gt; | Moderador |
| `cpessencial.gestao.apagarfogo` | /apagarfogo: apagar o próprio fogo | Moderador |
| `cpessencial.gestao.apagarfogo.outros` | /apagarfogo &lt;jogador&gt; | Moderador |
| `cpessencial.gestao.queimar` | /queimar: pôr fogo num jogador | Admin |
| `cpessencial.gestao.relampago` | /relampago: fazer cair um raio | Admin |

</details>
<details>
<summary><b>🗨️ Chat</b> — 10 permissões · tudo do módulo: <code>cpessencial.chat.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.chat.limpar` | /limparchat: limpar o próprio chat | Jogador |
| `cpessencial.chat.limpar.todos` | /limparchat todos: limpar o chat de todos | Moderador |
| `cpessencial.chat.limpar.imune` | Não perde o chat quando alguém limpa o de todos | Moderador |
| `cpessencial.chat.travar` | /travarchat: travar e destravar o chat | Moderador |
| `cpessencial.chat.falar-travado` | Falar mesmo com o chat travado | Moderador |
| `cpessencial.chat.lento` | /chatlento: ligar e desligar o chat lento | Moderador |
| `cpessencial.chat.bypass` | Ignora o chat lento e o bloqueio de repetição | Moderador |
| `cpessencial.chat.espiar` | /espiarcomandos: ver os comandos que os outros digitam | Moderador |
| `cpessencial.chat.espiar.imune` | Os seus comandos não aparecem para quem espia | Admin |
| `cpessencial.chat.historico` | /historicochat: ver as últimas mensagens de um jogador | Moderador |

</details>
<details>
<summary><b>🔐 Autenticação</b> — 2 permissões · tudo do módulo: <code>cpessencial.autenticacao.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.autenticacao.conta` | /trocarsenha, /email e /logout (cuidar da própria conta) | Jogador |
| `cpessencial.autenticacao.admin` | /contas: trocar senhas, apagar registros, liberar, encerrar sessões, ver IPs e e-mails | Admin |

</details>
<details>
<summary><b>📣 Mensagens de Eventos</b> — 2 permissões · tudo do módulo: <code>cpessencial.eventos.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.eventos.editar` | /msgeventos (mensagens de entrada, saída e morte) | Admin |
| `cpessencial.eventos.silencioso` | Entra, sai e morre sem anunciar (dê individualmente; não vem em nenhum pacote) | — <sub>(dar à parte)</sub> |

</details>
<details>
<summary><b>🔗 Aliases</b> — 1 permissão · tudo do módulo: <code>cpessencial.aliases.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.aliases.gerenciar` | /aliases (listar, criar, remover, forçar, verificar nomes e ver aliases nativos) | Admin |

</details>
<details>
<summary><b>🏠 Spawn</b> — 3 permissões · tudo do módulo: <code>cpessencial.spawn.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.spawn.usar` | /spawn | Jogador |
| `cpessencial.spawn.outros` | /spawn &lt;jogador&gt; | Moderador |
| `cpessencial.spawn.definir` | /setspawn, /delspawn e /spawns | Admin |

</details>
<details>
<summary><b>📖 Tutorial e Ajuda</b> — 4 permissões · tudo do módulo: <code>cpessencial.tutorial.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.tutorial.ajuda` | /ajuda (menu ou texto de ajuda do servidor) | Jogador |
| `cpessencial.tutorial.ver` | /tutorial (assistir) e /pulartutorial | Jogador |
| `cpessencial.tutorial.outros` | /tutorial iniciar &lt;jogador&gt; (mostrar o tutorial para outro jogador) | Admin |
| `cpessencial.tutorial.editar` | /tutorial cena ... e /tutorial fim ... (criar e ajustar as cenas) | Admin |

</details>
<details>
<summary><b>💬 Discord</b> — 4 permissões · tudo do módulo: <code>cpessencial.discord.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.discord.ver` | /discord: ver o link do Discord do servidor | Jogador |
| `cpessencial.discord.vincular` | /vincular e /desvincular: vincular a própria conta ao Discord | Jogador |
| `cpessencial.discord.desvincular.outros` | /desvincular &lt;jogador&gt;: desfazer o vínculo de outro jogador | Admin |
| `cpessencial.discord.sem-vinculo` | Entrar no servidor sem vincular a conta (quando o vínculo é exigido) | Moderador |

</details>
<details>
<summary><b>🖼️ Vitrine</b> — 4 permissões · tudo do módulo: <code>cpessencial.vitrine.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.vitrine.gerenciar` | /vitrine: menu com a prévia dos MOTDs, do popup e da manutenção | Admin |
| `cpessencial.vitrine.manutencao` | /manutencao: ligar e desligar o modo manutenção | Admin |
| `cpessencial.vitrine.manutencao.entrar` | Entrar no servidor durante a manutenção | Moderador |
| `cpessencial.vitrine.equipe` | Conta como equipe no {equipe} do popup da lista de servidores | Moderador |

</details>
<details>
<summary><b>⚙️ Gerais</b> — 6 permissões · tudo do módulo: <code>cpessencial.*</code></summary>

| Permissão | O que libera | A partir do pacote |
|---|---|---|
| `cpessencial.admin` | /cpessencial recarregar, modulos, pacotes e versao (e ver todos os comandos nas listas) | Admin |
| `cpessencial.comandos` | /cpessencial comandos, quando lista-de-comandos.quem-pode-usar = permissao (config.yml) | Admin |
| `cpessencial.atualizacoes` | Recebe no chat o aviso de versão nova do cpEssencial (config.yml &gt; atualizacoes) | Admin |
| `cpessencial.bypass.cooldown` | Ignora o tempo de recarga (cooldown) dos comandos | Moderador |
| `cpessencial.bypass.espera` | Teleporta sem tempo de espera | Moderador |
| `cpessencial.bypass.invisiveis` | Pode usar comandos em jogadores invisíveis/vanish | Moderador |

</details>
<!-- /gerado:permissoes -->

</details>

## 🌐 Idiomas e aparência

- **Idioma:** português (`pt_BR`) e inglês (`en_US`) já vêm prontos. Troque em `config.yml > idioma`. A
  Documentação e o Configurador mudam junto.
- **Cores e nome do servidor:** na página **Identidade visual** do Configurador, escolha uma paleta pronta ou as
  suas cores, o prefixo das mensagens e o logo do servidor.
- **Mensagens:** todas podem ser trocadas, com cores (`&a`, `&#FF8800`) ou formatação avançada (`<gradient:gold:yellow>`).

## 🔌 Compatibilidade

| | |
|---|---|
| **Servidor** | Paper e Purpur **1.21.1 até 26.4** e Folia **1.21.4 até 26.3** (o Folia não tem 1.21.1 nem 1.21.10, e a 26.4 dele ainda não saiu), um único `.jar` para todos (testado em 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3 e 26.4) |
| **Java** | 21 para o Minecraft 1.21.x · 25 para o 26.x |
| **LuckPerms** | opcional — pacotes de permissões com comando pronto e as tags (prefixos) nos apelidos e na lista de servidores |
| **PlaceholderAPI** | opcional — placeholders como `%cpessencial_nick%` e `%cpessencial_nome_real%` |
| **TAB** | opcional — o apelido do `/nick` aparece sozinho na lista do TAB |
| **Plugins de chat** | o apelido do `/nick` aparece em qualquer um, sem configurar nada neles; o módulo Chat (limpar, travar, chat lento) só ajuda, sem mudar o formato das mensagens |
| **Banco de dados** | opcional — SQLite, H2, MySQL, MariaDB, PostgreSQL ou MongoDB (vem desligado: os dados ficam em arquivos) |
| **Discord** | opcional — basta um bot criado no portal de desenvolvedores do Discord (o passo a passo está no `discord.yml`); não precisa de outro plugin |

> [!IMPORTANT]
> As **telas de senha** do login (módulo Autenticação) precisam do Paper **1.21.8 ou mais novo**. Nas versões
> anteriores, o login funciona com `/registrar` e `/login` no chat.

<a id="duvidas"></a>
## ❓ Perguntas frequentes

<details>
<summary><b>Funciona no Purpur e no Folia?</b></summary>

Sim, com o mesmo `.jar`: Purpur do 1.21.1 ao 26.4 e Folia do 1.21.4 ao 26.3 (o Folia não lançou 1.21.1 nem 1.21.10, e a 26.4 dele ainda não saiu).
No Folia, cada região do mundo roda numa thread separada, e o plugin faz cada tarefa na região certa.
</details>

<details>
<summary><b>O chat travado, o chat lento e o /silenciar funcionam com o meu plugin de chat?</b></summary>

Funcionam com qualquer plugin de chat, inclusive os que têm canais (`/g`, `/l`...): a mensagem bloqueada não chega
ao plugin de chat. Se o seu plugin usa outros comandos de canal, acrescente-os em `comandos-de-canal` no
`modulos/chat.yml`.
</details>

<details>
<summary><b>Como fico sabendo de uma versão nova?</b></summary>

O plugin procura na página de versões do GitHub ao ligar e a cada 6 horas, e avisa no console e no chat de quem tem
`cpessencial.atualizacoes` (os admins). A documentação e o configurador mostram um cartão com o botão **Atualizar**,
que abre a página da versão nova no GitHub. Se não houver versão nova, ele diz que você está na mais recente. Com `instalar-sozinho: true` em `config.yml > atualizacoes`, ele mesmo
baixa e instala a versão nova quando o servidor reinicia.
</details>

<details>
<summary><b>Dá para guardar os dados num banco de dados (MySQL...)?</b></summary>

Dá: em `config.yml > banco-de-dados` (ou na aba **Banco de dados** do Configurador) escolha SQLite, H2, MySQL, MariaDB,
PostgreSQL ou MongoDB. Vem desligado. Ao ligar, o que já estava na pasta `dados/` vai para o banco sozinho, e uma cópia
local continua sendo gravada. `/cpessencial banco` mostra se conectou.
</details>

<details>
<summary><b>Preciso do LuckPerms?</b></summary>

Não. Sem ele, os jogadores recebem o pacote **Jogador** e os OPs têm tudo. Com o LuckPerms (ou outro plugin de
permissões) você entrega os pacotes VIP, Moderador e Admin aos seus grupos.
</details>

<details>
<summary><b>Como mudo uma mensagem ou o nome de um comando?</b></summary>

Pelo **Configurador** (página de cada módulo, abas **Mensagens** e **Nomes dos comandos**) ou editando os
arquivos em `plugins/cpEssencial` e usando `/cpe recarregar`. Trocar o nome de um comando ou ligar/desligar um
módulo precisa reiniciar o servidor.
</details>

<details>
<summary><b>Não quero algum módulo. Como desligo?</b></summary>

No Configurador, página **Geral › Ligar/desligar módulos**, ou em `config.yml > modulos` (troque `true` por
`false`). Depois reinicie o servidor.
</details>

<details>
<summary><b>O Configurador não abre ou não conecta à pasta.</b></summary>

Use o **Google Chrome** ou o **Microsoft Edge** (outros navegadores não deixam a página gravar na pasta) e abra o
arquivo no computador onde o servidor está. Em hospedagens, use **Baixar alterações** e envie o arquivo para
`plugins/cpEssencial/editor/`.
</details>

<details>
<summary><b>O /nick não aparece no chat ou no TAB.</b></summary>

O apelido aparece sozinho em qualquer plugin de chat e no plugin TAB. Para outros plugins (scoreboard,
hologramas...), use o placeholder `%cpessencial_nick%` com o PlaceholderAPI.
</details>

<details>
<summary><b>Meu servidor está em offline-mode. Tem login?</b></summary>

Tem: ligue o módulo **Autenticação** (vem desligado). Ele pede senha antes de entrar, guarda a sessão por IP e
permite recuperar a senha por e-mail.
</details>

<details>
<summary><b>Como ligo o servidor ao Discord?</b></summary>

Ligue o módulo **Discord** (vem desligado). Crie um bot no portal de desenvolvedores do Discord, cole o token e os
IDs do servidor e dos canais no `discord.yml` (o passo a passo está no começo do arquivo e no guia do módulo na
Documentação) e reinicie. O chat passa a ir e voltar entre o jogo e o Discord, e os jogadores podem vincular a conta
com `/vincular`. O token é tratado como senha: nunca aparece no console nem nas páginas.
</details>

<details>
<summary><b>O plugin deixa o servidor mais lento?</b></summary>

Não deveria. O cpEssencial faz o trabalho pesado fora do tick do servidor, salva os arquivos em segundo plano e vem
com as opções mais pesadas em valores equilibrados. Se notar algo, abra um relato em
[Issues](https://github.com/zPorto/cpEssencial/issues).
</details>

## 💬 Suporte

Encontrou um problema ou tem uma sugestão? Abra um relato em
[**Issues**](https://github.com/zPorto/cpEssencial/issues), dizendo a versão do Paper, a versão do cpEssencial
(aparece no `/cpe`) e o que aconteceu.

---

<p align="center">
  <b>cpEssencial</b> — feito por <b>zPorto</b> · © 2026 zPorto. Todos os direitos reservados.<br>
  <sub>Desenvolvedor? Veja o <a href="README_DEV.md">README de desenvolvimento</a>.</sub>
</p>
