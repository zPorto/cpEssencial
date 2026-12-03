# cpEssencial 1.0

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Versão | **Primeira versão estável** (sai das versões de teste) | — |
> | Módulos | **revisados:** Geral, Teleporte, Cadeia, Entidades e Autenticação | **21** |
> | Comandos | **+0** | **119** |
> | Permissões | **+0** | **164** |
> | Documentação e Configurador | Layout revisado: textos que quebravam fora do lugar, contagens e telas menores | — |
> | Arquivos de configuração | Sem mudanças de estrutura. Textos padrão revisados são atualizados sozinhos | **22 arquivos** |
> | Compatibilidade | Testado nesta versão em todas as versões suportadas | **Paper e Purpur 1.21.1 até 26.3 · Folia 1.21.4 até 26.3** |

Mudanças desde o **1.0-SNAPSHOT-b8**.

## Changelog

**Geral**
- Corrigido: `/cpessencial comandos` e o menu de comandos contavam cada forma de uso como um comando (ex.: 167 em vez de 116). Agora cada comando conta uma vez, igual à Documentação.
- Mudou: em `/cpessencial modulos`, a linha de cada módulo diz "comandos: 1" em vez de "1 comandos".

**Teleporte**
- Mudou: ao apagar a própria casa, a mensagem é "Casa base apagada." (antes dizia "Casa base de Steve apagada." para o próprio Steve).

**Cadeia**
- Corrigido: quem usava `/soltar` (ou soltava pelo menu `/presos`) recebia duas mensagens: o anúncio e a confirmação. Agora a confirmação só aparece quando o anúncio não chega até essa pessoa.

**Entidades**
- Mudou: "Nenhum(a) mobs hostis para remover" virou "Não há mobs hostis para remover".

**Autenticação**
- Mudou: textos sobre servidores em offline-mode revisados no `autenticacao.yml`, no `config.yml` e na Documentação.

**Documentação**
- Corrigido: o cartão "documentação gerada em" quebrava a data em duas linhas. Agora o dia fica no número e a hora na legenda.
- Corrigido: o início dizia 164 permissões e o menu e a tabela diziam 167. Agora todos dizem 164, e a tabela mostra à parte os 3 modelos com `<nome>` (ex.: `cpessencial.warps.warp.<nome>`).
- Corrigido: em **IDs do Minecraft**, o ID quebrava no meio da palavra (`acacia_hanging_sig` / `n`). Agora quebra só depois de `:` e `_`.
- Corrigido: em **Variáveis**, os nomes das mensagens em "Onde aparece" quebravam no hífen. Agora cada nome fica inteiro.
- Mudou: no topo do menu aparece só a versão (antes ficava cortado em "Documentação v...").
- Mudou: em telas menores, os cartões do início ficam 2 por linha, sem apertar o texto.

**Configurador**
- Corrigido: os títulos das opções apareciam sem acento e com siglas minúsculas ("Nome padrao", "Tpa", "Titulo", "Motd"). Agora aparecem escritos certo ("Nome padrão", "TPA", "Título", "MOTD").
- Corrigido: a página **Pacotes de permissões** citava o botão "+ Novo pacote", mas o botão se chama "+ Adicionar pacote".
- Mudou: na página **Pacotes de permissões**, a mesma explicação aparecia 4 vezes. Agora cada texto diz uma coisa só.
- Corrigido: em telas menores, a prévia da **Vitrine** em 2x cortava o popup. Agora ela começa em 1x quando não cabe (dá para trocar a escala na hora).

**README**
- Mudou: o botão **Baixar** e o passo 1 da instalação levam direto à versão estável mais recente.
- Mudou: prints do Configurador e da Documentação maiores, junto das partes que falam deles.

**Ferramentas de desenvolvimento**
- `ferramentas/testar-servidores.ps1` também acha o Java instalado pelo Eclipse Adoptium.

## Testes desta versão

| Teste | Resultado |
|---|---|
| Compatibilidade do `.jar` com a API de cada versão (`build.ps1 -Verificar`) | Paper 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2 e 26.3: nenhum problema |
| Servidor ligado + comandos de todos os módulos pelo console | 22 servidores (Paper 8, Purpur 8, Folia 6): plugin carregou em todos, nenhum erro |
| Comandos dentro do jogo (jogador comum e admin, todos os módulos) | Nenhum erro. Permissões, menus, TPA, cadeia, punições, chat travado/lento e silenciar funcionando |
| Atualização do 1.0-SNAPSHOT-b8 para o 1.0 | Configurações mantidas, textos padrão revisados atualizados sozinhos |
| Carga com 40 jogadores andando, falando e usando comandos | Servidor em ~6,6 ms por tick (o limite é 50 ms). O custo do cpEssencial ficou abaixo do que o teste consegue medir |

As versões 1.21.1 e 1.21.4 avisam no console que não têm as telas de senha da Autenticação (precisam do Paper 1.21.8 ou mais novo). Nelas, o login é feito pelo chat com `/registrar` e `/login`. Esse aviso é esperado.

## Atualizando de uma versão de teste (snapshot)

- Troque o `.jar` e reinicie. Os arquivos de configuração e os textos padrão se atualizam sozinhos, com cópia dos antigos em `backups/`. Textos que você personalizou continuam como estão.
- **Atualizações:** quem usa o padrão `versoes: estaveis` passa a ser avisado desta versão e das próximas estáveis. Para ser avisado também das versões de teste, use `versoes: todas` em `config.yml > atualizacoes`.
