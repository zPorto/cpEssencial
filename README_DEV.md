<p align="center"><img src="logo/cpessencial-escuro.png" alt="cpEssencial" width="560"></p>

# cpEssencial — README de desenvolvimento

> Este é o README **técnico**: como compilar, testar, a estrutura do código e todos os detalhes dos arquivos.
> A página de apresentação do plugin para quem vai usar (a que aparece no GitHub) é o [README.md](README.md).

**Comandos essenciais em português para servidores Minecraft, feitos para o Paper 1.21.1 até 26.4.**

Um plugin brasileiro e modular de comandos essenciais: teleporte, TPA e casas, spawn, tempo e clima, cura,
reparar, mensagens de entrada, saída e morte, warps com menu e portais, punições, cadeia, inventários, tempo de
jogo, apelidos, aliases de comandos, kits, inventário com ferramentas de itens para admins e login para servidores offline-mode. Cada módulo tem o próprio arquivo de configuração, com comandos, opções e
mensagens, e dá para ligar ou desligar cada um. O plugin cresce aos poucos, só com os comandos que
fazem falta.

**Versão atual: 1.0.1 · 21 módulos · 120 comandos · 165 permissões · 2 idiomas (pt_BR e en_US)**

> **Compatibilidade:** um único `.jar` para o **Paper 1.21.1 até 26.4**, verificado nas versões 1.21.1, 1.21.4,
> 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3 e 26.4. Precisa do Java que a sua versão do Paper pede (21 para a 1.21.x,
> 25 para a 26.x). Não funciona em Spigot nem em Bukkit.
>
> Diferenças entre versões: as **telas de senha** da Autenticação só existem no Paper **1.21.8+** (nas versões
> anteriores o login é feito com `/registrar` e `/login` no chat), e as propriedades `planar`, `encantabilidade` e
> `modelo` do `/editaritem` precisam do Minecraft **1.21.2+**.

## Destaques

- **Tudo em português:** comandos, mensagens e documentação.
- **Configuração organizada:** um `.yml` por módulo, com as seções `comandos`, `configuracoes` e `mensagens`.
- **Comandos renomeáveis:** troque o nome e crie apelidos para qualquer comando, sem mexer no código.
- **Pacotes de permissões prontos:** jogador, vip, moderador e admin — é só entregar cada pacote a um grupo do LuckPerms.
- **Documentação gerada sozinha:** o servidor cria um `DOCUMENTACAO.html` interativo com seus comandos, permissões, opções e mensagens.
- **Ajuda no jogo:** `/<modulo> ?` e `/cpessencial comandos` listam os comandos, com detalhes ao passar o mouse.
- **Textos coloridos:** aceita MiniMessage (`<gradient:gold:yellow>`) e os códigos clássicos (`&a`, `&#FF8800`).
- **Atualizações:** avisa de versões novas publicadas no GitHub (console, chat dos admins e um botão Atualizar na documentação e no configurador), diz quando você já está na mais recente e, se ligado, instala sozinho ao reiniciar (`config.yml > atualizacoes`).

## Instalar

1. Use um servidor **Paper 1.21.1 até 26.4** (Java 21 para a 1.21.x, Java 25 para a 26.x).
2. Baixe o `cpEssencial-x.y.z.jar` na página de [Releases](../../releases).
3. Coloque o arquivo na pasta `plugins` do servidor e reinicie.
4. Os arquivos de configuração e o `DOCUMENTACAO.html` são criados em `plugins/cpEssencial/`.
5. Entregue os pacotes de permissões prontos aos grupos do seu LuckPerms (veja a seção **Permissões**).

## Compilar

No topo do `build.ps1` há uma seção **CONFIGURAÇÃO**:

```powershell
$versao        = '1.0'   # versão do plugin
$modoSnapshot  = $true   # $true = SNAPSHOT (teste)   $false = LANÇAMENTO
$pastaServidor = ''      # opcional: copia o .jar para <pasta>\plugins a cada build
```

Depois é só rodar `.\build.ps1` (ou apertar F5 com o arquivo aberto no VS Code). Para mudar só uma vez,
sem editar o arquivo:

```powershell
.\build.ps1 -Snapshot                  # força SNAPSHOT: target\cpEssencial-1.0-SNAPSHOT-b1.jar, b2, b3...
.\build.ps1 -Release                   # força LANÇAMENTO: target\cpEssencial-1.0.jar
.\build.ps1 -Servidor "C:\meu-server"  # e já copia para C:\meu-server\plugins
.\build.ps1 -VerContagem               # mostra em que build SNAPSHOT a versão atual está
.\build.ps1 -Snapshot -ZerarContagem   # recomeça a contagem (a build gerada vira b1)
```

