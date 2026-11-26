# cpEssencial 1.0-SNAPSHOT-b6

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | Módulos | 0 novos · **1 atualizado** (Autenticação) · correções no configurador | **17** |
> | Comandos | 0 novos | **83** |
> | Permissões | 0 novas | **101** |
> | Mensagens | **+10** (todas da Autenticação) | — |
> | Opções de configuração | **−2** na Autenticação (`no-jogo.mostrar-tela` e `registro.pedir-email` saíram) | — |
> | Arquivos de configuração | **Novo:** versão em cada arquivo (`versao-do-arquivo`), com atualização automática | **18 arquivos** |
> | Compatibilidade | — | **Paper 1.21.1 até 26.3** |

Mudanças desde o **1.0-SNAPSHOT-b5**.

## Changelog

**Autenticação**
- Corrigido: a tela antes de entrar ficava em "Aguardando o servidor..." ao clicar em um botão, e a desconexão só aparecia depois de clicar em "Voltar".
- Corrigido: quando o tempo para entrar acabava, a tela travava; agora aparece a tela **"Tempo esgotado"** na hora.
- Corrigido: o `tempo-limite-segundos` era sempre pelo menos 15; agora vale o número da config (mínimo 5, com aviso no console).
- Novo: as telas de registro e login mostram o tempo para entrar; ao reaparecer (senha errada, voltar), mostram quanto tempo resta.
- Novo: a tela de login explica por que o botão "Esqueci a senha" aparece ou não (conta sem e-mail, ou envio de e-mail desligado).
- Novo: o campo de e-mail do registro só aparece com o envio de e-mail ligado e configurado; o passo fixo sobre e-mail saiu do texto da tela.
- Novo: no modo `no-jogo`, aviso único no chat sobre e-mail e recuperação de senha (com o envio de e-mail ligado).
- Mudou: o modo `no-jogo` é só por comandos (`/registrar` e `/login`); a tela de senha ficou só no `antes-de-entrar`.
- Removido: as opções `no-jogo.mostrar-tela` e `registro.pedir-email` (saem sozinhas dos arquivos dos servidores).

**Configurador**
- Corrigido: no configurador, o `modo` da Autenticação mostrava as escolhas do Tutorial (`gui`/`texto`); agora mostra `antes-de-entrar`/`no-jogo`.
- Corrigido: no configurador, o `exibicao` dos Kits aparecia como lista de escolhas; agora é texto livre.
- Novo: no configurador, o `email.seguranca` da Autenticação virou lista de escolhas (`starttls`, `ssl`, `nenhuma`).

**Arquivos de configuração**
- Novo: `versao-do-arquivo` no topo do `config.yml` e de cada `modulos/*.yml`.
- Novo: atualização automática ao instalar uma versão nova, com cópia do arquivo antigo em `backups/`.
- Novo: textos padrão antigos das mensagens são trocados pelos novos (os personalizados ficam).

**Compilação**
- Corrigido: o `build.ps1` só achava o JDK em `C:\Program Files\Java`; agora procura também em Eclipse Adoptium, Microsoft, Zulu e Corretto, usando a versão mais nova.

## Autenticação: telas antes de entrar

- **Sem "Aguardando o servidor...":** os botões fecham a tela na hora. O servidor responde com a próxima tela (senha errada, recuperação) ou com a desconexão, que agora aparece direto.
  - Entre uma tela e outra, pode aparecer rapidamente a tela de "conectando" do Minecraft.
- **Tempo esgotado:** quando o `tempo-limite-segundos` acaba, a tela de senha é trocada pela tela **"Tempo esgotado"**.
  - Ela mostra quanto tempo o jogador tinha e tem o botão "Sair do servidor".
  - Se o jogador não clicar, a desconexão acontece em 20 segundos.
- **Tempo nas telas:** "⏱ Você tem 90 segundos para entrar." Quando a tela aparece de novo, vem junto "Restam X segundos".
  - A tela não conta sozinha: o Minecraft não deixa atualizar uma tela aberta sem apagar o que o jogador já digitou.

| Situação da conta | Linha na tela de login | Botão "Esqueci a senha" |
|---|---|---|
| Tem e-mail e o envio está ligado | Explica que o botão manda um código por e-mail | Aparece |
| Não tem e-mail vinculado | Explica o motivo e como vincular com `/email vincular <email>` | Não aparece |
| Envio de e-mail desligado no servidor | Explica que a recuperação não está ligada | Não aparece |

## Autenticação: modo no-jogo

- O jogador fica travado no local de espera e entra com `/registrar` ou `/login`. Não abre mais a tela de senha.
- **Com o envio de e-mail ligado**, recebe um aviso no chat uma vez, junto do primeiro lembrete:
  - Vai criar a conta: sugere vincular um e-mail depois com `/email vincular`.
  - Conta com e-mail: indica o `/recuperarsenha`, mostrando o e-mail parcialmente escondido.
  - Conta sem e-mail: explica que a recuperação não está disponível e como vincular um depois de entrar.

## Versão dos arquivos de configuração

Cada arquivo de configuração tem agora `versao-do-arquivo: N` no topo. Quando você instala uma versão nova do plugin, cada arquivo mais antigo que o do `.jar` é atualizado sozinho:

- Uma cópia do arquivo antigo vai para `backups/`, por exemplo `backups/modulos_autenticacao.v1.yml`.
- As **opções novas** entram com os comentários, sem mexer no que você mudou.
- Itens que você apagou de listas que você mesmo cria (seções da `/ajuda`, cenas, aliases, formatos por grupo, períodos do `/tempo`, destinos de portais) não voltam.
- Opções que **mudaram de nome ou saíram** são tratadas por migrações. Nesta versão, o `autenticacao.yml` vai até a versão 3 e perde o `no-jogo.mostrar-tela` e o `registro.pedir-email`.
- O console lista o que foi acrescentado em cada arquivo.

Os textos das telas de login e registro também se atualizam sozinhos, mas só se ainda forem exatamente o padrão antigo. Textos personalizados ficam como estão.

## Atualizando do b5

- Troque o .jar e reinicie.
  - Na primeira vez, todos os arquivos de configuração passam da versão 0 para a atual, com cópia em `backups/`. O console mostra o que foi acrescentado.
- **Se você usa a Autenticação:**
  - O campo de e-mail do registro e o botão "Esqueci a senha" só aparecem com o `email.ligado: true` e o SMTP configurado.
  - O modo `no-jogo` agora é só por comandos.

---

cpEssencial — feito por **zPorto**. © 2026 zPorto. Todos os direitos reservados.
