# cpEssencial 1.0-SNAPSHOT-b7

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Módulos | **5 novos** (Gestão, Chat, Vitrine, Discord e Cluster, que substitui o Árvores) · **atualizados:** Aliases, Nick, Inventário, Entidades, Mensagens de Eventos e Geral | **21** |
> | Comandos | **+36** | **119** |
> | Permissões | **+62** | **163** |
> | Banco de dados | **Novo:** SQLite, H2, MySQL, MariaDB, PostgreSQL ou MongoDB (vem desligado) | — |
> | Integrações | **Novas:** LuckPerms, PlaceholderAPI e TAB (todas opcionais) | — |
> | Arquivos de configuração | **+5** (`gestao`, `chat`, `vitrine`, `discord`, `cluster`) · **−1** (`arvores`, levado para o `cluster`) | **22 arquivos** |
> | Compatibilidade | **Novo:** Purpur e Folia, no mesmo `.jar` | **Paper e Purpur 1.21.1 até 26.3 · Folia 1.21.4 até 26.3** |

Mudanças desde o **1.0-SNAPSHOT-b6**.

## Changelog

**Gestão** <sub>(novo)</sub>
- Novo: `/vanish`, `/deus`, `/voar`, `/velocidade` e `/modojogo`, para você ou para outro jogador.
- Novo: `/silenciar` (com tempo e motivo) e `/dessilenciar`.
- Novo: `/visto`, `/info`, `/perto` e `/posicao` para acompanhar os jogadores.
- Novo: `/sudo`, `/anunciar`, `/expulsartodos`, `/apagarfogo`, `/queimar` e `/relampago`.
- Novo: quem está invisível não aparece na lista, entra e sai sem aviso e não conta no `{equipe}`.

**Chat** <sub>(novo)</sub>
- Novo: `/limparchat` (o seu chat ou o de todos), `/travarchat`, `/chatlento`, `/espiarcomandos` e `/historicochat`.
- Novo: bloqueio de mensagem repetida (vem desligado).
- Não muda o formato das mensagens: funciona junto com qualquer plugin de chat.

**Vitrine** <sub>(novo)</sub>
- Novo: vários MOTDs (sorteados ou em ordem), centralizados sozinhos, com ícone próprio e para quem já entrou ou para visitantes.
- Novo: contagem de jogadores personalizada e popup ao passar o mouse na contagem (texto livre ou lista de jogadores com apelidos, tags e ordem por grupo).
- Novo: contagem regressiva para uma data (`{contagem-regressiva}`).
- Novo: modo manutenção com `/manutencao`, com lista de quem pode entrar.
- Novo: `/vitrine` abre um menu com a prévia de tudo; no Configurador, a prévia é igual à lista de servidores do Minecraft.

**Discord** <sub>(novo, vem desligado)</sub>
- Novo: chat do jogo e do Discord nos dois sentidos, com a cabeça do jogador.
- Novo: entradas, saídas, mortes e conquistas no Discord, e o status do bot.
- Novo: comandos no Discord (`/lista`, `/vincular`, `/executar`) e uma cópia do console.
- Novo: vínculo de contas com `/vincular` e `/desvincular`, com cargos do Discord e grupos do Minecraft.
- O token do bot nunca aparece no console nem nas páginas.

**Cluster** <sub>(substitui o Árvores)</sub>
- Novo: quebra um veio de minério inteiro de uma vez, além da árvore inteira.
- Novo: grupos de blocos configuráveis, cada um com suas ferramentas, limite e permissão.
- Novo: `/cluster` abre um menu em que cada jogador liga/desliga, escolhe os grupos e como ativa (em pé, agachado ou sempre).
- Mudou: o módulo Árvores virou o Cluster. As opções, as mudas protegidas e as permissões antigas passam sozinhas para o nome novo.

**Aliases**
- Novo: `/aliases editar` muda um atalho no jogo (comando, descrição, permissão e abreviações).
- Novo: abreviações, palavras curtas que o jogador digita no lugar de uma maior. Ex.: com `c -> creative`, `/gmo c` funciona como `/gmo creative`.
- Novo: o `/gm` vem com o plugin como exemplo e não pode ser alterado nem removido.
- Novo: todo atalho fica com todos os campos no arquivo e no Configurador, mesmo os vazios, incluindo os criados no jogo.
- Mudou: a lista `trocar-primeiro-argumento` passou a se chamar `abreviacoes` (o arquivo é atualizado sozinho).

**Nick**
- Mudou: `/nick <jogador> <apelido>` para mudar o apelido de outro jogador (antes era `/nick <apelido> <jogador>`).
- Novo: o apelido aparece em qualquer plugin de chat e na lista do plugin TAB, sem configurar nada neles.
- Novo: placeholders `%cpessencial_nick%`, `%cpessencial_nick_sem_cor%`, `%cpessencial_nome_real%` e outros (com o PlaceholderAPI).
- Novo: tag do LuckPerms junto do apelido (opcional).
- Novo: os comandos que pedem um jogador também o acham pelo apelido (ex.: `/tp Pedrinho`).
- Novo: permissões por cor e por formatação, cores hex, letras embaralhadas, `so-cores` (só as cores do próprio nome) e `sem-prefixo`.
- Novo: palavras proibidas aceitam expressões regulares (`regex:`), e dá para escolher se as cores contam no tamanho.
- Novo: quem está invisível aparece com o nome real (o apelido não denuncia quem está escondido).
- Novo: `/nomereal` aceita só um pedaço do apelido.

**Inventário**
- Novo: `/bancada`, `/bigorna`, `/encantamento`, `/rebolo`, `/cortador`, `/tear`, `/cartografia` e `/ferraria` abrem a mesa em qualquer lugar, para você ou para outro jogador.