Use o modo SNAPSHOT enquanto faz pequenas mudanças: cada compilação soma +1 na build daquela versão, e o
número aparece no nome do `.jar` e no `/cpessencial` do jogo. A contagem fica em `build-snapshots.txt`
(uma linha por versão) e recomeça sozinha quando você muda a `$versao` no `build.ps1`. Na pasta `target`
ficam só os 5 snapshots mais recentes. Quando estiver pronto, mude para `$modoSnapshot = $false` (ou use `-Release`) para o lançamento.

Precisa só de um JDK 25+ (não usa Maven/Gradle; o `.jar` sai em Java 21). Os jars do Paper **não vêm no
repositório**: coloque na pasta `paper/` (baixe em papermc.io/downloads/paper) pelo menos o
`paper-1.21.1-xxx.jar` (base da compilação) e o `paper-1.21.8-xxx.jar` (telas da autenticação). Na primeira
vez o script prepara a API de cada versão (baixa o jar oficial da Mojang uma vez) em `.build/libs/<versão>`;
ao trocar um jar, apague a pasta daquela versão.

**Compatibilidade entre versões:**

- `src/main/java` é compilado contra o Paper **1.21.1** (a versão mais antiga suportada). O que só existe em
  versões novas passa por `core/Compat.java` (reflexão, com alternativa ou aviso quando não existe).
- `src/moderno/java` (telas de diálogo da autenticação) é compilado contra o Paper **1.21.8** e só é carregado
  nas versões que têm essas APIs.
- `.\build.ps1 -Verificar` compila contra **todas** as versões da pasta `paper/` e roda o
  `ferramentas/VerificarLigacoes.java`, que confere se cada classe, método e campo do Paper usado pelo `.jar`
  existe (e com o mesmo tipo) em cada versão — os erros que só apareceriam no jogo.
