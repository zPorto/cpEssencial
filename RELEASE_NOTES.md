# cpEssencial 1.0-SNAPSHOT-b8

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Módulos | **atualizados:** Chat, Gestão, Punições, Cluster, Cadeia, Inventário, Autenticação, Discord, Warps e Geral | **21** |
> | Comandos | **+0** · **novos nomes:** `/ban-ip` e `/unban-ip` | **119** |
> | Permissões | **+1** (`cpessencial.atualizacoes`) | **164** |
> | Atualizações | **Novo:** aviso de versão nova (console, chat e páginas, com botão Atualizar), aviso de "versão mais recente" e instalação automática (opcional) pelo GitHub | — |
> | Documentação | **Nova página:** IDs do Minecraft (itens, blocos, mobs, encantamentos, efeitos e biomas) | — |
> | Arquivos de configuração | **Atualizados sozinhos:** `config.yml` (v5), `chat`, `gestao`, `punicoes`, `cluster`, `cadeia` e `inventario` (v2) | **22 arquivos** |
> | Compatibilidade | Sem mudanças | **Paper e Purpur 1.21.1 até 26.3 · Folia 1.21.4 até 26.3** |

Mudanças desde o **1.0-SNAPSHOT-b7**.

## Changelog

**Chat**
- Corrigido: `/travarchat`, `/chatlento` e o bloqueio de repetição não funcionavam com plugins de chat que mandam a mensagem por conta própria (como os que têm canais): a mensagem saía mesmo bloqueada. Agora o bloqueio vale com qualquer plugin de chat.
- Corrigido: o `/historicochat` ficava vazio com esses plugins de chat.
- Novo: os comandos de canal dos plugins de chat (ex.: `/g oi`, `/l oi`) contam como chat: chat travado, chat lento, repetição, `/silenciar` e `/historicochat` valem para eles. Lista em `comandos-de-canal` no `chat.yml`.

**Gestão**
- Corrigido: o `/silenciar` não impedia o jogador de falar quando o servidor usa um plugin de chat com canais. Agora bloqueia o chat, os comandos de canal e as mensagens privadas.
- Novo: no `/vanish`, o jogador se vê translúcido (na terceira pessoa e no boneco do inventário), além do aviso na tela (`vanish.translucido`). Só ele se vê assim: a equipe que vê invisíveis continua vendo o jogador normalmente. Funciona também com o plugin TAB.

**Punições**
- Corrigido: quem era banido estando online via só o motivo na tela de "Conexão perdida". Agora vê a tela completa: banido permanentemente ou temporariamente (até quando), o motivo e quem baniu.
- Novo: `/ban-ip` e `/unban-ip` como nomes do `/banip` e do `/unbanip`.
- Novo: `/unbanip` aceita o nick de um jogador e desbane os IPs banidos ligados a ele.

**Cluster**
- Novo: as folhas da árvore derrubada também quebram, para a muda nova crescer sem bloqueio. Os itens delas caem no chão, sem ir para o inventário (`arvores.quebrar-folhas`).
- Novo: som e partículas dos blocos que o Cluster quebra, para quem quebrou sentir o veio ou a árvore caindo (`efeitos`).

**Cadeia**
- Mudou: ao cumprir a pena ou ser solto, o jogador vai para o spawn. Para voltar ao lugar de antes da prisão, use `ao-soltar: voltar` (ou `ficar`, para continuar na cela).

**Inventário**
- Novo: os nomes de `/bancada`, `/bigorna`, `/encantamento`, `/rebolo`, `/cortador`, `/tear`, `/cartografia` e `/ferraria` aparecem no `inventario.yml` e no Configurador, para trocar ou desligar.
- Novo: `/item` e `/dar` aceitam o número antigo do item (ex.: `/item 35:14` = lã vermelha).

**Warps**
- Mudou: os portais de warp pesam menos no servidor. A física dos blocos (redstone, água, areia caindo) longe dos portais nem chega a ser conferida.

**Autenticação**
- Corrigido: com plugins de chat que mandam a mensagem por conta própria, quem ainda não tinha entrado na conta conseguia falar no chat.

**Discord**
- Mudou: mensagens bloqueadas pelo cpEssencial (silenciado, chat travado, sem login...) nunca vão para o Discord.

**Geral** (`config.yml`)
- Novo: aviso de versão nova do cpEssencial, no console e no chat de quem tem `cpessencial.atualizacoes`.
- Novo: na DOCUMENTACAO.html e no CONFIGURADOR.html, um cartão avisa da versão nova, com o botão **Atualizar**, que abre a página dela no GitHub (a estável ou a de teste, conforme `versoes`). O ✕ fecha o cartão até sair uma versão mais nova.
- Novo: sem versão nova, o plugin diz no console (e no chat de quem tem `cpessencial.atualizacoes`) que você está na versão mais recente, conforme `versoes` (só estáveis, ou estáveis e de teste).
- Novo: instalação automática (vem desligada): baixa a versão nova, confere o arquivo e troca o `.jar` quando o servidor reinicia.
- Novo: `/cpessencial` mostra a versão nova (ou que você está na mais recente) para quem recebe os avisos.
- Corrigido: no Windows, salvar um arquivo de dados às vezes dava erro ("Não foi possível salvar") quando o antivírus estava lendo o arquivo naquele instante. Agora o plugin tenta de novo por alguns milissegundos, fora do tick do servidor.