**Entidades**
- Novo: `/killall` sem nada remove os mobs.

**Mensagens de Eventos**
- Novo: quem está invisível entra e sai sem aviso.
- Novo: as mensagens de morte também vão para o Discord.

**Geral** (`/cpessencial`)
- Novo: `/cpe <modulo>` mostra os comandos de um módulo; em `/cpe modulos`, clicar num módulo faz o mesmo.
- Novo: `/cpe banco` mostra se o banco de dados está conectado.
- Novo: `/cpe paginas`, `/cpe configurador` e `/cpe documentacao` mostram links para abrir as páginas no navegador ou copiar o endereço.
- Novo: o menu do `/cpe comandos` mostra uma linha por categoria, com os módulos dela.
- Mudou: a lista de comandos de cada módulo (`/<modulo> ?`) tem nome fixo; a opção `ajuda` saiu dos arquivos dos módulos.

**Banco de dados** <sub>(novo)</sub>
- Novo: os dados do plugin (warps, casas, kits, contas, tempo de jogo...) podem ir para SQLite, H2, MySQL, MariaDB, PostgreSQL ou MongoDB.
- Novo: seção `banco-de-dados` no `config.yml` e aba **Banco de dados** no Configurador.

**Configurador**
- Novo: menu lateral novo, que se adapta ao celular, tem grupos que abrem e fecham, largura ajustável e modo compacto.
- Novo: botão **⟳ Atualizar dados** traz o que mudou por comandos no jogo (ex.: um atalho criado com `/aliases criar`). O plugin também atualiza as páginas sozinho alguns segundos depois desses comandos.
- Novo: as listas (atalhos, warps, cenas, formatos por grupo, grupos do Cluster) mostram todos os campos possíveis, mesmo os vazios.
- Novo: senhas e tokens podem ser trocados pelo Configurador, mas nunca aparecem.
- Novo: a Vitrine fica em Identidade visual, com a prévia da lista de servidores.
- Corrigido: com o banco de dados ligado, as mudanças em warps feitas pelo Configurador se perdiam ao recarregar.

**Documentação**
- Novo: o mesmo menu lateral novo do Configurador, com o botão **⟳ Atualizar dados** e a data dos dados.
- Novo: páginas dos módulos novos e das opções novas, em português e inglês.

**Compatibilidade**
- Novo: Purpur (1.21.1 até 26.3) e Folia (1.21.4 até 26.3), com o mesmo `.jar` do Paper.
- Novo: integração opcional com LuckPerms, PlaceholderAPI e TAB.

**Arquivos de configuração**
- `config.yml` na versão 4, `aliases.yml` na 3, `nick.yml` na 3 e `vitrine.yml` na 2, todos atualizados sozinhos.
- Os comentários das opções de escolha explicam cada valor (ex.: `todos`, `staff` e `ninguem`).

**Desempenho e estabilidade**
- Correção de bugs e melhoria de performance.
- Melhorias de estabilidade.
- Menos trabalho na thread principal do servidor ao ligar, recarregar, salvar e gerar as páginas.

## Banco de dados

Vem **desligado**: os dados continuam nos arquivos da pasta `dados/`, o suficiente para a maioria dos servidores. Para ligar, use a aba **Banco de dados** do Configurador ou a seção `banco-de-dados` do `config.yml` e reinicie o servidor.

| Tipo | O que precisa |
|---|---|
| `sqlite` ou `h2` | Nada: o banco é um arquivo na pasta do plugin. |
| `mysql`, `mariadb`, `postgresql` ou `mongodb` | Endereço, porta, nome do banco, usuário e senha (ou um endereço completo em `uri`). |

- Na primeira vez, o que já está em `dados/` vai sozinho para o banco.
- O plugin grava no banco fora do tick, e a cópia em `dados/` continua sendo gravada. Se o banco cair, nada se perde.
- Vários servidores no mesmo banco: use um `prefixo-das-tabelas` para cada um (ex.: `lobby_` e `survival_`).
- Os drivers que não vêm no Paper são baixados do Maven Central na primeira vez, conferidos pelo SHA-256.
- `/cpe banco` mostra se está conectado.

## Abrir as páginas pelo jogo

`/cpe configurador` e `/cpe documentacao` mostram um link com dois botões:

- **[Abrir no navegador]:** o servidor abre a página no navegador do computador onde ele roda. Funciona quando você joga no mesmo computador do servidor.
- **[Copiar endereço]:** copia o endereço da página para colar no navegador.

O Minecraft não abre arquivos do computador direto pelo chat, só endereços da internet. Por isso o botão Abrir pede ao servidor para abrir o navegador.

## Atualizando do b6

- Troque o `.jar` e reinicie. Os arquivos de configuração se atualizam sozinhos, com cópia dos antigos em `backups/`.
- **Módulos novos:** Gestão, Chat e Cluster vêm ligados. A Vitrine vem desligada em servidores que já existiam, para não trocar o seu MOTD sem você pedir. O Discord vem desligado (precisa de um bot). Ligue ou desligue em `config.yml > modulos` ou no Configurador.
- **Árvores → Cluster:** as suas opções, as mudas protegidas, o liga/desliga e os pacotes de permissões passam sozinhos para o Cluster. As permissões `cpessencial.arvores.*` continuam valendo.
- **`/nick` de outro jogador:** agora é `/nick <jogador> <apelido>`.
- **Aliases:** `trocar-primeiro-argumento` vira `abreviacoes`. No jogo, use `/aliases editar <atalho> abreviacao <curta> <completa>`; o `trocar` antigo continua aceito.