- **Purpur e Folia:** `.\ferramentas\baixar-jars.ps1` baixa (pela API do [mcjars.app](https://mcjars.app)) a build mais nova
  de cada versão suportada, para `purpur/` e `folia/` (fora do git, como a `paper/`), conferindo o tamanho e o hash
  (SHA-256 do PaperMC, MD5 do Purpur). `-Tipos` escolhe os servidores e `-Versoes` as versões; um tipo novo ganha a
  própria pasta e entra no `.gitignore` sozinho. O Purpur roda o mesmo código do Paper. Para o Folia (cada região do
  mundo numa thread), todo agendamento passa por `core/Agenda.java` (os agendadores por região do Paper, que no Paper
  rodam na thread do servidor), teletransportes são assíncronos e um comando que mexe em um jogador de outra região é
  refeito na thread dele. `plugin.yml` tem `folia-supported: true`.
- `.\ferramentas\testar-servidores.ps1 -AceitarEula` sobe um servidor de cada versão com o plugin, roda comandos
  pelo console e mostra os erros do plugin no log (`-AceitarEula` aceita a EULA do Minecraft nesses servidores).
  `-Tipo purpur` ou `-Tipo folia` usa os jars dessas pastas. Se um teste passar da meia-noite, o script lê também o
  pedaço do log que o servidor compactou (`logs/<data>-N.log.gz`).

**Atualizações (teste):** com `-Dcpessencial.atualizacoes.api=<endereço>` na linha do Java, o atualizador lê a lista de
versões desse endereço (no formato da API de releases do GitHub) em vez do GitHub. Serve para testar os avisos de
versão nova e de "versão mais recente" sem publicar nada; o download continua aceitando só endereços do GitHub.

**Desempenho:** com `-Dcpessencial.medir=true` na linha do Java do servidor (só para testes), o plugin registra no
log cada comando e trecho que passa de 1 ms (`[medir] /comando: X ms`) e, nos ticks acima de 10 ms, quanto desse
tick foi do cpEssencial. Desligado (o normal), não registra nada. Regras usadas no código: trabalho pesado fora do
tick (gravação de arquivos, páginas, Discord), o que precisa do tick dividido em partes de ~2 ms (recarregar,
Configurador, Documentação, menu de comandos), e o "primeiro uso" (classes do plugin, textos e itens) adiantado
numa thread à parte ao ligar (`core/Aquecimento.java`).

## READMEs

O projeto tem dois READMEs, e os dois são mantidos a cada versão:

- **`README.md`** — página de apresentação para quem vai **usar** o plugin (é o que o GitHub mostra): o que é,
  módulos, instalação passo a passo para iniciantes, comandos, permissões e perguntas frequentes. As capturas de
  tela ficam em `imagens/`.
- **`README_DEV.md`** — este arquivo, para quem **desenvolve**.

As partes do `README.md` que dependem do plugin (totais, módulos, comandos e permissões) ficam entre marcadores
`<!-- gerado:... -->` e são refeitas pelo `ferramentas/GerarReadme.java`, a partir do `DOCUMENTACAO.html` que o
plugin cria num servidor. Ele também atualiza a linha de totais deste arquivo. Depois de mudar comandos ou
permissões:

```powershell
.\build.ps1
.\ferramentas\testar-servidores.ps1 -AceitarEula -Versoes 26.4     # gera o DOCUMENTACAO.html num servidor de teste
java -cp ".build/libs/1.21.1/*" ferramentas/GerarReadme.java        # usa o DOCUMENTACAO.html mais novo de .build/servidores
```

O texto fora dos marcadores (introdução, instalação, perguntas frequentes) é escrito à mão: revise quando um
recurso novo mudar o jeito de usar o plugin.

## Arquivos de configuração

```
plugins/cpEssencial/
├─ config.yml            idioma, identidade visual (nome do servidor e cores), prefixo, módulos ligados
├─ pacotes.yml           pacotes de permissões: o que cada pacote libera
├─ modulos/
│  ├─ teleporte.yml      cada arquivo tem 2 partes:
│  ├─ tempo.yml            comandos:      nomes/apelidos (lista vazia = comando desligado)
│  ├─ cura.yml             configuracoes: opções do módulo
│  ├─ eventos.yml
│  ├─ warps.yml
│  ├─ punicoes.yml
│  ├─ inventario.yml
│  ├─ playtime.yml
│  ├─ entidades.yml
│  ├─ spawn.yml
│  ├─ cadeia.yml
│  ├─ gestao.yml
│  ├─ chat.yml
│  ├─ nick.yml
│  ├─ kits.yml
│  ├─ cluster.yml
│  ├─ vitrine.yml        textos da lista de servidores: MOTD e popup (a prévia 1:1 fica no Configurador)
│  ├─ autenticacao.yml
│  └─ discord.yml        bot do Discord: token (nunca aparece nas páginas), canais, formatos e vínculo de contas
├─ icones/               ícones da lista de servidores (PNG de qualquer tamanho; a Vitrine ajusta para 64x64)
├─ dados/                salvo pelo plugin (warps, casas, spawns, cadeia, apelidos, playtime...)
├─ bibliotecas/          drivers de banco de dados baixados (só com banco-de-dados ligado e mariadb, postgresql, h2 ou mongodb)
├─ editor/               usado pelo CONFIGURADOR.html (alterações, estado atual e backups)
├─ CONFIGURADOR.html     muda todas as opções sem editar os .yml (abra no navegador)
└─ DOCUMENTACAO.html     documentação interativa (abra no navegador)
```

**Versão dos arquivos** — o `config.yml` e cada `modulos/*.yml` têm `versao-do-arquivo: N` no topo. Ao instalar uma versão nova
do plugin, cada arquivo mais antigo que o do `.jar` (ou sem a chave) é atualizado sozinho:

- uma cópia do arquivo antigo é guardada em `backups/` (ex.: `backups/modulos_eventos.v0.yml`);
- as opções novas são acrescentadas com os comentários, sem mexer no que você mudou;
- itens que você apagou de listas que você mesmo cria (seções da /ajuda, cenas, aliases, formatos por grupo, períodos
  do /tempo, destinos de portais) não voltam;
- a versão nova é gravada no topo, e o console avisa o que mudou.

Para quem desenvolve: ao mudar um arquivo de configuração, aumente o `versao-do-arquivo` dele no `.jar`; se uma opção
mudou de nome ou de formato, registre uma migração com `VersaoArquivos.migracao(arquivo, versão, passo)`
(`core/VersaoArquivos.java`).

**Configurador (`CONFIGURADOR.html`)** — página para mudar opções, nomes de comandos, mensagens (com prévia
das cores) e pacotes de permissões sem abrir os `.yml`, com explicação de cada opção. Abra no Edge ou Chrome **no
mesmo PC do servidor**, clique em *Conectar à pasta* e escolha `plugins/cpEssencial`. As alterações são gravadas
em `editor/alteracoes.json` e o plugin as aplica sozinho em 1–2 s (ou quando o servidor ligar), mantendo os
comentários dos arquivos e guardando uma cópia em `editor/backup/`. Antes de salvar, se houver alterações sensíveis (desligar módulos ou o configurador, trocar o idioma, mexer em pacotes de permissões, renomear/desligar comandos, apagar itens, tirar proteções) ou 3 ou mais, abre uma revisão com cada alteração (antes → depois, com "desfazer") e as sensíveis precisam ser confirmadas uma a uma. Servidor hospedado: clique em
*Baixar alterações* e envie o arquivo para `plugins/cpEssencial/editor/`. Também cria, edita e apaga itens das
listas: pacotes de permissões, seções da /ajuda, aliases, formatos de entrada/saída e períodos do /tempo; warps e cenas do
tutorial podem ser editadas e apagadas (cenas também duplicadas), mas são criadas no jogo porque precisam de uma
posição. Só altera opções que já existem (ou itens dessas listas), conferindo o tipo de cada valor. Desative com
`configurador: false`.

O `DOCUMENTACAO.html` é uma página única que funciona offline: busca global, uma página por módulo
(guia "Como funciona", comandos com a explicação de cada parâmetro e exemplos prontos, permissões, opções com
valores atuais e mensagens com prévia das cores), tabela de permissões × pacotes, gerador de comandos do LuckPerms,
guia do configurador e um testador de formatação. Os textos de ajuda ficam em `src/main/resources/docs/ajuda.yml`. É recriada ao iniciar o servidor
e a cada `/cpessencial recarregar`, refletindo a configuração atual. O visual fica em
`src/main/resources/docs/template.html`. Desative com `gerar-documentacao: false` no `config.yml`.

**Seletor Documentação | Configurador** — no alto do menu lateral das duas páginas há dois botões para ir de uma
para a outra, com uma explicação curta de cada uma embaixo. Cada página dá um nome fixo à própria aba
(`cpessencial-documentacao` e `cpessencial-configurador`): o botão traz a aba da outra para a frente se ela já estiver
aberta (sem recarregar, então nada do que foi editado se perde) ou abre numa aba nova. Os navegadores só deixam uma
página achar uma aba que ela mesma abriu (ou que a abriu): se as duas forem abertas separadamente pela pasta, o
primeiro clique abre mais uma aba, e daí em diante elas se encontram.

## Idiomas e identidade visual

**Idiomas** — todas as mensagens ficam num arquivo só por idioma, separado por módulo:
`plugins/cpEssencial/idiomas/pt_BR.yml` (padrão) e `idiomas/en_US.yml` (inglês) já vêm prontos. Escolha em
`config.yml > idioma`. Para criar outro idioma, copie o `pt_BR.yml` com outro nome (ex.: `es_ES.yml`) e traduza;
o Configurador só oferece idiomas completos, e o que faltar usa o português. No Configurador e na documentação as
mensagens continuam aparecendo dentro de cada módulo — só as que vale a pena personalizar (avisos que o jogador vê
no dia a dia, anúncios de punição/cadeia, teleporte...), cada uma explicando qual comando a mostra e para quem.
Menus, botões, erros de validação e respostas de comandos de administração ficam na seção `interface:` do arquivo,
só para tradução. O arquivo do idioma traduz tudo o que o jogador vê: mensagens,
descrição e forma de usar de cada comando (`comandos:`), menus, nomes dos módulos e categorias, e os textos que ficam
nas opções, como telas de ban/kick, mensagens de entrada/saída e menu de warps (`opcoes:`). Um texto escrito no `.yml`
do módulo vale no lugar do idioma. O conteúdo que você cria (seções da /ajuda, cenas, warps, aliases) não muda com o
idioma. O `DOCUMENTACAO.html` e o `CONFIGURADOR.html` também saem no idioma escolhido (refeitos no
`/cpessencial recarregar`); em inglês, comandos que têm apelido em inglês aparecem com ele (`/casa` → `/home`) e os
outros continuam como são. Ao trocar de idioma, as mensagens que você personalizou vão junto para o novo idioma.

**Identidade visual** — em `config.yml > identidade-visual` ficam o nome do servidor (`{servidor}`, usado no
prefixo) e as cores do plugin por papel: `<primaria>`, `<secundaria>`, `<normal>`, `<suave>`, `<destaque>`,
`<sucesso>`, `<erro>` e `<info>`. As mensagens usam os papéis, então trocar uma cor muda todas as mensagens daquele
papel. A página **Identidade visual** do Configurador tem paletas prontas, modelos de prefixo, prévia ao vivo e uma
ferramenta para converter em massa as cores fixas (`<gold>`, `<red>`...) de mensagens personalizadas. Logo abaixo
dela fica o módulo **Vitrine** (lista de servidores), com a prévia 1:1 do MOTD, do ícone, da contagem e do popup. O nome do
plugin e o copyright continuam sempre no `/cpessencial`. O visual do CONFIGURADOR.html e do DOCUMENTACAO.html é
escolha de quem está vendo: no topo das páginas, o botão ◐ troca claro/escuro e a bolinha colorida troca a cor do
painel (cores rápidas ou qualquer outra), guardados naquele navegador.

**Logo** — o logo do cpEssencial (o cubo "CPE", em `logo/`) é o ícone de cima das páginas. Na Identidade visual do
Configurador dá para enviar o logo do seu servidor (o meio de uma imagem quadrada é usado), que fica em
`plugins/cpEssencial/logo.png`; apagando, o logo do cpEssencial volta (ele fica dentro das páginas e não pode ser
apagado).

**Console** — ao ligar, o plugin mostra um aviso colorido com a versão, se carregou sem erros (ou quantos problemas
houve), módulos, comandos, idioma, tempo de carregamento e o copyright. Na primeira vez (plugin recém-instalado) ele
pede para ler a documentação e fazer a configuração inicial no configurador; depois só lembra onde tirar dúvidas e
personalizar o visual. Os textos ficam em `idiomas/<idioma>.yml > nativo`.

**Variáveis** — a página *Variáveis das mensagens* da documentação lista, por módulo, cada `{variável}`, o que ela
mostra e onde aparece; no Configurador, as variáveis de cada mensagem aparecem embaixo dela (clique para inserir).

> Atualizando de uma versão antiga: as seções `mensagens:` dos `.yml` vão sozinhas para `idiomas/pt_BR.yml`.
> As mensagens que você personalizou são mantidas; as que estavam no padrão passam a usar o padrão novo, com as
> cores da identidade. O prefixo padrão antigo também é trocado pelo novo (com o nome do servidor).

Textos aceitam as cores da identidade, MiniMessage (`<green>`, `<gradient:red:gold>`, `<click:...>`) **e** códigos `&a`/`&#FF8800`.
`/cpessencial recarregar` aplica mudanças; ligar/desligar módulos ou renomear comandos exige reiniciar.

**Banco de dados** (`config.yml > banco-de-dados`, desligado por padrão): sqlite, h2, mysql, mariadb, postgresql ou
mongodb. Cada arquivo de `dados/` vira um registro (tabela `<prefixo>dados`: arquivo, conteúdo, atualizado); o plugin
lê tudo ao ligar (`core/Banco.java`), grava fora do tick junto com a cópia local (`ConfigArquivo`) e, na primeira vez,
envia o que já estava em `dados/`. sqlite e mysql usam o driver do Paper; os outros são baixados do Maven Central com
versão fixa e SHA-256 conferido. Sem conexão, segue com os arquivos locais. `/cpessencial banco` mostra o estado.

## Comandos

| Módulo | Comandos (apelidos) |
|---|---|
| Teleporte | `/tp <jogador> [alvo]`, `/tphere` (puxar, s), `/tpall`, `/tppos x y z [mundo]` (aceita `~`), `/tpa`, `/tpahere` (tpaqui), `/tpaceitar` (tpaccept), `/tpnegar` (tpdeny), `/tpacancelar`, `/tptoggle`, `/voltar` (back); casas: `/casa [nome\|cama]` (home), `/casas` (homes, abre o menu), `/sethome [nome]`, `/delhome <nome>` — limite de casas por permissão |
| Tempo | `/dia`, `/noite`, `/tempo <período\|HH:MM\|ticks\|congelar\|descongelar> [mundo\|todos]`, `/sol`, `/chuva`, `/tempestade` `[duração] [mundo\|todos]`, `/clima <tipo> [duração] [mundo]` |
| Cura | `/curar [jogador]` (heal), `/alimentar [jogador]` (comer, feed) |
| Mensagens de Eventos | `/msgeventos <ver\|definir\|testar\|ligar\|desligar> [entrada\|saida\|primeira-entrada\|mortes]` — mensagens de entrada e saída por grupo, boas-vindas e título; **mensagens de morte** por causa (com variações sorteadas, mensagens por mob, a arma de quem matou ao passar o mouse, quem vê, tela de morte, local da morte com botão de `/voltar` e sequências de abates) |
| Warps | `/warp [nome] [jogador]` (sem nome abre o menu), `/warps`, `/setwarp`, `/delwarp`, `/editwarp <warp> <nome\|icone\|descricao\|local\|privada\|renomear\|info>`; portais com `/portal`: `criar <warp\|comando> <destino> [nether\|agua] [jogador]` (item que transforma uma moldura em portal para uma warp ou para um comando de teleporte liberado, ex.: `/rtp` de outro plugin; miolo a partir de 1x2), `lista [warp\|comando]` (separados em portais de warps e de comandos, com botão [ir]), `remover [warp\|comando] [destino]` e `ir <portal>` |
| Punições | `/kick`, `/ban`, `/tempban <jogador> <tempo>`, `/unban`, `/banip <jogador\|ip>`, `/unbanip`, `/verban` — `-s` = silencioso |
| Cadeia | `/prender <jogador> [cela] [tempo] [motivo] [-s]` (jail), `/soltar` (unjail), `/presos [jogador]` (menu e histórico), `/celas` (menu), `/setcela`, `/delcela`, `/pena` — tempo que pode contar só online, restrições configuráveis, funciona com jogadores offline |
| Gestão | `/vanish [jogador]` (v, sumir), `/deus [jogador]` (god), `/voar [jogador]` (fly), `/velocidade <1-10\|padrao> [voo\|andar] [jogador]` (speed), `/modojogo <modo> [jogador]` (modo), `/silenciar <jogador> [tempo] [motivo]` (mute), `/dessilenciar` (unmute), `/visto <jogador>` (seen), `/info <jogador>` (whois), `/sudo <jogador> <comando\|c:mensagem>`, `/anunciar <mensagem>` (broadcast, bc), `/expulsartodos [motivo]` (kickall), `/perto [raio]` (near), `/posicao [jogador]` (getpos, coords), `/apagarfogo [jogador]` (ext), `/queimar <jogador> [segundos]` (burn), `/relampago [jogador]` (smite, raio) — comandos da equipe para cuidar dos jogadores; quem está invisível some da lista, do TAB e da lista de servidores, entra e sai sem aviso e não é alvo de mobs; silenciar bloqueia também comandos como `/msg` |
| Spawn | `/spawn [jogador]`, `/setspawn [principal\|primeira-entrada\|pacote]`, `/delspawn`, `/spawns` (menu) — spawn de novatos e por pacote de permissões, ao entrar, ao renascer e resgate do void |
| Nick | `/nick [jogador] <apelido\|off>` (apelido), `/nomereal <apelido>` (realname), `/nicks` (menu) — apelido no chat e no TAB, cores, hex, formatação, mágico e gradiente por permissão (até cor por cor), "só mudar as cores do próprio nome", prefixo de apelido, regras contra nomes falsos e proibidos (com expressões regulares), tag do LuckPerms opcional, nome real para quem está invisível e o apelido valendo nos comandos (`/tp Pedrinho`). Funciona com qualquer plugin de chat e de TAB: o apelido aparece sozinho em qualquer plugin de chat (mesmo nos que escrevem o nome da conta, sem configurar nada neles), integração direta com o plugin TAB e placeholders do PlaceholderAPI (`%cpessencial_nick%`, `%cpessencial_nick_sem_cor%`, `%cpessencial_tem_nick%`, `%cpessencial_nome_real%`...) |
| Chat | `/limparchat [todos]`, `/travarchat [motivo]`, `/chatlento <tempo\|desligar>`, `/espiarcomandos`, `/historicochat <jogador> [quantidade]` — organiza e acompanha o chat **sem mudar o formato** das mensagens (funciona com qualquer plugin de chat): só cancela mensagens bem no começo (chat travado, lento, repetição), guarda as últimas mensagens na memória e esconde comandos de senha de quem espia. Nomes só em português, para não brigar com os comandos de plugins de chat |
| Inventário | `/invsee`, `/endersee`, `/ec`, `/limpar [jogador]` (clear, ci), `/reparar [todos]` (repair, fix; `todos` inclui a armadura vestida), `/lixeira` (lixo, disposal, trash: apaga o que for colocado nela); ferramentas de itens para admins: `/dar <jogador\|todos> <item> [qtd]` (give), `/item <item> [qtd]` (i) — aceitam a sintaxe com componentes do Minecraft —, `/encantar` (enchant), `/renomear` (rename), `/lore`, `/editaritem <propriedade> [valor]` (itemedit: todas as propriedades do item), `/tiraritem`; containers virtuais (abrem sem o bloco, `[jogador]` para abrir para outro): `/bancada` (workbench, wb, craft), `/bigorna` (anvil), `/encantamento`, `/rebolo` (grindstone), `/cortador` (stonecutter), `/tear` (loom), `/cartografia`, `/ferraria` (smithingtable) |
| Playtime | `/playtime [jogador\|top]` (tempodejogo, pt) |
| Aliases | `/aliases [lista\|criar\|editar\|remover\|forcar\|verificar\|info]` (atalhos) — atalhos para qualquer comando do servidor, com abreviações (`abreviacoes`: `"1, c -> creative"` faz `/gmo c` = `/gmo creative`), editáveis no arquivo, no Configurador e com `/aliases editar`; o `/gm` → `/gamemode` (aceita `0`-`3`, `s`, `c`, `a`, `sp`) é nativo: exemplo fixo, não pode ser alterado nem removido |
| Cluster | `/cluster [ligar\|desligar]` — menu onde cada jogador liga/desliga, escolhe os grupos e como ativa (em pé, agachado ou sempre). Quebre um bloco com a ferramenta certa e o grupo inteiro quebra junto: **veios de minério**, **árvores inteiras** (só naturais, com replantio e mudas protegidas) e grupos que você criar (blocos e ferramentas por nome ou tag), com limite, Fortuna/Toque Suave, durabilidade com proteção da ferramenta, itens e experiência direto para o jogador |
| Entidades | `/remover <tipo> [raio\|mundo\|todos]` (eliminar, killall) — remove mobs, hostis, passivos, domesticados, nomeados, itens no chão, xp, flechas, barcos, carrinhos, `tudo` ou um mob pelo nome (`zombie`); protege pets, mobs com nome, presos na corda e aldeões |
| Tutorial e Ajuda | `/ajuda [secao\|pagina]` — menu (cada item uma seção: descrição no chat + título na tela) ou só texto (índice clicável, tudo ou páginas); `/tutorial` — passeio guiado com câmera pelas cenas configuradas (`/tutorial cena adicionar\|posicionar\|remover\|ir\|lista`, `/tutorial fim definir\|voltar`, `/tutorial iniciar <jogador>`); `/pulartutorial` (skiptutorial) |
| Kits | `/kit [kit] [jogador]` (sem kit abre o menu), `/kits`, `/criarkit <nome>` e `/editarkit <kit> [campo] [valor]` (editor dentro do jogo: os itens colocados viram o kit), `/delkit` — permissão por kit (`cpessencial.kits.kit.<nome>`), tempo de espera, uso único e kit da primeira entrada |
| Vitrine | `/vitrine` (motd), `/manutencao [ligar\|desligar]` (maintenance) — como o servidor aparece na **lista de servidores**: vários MOTDs (sorteados ou em ordem, para todos, conhecidos ou visitantes), centralização automática, `{jogador}` de quem já entrou por aquele IP, ícones de qualquer tamanho, contagem com máximo fixo ou +1, escondida ou com texto no lugar e `{contagem}` até uma data; **popup da contagem** (ao passar o mouse): por padrão um texto (cabeçalho, corpo e rodapé) com variáveis do servidor (`{online}`, `{max}`, `{equipe}`, `{versao}`, `{data}`, `{hora}`, `{contagem-regressiva}`); opcionalmente a lista de quem está online no lugar do corpo, com apelido, tag do LuckPerms, limite e ordem por grupo, sem os invisíveis e com linhas para servidor vazio; **manutenção** com MOTD, ícone, popup e tela próprios. Prévia 1:1 no Configurador |
| Discord | `/discord` (link de convite), `/vincular` (link), `/desvincular [jogador]` (unlink) — vem **desligado**; bot próprio (Gateway e REST do Discord, fora da thread principal, com fila e limites de envio e reconexão com retomada): chat dos dois lados (webhook com nome e cabeça do jogador, sem marcar `@everyone`/cargos; do Discord para o jogo sem cores, cliques nem comandos), entradas, saídas, mortes, conquistas e anúncios por canal, status do bot, comandos no Discord (`/lista`, `/vincular`, `/desvincular`, `/executar` por cargo, com comandos bloqueados), cópia do console com IPs escondidos (e comandos pelo canal, por cargo) e vínculo de contas por código (cargo de vinculado, apelido, permissão → cargo e cargo → grupo, exigir vínculo para entrar) |
| Autenticação | `/registrar`, `/login`, `/trocarsenha`, `/email`, `/recuperarsenha`, `/logout`, `/contas` (admins) — vem **desligado**; tela de senha antes de entrar (ou, no modo `no-jogo`, só comandos com o jogador travado), sessão por IP e recuperação por e-mail (SMTP) |
| Admin | `/cpessencial` (cpe) mostra a versão, uma descrição e os argumentos que você pode usar: `comandos [modulo]`, e para admins `recarregar`, `modulos`, `pacotes` |

**Lista de comandos:** `/cpessencial comandos` mostra só os comandos que o jogador tem permissão de usar. Por padrão
abre um **menu** (baú) com um item por módulo, separados por categoria (Jogador, Mundo, Moderação, Servidor e Identidade visual): cada categoria numa linha própria, com o vidro colorido dela na primeira coluna e os módulos ao lado; o menu cresce até 6 linhas e, se ainda não couber, ganha páginas com setas. Clicar num módulo fecha o menu e mostra os comandos dele no chat.
Com `lista-de-comandos.formato: chat` todos os módulos aparecem direto no chat,
separados por módulo e em páginas só quando não cabe no chat aberto com a tecla T (`lista-de-comandos.linhas-do-chat`, padrão 20, com botões [« Anterior] [Próxima »]; vale também para `/<comando> ?`); `/cpessencial comandos <modulo> [página]` filtra um só. Comandos com partes de admin aparecem só com
a parte permitida (jogador vê `/tutorial [pular]`, admin vê também `/tutorial cena ...`). Passar o mouse num comando
mostra descrição, apelidos, permissão e o menor pacote que libera; clicar já digita o comando. Em `config.yml > lista-de-comandos`: `formato` (`menu` ou `chat`),
`quem-pode-usar` (`todos`, `permissao` = só quem tem `cpessencial.comandos`, ou `admins`) e `ocultar` (comandos que
nunca aparecem na lista para quem não é admin). OPs têm todas as permissões e veem tudo.

**Ajuda por módulo:** `/<modulo> ?` lista só os comandos daquele módulo que o jogador pode usar
(ex.: `/teleporte ?`, `/punicoes ?`, `/cura ?`, `/inventario ?`). Qualquer comando seguido de `?` também
funciona (`/tpa ?`, `/warps ?`). O nome é fixo (não aparece nos arquivos nem no Configurador), e `/cpessencial <modulo>` mostra a mesma lista; em `/cpessencial modulos`, clicar num módulo ligado também.

O nome principal de um comando substitui o comando do Minecraft de mesmo nome (`/tp`, `/kick`, `/ban`).
O original continua disponível como `/minecraft:tp` etc.

## Permissões

Padrão: `cpessencial.<modulo>.<acao>`, com `.outros` para agir em outro jogador e `cpessencial.<modulo>.*` para o módulo inteiro.

**Pacotes de permissões (`pacotes.yml`)** — um pacote é um *kit pronto* de permissões do cpEssencial e vira
uma permissão só: `cpessencial.pacote.<nome>`. Não é um módulo e não cria grupos de jogadores: quem coloca
jogadores em grupos é o seu plugin de permissões. Você só entrega o pacote a um grupo dele
(ex.: `/lp group vip permission set cpessencial.pacote.vip true`).

Em `plugins/cpEssencial/pacotes.yml` (ou no Configurador) você escolhe o que cada pacote libera, quais outros
pacotes ele inclui (`herda`), quem o recebe sem você dar (`padrao: todos | op | ninguem`), pode retirar permissões
incluídas (`"-cpessencial.inventario.reparar"`), renomear, apagar e criar pacotes, e dizer qual grupo do seu servidor recebe
cada um (`grupo-no-servidor`). Só são aceitas permissões do próprio cpEssencial. Depois de editar, use
`/cpessencial recarregar`; `/cpessencial pacotes` mostra os pacotes, os avisos de erro no arquivo e o comando pronto do
LuckPerms para cada um.

> Atualizando de uma versão antiga: o `grupos.yml` vira `pacotes.yml` sozinho, sem perder nada, e as permissões
> antigas `cpessencial.grupo.<nome>` continuam funcionando.

Os pacotes que vêm de padrão (cada um inclui o anterior):

| Permissão | Para quem | Libera |
|---|---|---|
| `cpessencial.pacote.jogador` | todos (padrão) | tpa, tpahere, tpaceitar, tptoggle, casas (1), spawn, warps, playtime, /pena, /nomereal, /kit (kit inicial), /trocarsenha e /email |
| `cpessencial.pacote.vip` | VIPs | + curar, alimentar, reparar (mão), /ec, 3 casas, /nick com cores |
| `cpessencial.pacote.moderador` | moderadores | + tp/tphere/tppos, /voltar (também após morrer), curar/alimentar outros, reparar todos, kick, tempban, verban, ver inventários, prender/soltar, 5 casas, sem cooldown/espera |
| `cpessencial.pacote.admin` | OPs (padrão) | tudo (`cpessencial.*`) |

Permissões especiais: `cpessencial.bypass.cooldown`, `cpessencial.bypass.espera`, `cpessencial.punicoes.imune`,
`cpessencial.inventario.imune`, `cpessencial.warps.warp.<nome>` (warps privadas) e
`cpessencial.eventos.silencioso` (entra, sai e morre sem aviso — não vem em nenhum pacote; cuidado ao dar `cpessencial.*` por
LuckPerms, que expande curingas). A lista completa está em `src/main/resources/plugin.yml`.

## Estrutura do código

```
br.com.cpessencial
├─ CpEssencial            classe principal (carrega módulos e registra comandos)
├─ core/                  base reutilizável: Modulo, Comando, Ctx, Texto, Permissoes, Tempo...
│  ├─ BloqueioChat        bloqueios do chat (silenciados, chat travado/lento, sem login, presos) que valem com
│  │                      qualquer plugin de chat: decide no evento antigo e embrulha os ouvintes que ignoram cancelamento
│  ├─ Atualizador         procura versões novas nas releases públicas do GitHub; instalar-sozinho troca o .jar ao desligar
│  └─ IdsAntigos          tabela dos IDs numéricos antigos (até a 1.12), em resources/docs/ids-antigos.txt
└─ modulos/<modulo>/      um pacote por módulo
```

Para criar um módulo novo: estenda `Modulo`, registre os comandos em `registrarComandos()` com
`comando(id, permissão, uso, executor, apelidos...)`, crie `src/main/resources/modulos/<id>.yml`,
adicione a linha em `config.yml > modulos` e chame `adicionar(...)` em `CpEssencial.onEnable()`.

## Licença

cpEssencial — feito por **zPorto**. © 2026 zPorto. Todos os direitos reservados.
