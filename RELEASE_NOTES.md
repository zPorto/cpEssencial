# cpEssencial 1.0.1

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Módulos alterados | **Inventário** (`/lixeira` nova e `/reparar todos` com a armadura vestida) | **21** módulos |
> | Comandos | **+1** (`/lixeira`) | **120** |
> | Permissões | **+1** (`cpessencial.inventario.lixeira`) | **165** |
> | Arquivos de configuração | `modulos/inventario.yml` (opção nova `lixeira.linhas`, atualizado sozinho) | **22 arquivos** |
> | Compatibilidade | **Novo:** Paper e Purpur **26.4** | **Paper e Purpur 1.21.1 até 26.4 · Folia 1.21.4 até 26.3** |

Mudanças desde o **1.0**.

## Changelog

**Inventário**
- Novo: `/lixeira` (também `/lixo`, `/disposal` e `/trash`) abre uma tela vazia. Tudo o que o jogador colocar nela é **apagado** quando ele fecha a tela, e uma mensagem diz quantos itens foram para o lixo.
- A permissão nova `cpessencial.inventario.lixeira` vem no pacote **Jogador**.
- Corrigido: `/reparar todos` agora repara também a **armadura vestida** e o item da **mão secundária**, não só a mochila e a barra.

**Compatibilidade**
- Novo: funciona no **Paper 26.4** e no **Purpur 26.4**, com o mesmo `.jar` de sempre (1.21.1 até 26.4).
- O **Folia 26.4** ainda não foi lançado. Quando sair, o plugin será testado nele; até lá, o Folia continua suportado da 1.21.4 até a 26.3.

**Versões do plugin**
- A partir desta versão, o número segue o padrão MAJOR.MINOR.PATCH: o primeiro número muda em mudanças grandes, o do meio quando entram recursos ou comandos novos, e o último em atualizações de compatibilidade, correções e melhorias de desempenho. O 1.0 equivale a 1.0.0.

**Documentação**
- README, Documentação, textos do Configurador e descrição do plugin atualizados com a `/lixeira`, o `/reparar todos` e a faixa nova (Paper e Purpur até a 26.4).

## A lixeira

| | |
|---|---|
| Comando | `/lixeira` (apelidos `/lixo`, `/disposal`, `/trash`; dá para mudar em `modulos/inventario.yml > comandos.lixeira`) |
| Permissão | `cpessencial.inventario.lixeira` (pacote Jogador) |
| Tamanho da tela | `modulos/inventario.yml > configuracoes.lixeira.linhas` (de 1 a 6 linhas, padrão 4) |
| Título da tela | `idiomas/<idioma>.yml > opcoes.inventario.lixeira.titulo` (ou o mesmo caminho em `configuracoes:` do inventario.yml) |
| Mensagem ao fechar | `idiomas/<idioma>.yml > inventario.lixeira-apagou` |

Cada jogador abre a sua própria lixeira, e nada fica guardado de uma vez para outra: o que for colocado nela não tem
como ser recuperado. Fechar a tela, sair do servidor ou cair apaga os itens do mesmo jeito.

## Testes desta versão

| Teste | Resultado |
|---|---|
| Compatibilidade do `.jar` com a API de cada versão (`build.ps1 -Verificar`) | Paper 1.21.1, 1.21.4, 1.21.8, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3 e 26.4: nenhum problema |
| Partes internas do servidor usadas pelo vanish translúcido e pelo apelido no chat | Iguais no 26.4, nada precisou mudar |
| Servidor ligado + comandos de todos os módulos pelo console | 24 servidores (Paper 9, Purpur 9, Folia 6): plugin carregou em todos, nenhum erro |

As versões 1.21.1 e 1.21.4 avisam no console que não têm as telas de senha da Autenticação (precisam do Paper 1.21.8 ou mais novo). Nelas, o login é feito pelo chat com `/registrar` e `/login`. Esse aviso é esperado.

## Atualizando do 1.0

- Troque o `.jar` e reinicie. O `modulos/inventario.yml` ganha sozinho a opção `lixeira.linhas` e o comando `lixeira` (uma cópia do arquivo antigo fica em `backups/`); o resto continua como está.
- O `pacotes.yml` do seu servidor não muda sozinho, porque é você quem decide o que cada pacote libera. Para os jogadores usarem a `/lixeira`, acrescente `cpessencial.inventario.lixeira` ao pacote **Jogador**, pelo Configurador (página **Pacotes de permissões**) ou no arquivo. Em servidores novos ela já vem lá.