**Configurador**
- Mudou: no menu lateral, **Geral** (⚙) fica acima de **Identidade visual**.

**Documentação**
- Novo: página **IDs do Minecraft**, com busca por nome, ID ou número antigo. Clicar num cartão copia o ID.
- Novo: guia **Atualizações** na página Geral (avisos, `versoes`, instalação automática).

**Arquivos de configuração**
- `config.yml` na versão 5; `chat`, `gestao`, `punicoes`, `cluster`, `cadeia` e `inventario` na 2. Todos atualizados sozinhos.

## Chat com qualquer plugin de chat

Muitos plugins de chat (principalmente os que têm canais) apagam a mensagem original do jogador e mandam a deles, sem olhar se outro plugin já tinha bloqueado a mensagem. Por isso o chat travado, o chat lento e o `/silenciar` não funcionavam com eles.

Agora o cpEssencial decide uma vez, logo que o jogador manda a mensagem, e a mensagem bloqueada não chega a nenhum plugin de chat. O resto continua igual: o cpEssencial não muda o formato do chat.

- Os comandos de canal (`/g`, `/l`...) também passam pelos bloqueios. Usa outro plugin com outros comandos de canal? Acrescente-os em `comandos-de-canal` no `chat.yml`.
- O `/silenciar` bloqueia também os comandos de `silenciar.comandos-bloqueados` no `gestao.yml` (`/msg`, `/r`...).
- A equipe continua com os bypass de sempre: `cpessencial.chat.falar-travado` fala com o chat travado e `cpessencial.chat.bypass` ignora o chat lento.

## Atualizações

O plugin procura versões novas na página pública de versões do GitHub ao ligar o servidor e a cada 6 horas. Ele só lê a lista de versões: nada do seu servidor é enviado.

| Situação | Console | Chat (quem tem `cpessencial.atualizacoes`) | Documentação e Configurador |
|---|---|---|---|
| Saiu uma versão nova | Aviso com o link | Aviso com o link (ao entrar e na hora) | Cartão com o botão **Atualizar** |
| Você já está na mais recente | "Você está na versão mais recente" | O mesmo, ao entrar | Nada |

- O botão **Atualizar** abre a página da versão no GitHub: a estável ou a de teste, conforme `versoes`.
- Até agora, todas as versões publicadas são de teste (snapshots). Com o padrão `versoes: estaveis`, você só recebe "versão mais recente" até sair a primeira versão estável. Para ser avisado das versões de teste, use `versoes: todas`.

| Opção (`config.yml > atualizacoes`) | O que faz | Padrão |
|---|---|---|
| `procurar` | Procura versões novas. `false` = nunca acessa o GitHub. | `true` |
| `versoes` | `estaveis` = só as versões estáveis. `todas` = também as de teste (snapshots). | `estaveis` |
| `avisar-no-chat` | Avisa no chat, ao entrar, quem tem `cpessencial.atualizacoes`: versão nova ou "versão mais recente". | `true` |
| `instalar-sozinho` | Baixa a versão nova e troca o `.jar` quando o servidor reinicia. | `false` |

Com `instalar-sozinho: true`:

- O arquivo baixado é conferido pelo código SHA-256 que o GitHub publica e precisa ser o cpEssencial na versão anunciada.
- A troca acontece quando o servidor desliga ou reinicia: o `.jar` antigo é apagado e o novo entra no lugar. A versão nova vale a partir do próximo início.
- Trocar o `.jar` com o servidor ligado não é seguro, por isso a troca espera o desligamento.
- Se o Windows ou o antivírus estiver lendo o arquivo naquele instante, o plugin espera um pouco e tenta de novo.

## IDs do Minecraft

A página nova da documentação (menu **Guia → IDs do Minecraft**) lista tudo o que o servidor conhece, lido do próprio servidor. A lista sempre bate com a versão que você usa.

| Aba | Onde usar |
|---|---|
| Itens e blocos | `/item`, `/dar` e `/tiraritem`, e `/give`, `/setblock` e `/fill` do jogo |
| Mobs e entidades | `/summon` e os ovos de cada mob |
| Encantamentos | `/encantar` e `/enchant`, com o nível máximo normal |
| Efeitos | `/effect` e as poções do `/editaritem` |
| Biomas | `/locate biome` e `/fillbiome` |

- Cada cartão mostra o nome no jogo, o ID e o número antigo (até a 1.12), quando existe.
- A busca aceita nome, ID ou número (ex.: `35` mostra as lãs).

## Atualizando do b7

- Troque o `.jar` e reinicie. Os arquivos de configuração se atualizam sozinhos, com cópia dos antigos em `backups/`.
- **Cadeia:** quem estava com `ao-soltar: voltar` (o padrão antigo) passa para `spawn`. Se preferir o comportamento antigo, volte para `voltar`.
- **Punições:** `ban-ip` e `unban-ip` entram nas listas de nomes do `/banip` e do `/unbanip` (comandos que você desligou continuam desligados).
- **Chat:** a lista `comandos-de-canal` vem com `g`, `global`, `l`, `local` e `me`. Ajuste se o seu plugin de chat usa outros comandos.
- **Atualizações:** vem ligado procurar versões novas, só das estáveis. Para ser avisado também das versões de teste (como esta), use `versoes: todas` em `config.yml > atualizacoes`.
- **Vanish:** o efeito translúcido vem ligado. Para desligar, `vanish.translucido: false` no `gestao.yml`.
