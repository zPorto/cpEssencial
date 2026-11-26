# cpEssencial 1.0-SNAPSHOT-b5

> ### Resumo desta versão
> | | Nesta versão | Total |
> |---|---|---|
> | **Compatibilidade** | **Paper 1.21.1 até 26.3** com um único `.jar` (antes: só 26.3) | **8 versões verificadas** |
> | Módulos | 0 novos · **5 atualizados** para funcionar em todas as versões (Autenticação, Inventário, Cura, Tempo e Clima, Mensagens de Eventos) | **17** |
> | Comandos | 0 novos | **83** |
> | Permissões | 0 novas | **101** |
> | Mensagens | **+1** (aviso de propriedade do `/editaritem` indisponível na versão) | — |
> | Java | O `.jar` agora roda com **Java 21** (antes exigia Java 25) | — |
> | Idiomas | — | **2** (pt_BR e en_US) |

Mudanças desde o **1.0-SNAPSHOT-b4**.

## Compatível com o Paper 1.21.1 até 26.3

O plugin deixou de ser exclusivo do Paper 26.3. O **mesmo `.jar`** agora funciona em qualquer Paper de **1.21.1 até 26.3**.

| Versão do Paper | Compila | API confere | Telas de senha (Autenticação) |
|---|---|---|---|
| 1.21.1 | ✔ | ✔ | — (login pelo chat) |
| 1.21.4 | ✔ | ✔ | — (login pelo chat) |
| 1.21.8 | ✔ | ✔ | ✔ |
| 1.21.10 | ✔ | ✔ | ✔ |
| 1.21.11 | ✔ | ✔ | ✔ |
| 26.1.2 | ✔ | ✔ | ✔ |
| 26.2 | ✔ | ✔ | ✔ |
| 26.3 | ✔ | ✔ | ✔ |

- **Java:** use o Java que a sua versão do Paper pede: **21** para a 1.21.x e **25** para a 26.x.
- **"API confere":** cada classe, método e campo do Paper que o plugin usa foi conferido em cada versão, para pegar erros que só apareceriam dentro do jogo.
- Não funciona em Spigot nem em Bukkit (continua assim).

## O que muda entre as versões

- **Autenticação:**
  - As **telas de senha** (registro, login e recuperação) usam uma API que só existe no **Paper 1.21.8 ou mais novo**.
  - Nas versões **1.21.1 a 1.21.7**, o módulo funciona sempre no modo **no-jogo**: o jogador fica travado no local de espera e entra com `/registrar` e `/login` no chat. O console avisa isso ao ligar.
  - O resto do módulo (bloqueios, sessões, e-mail, `/contas`) funciona igual em todas as versões.
- **Inventário (`/editaritem`):**
  - As propriedades `planar`, `encantabilidade` e `modelo` precisam do **Minecraft 1.21.2 ou mais novo**.
  - Nas versões anteriores, o comando avisa que a propriedade não existe naquela versão, em vez de dar erro.
  - O `/renomear` passou a usar o nome de exibição do item, que existe em todas as versões.
- **Cura:** o `/curar` encontra a vida máxima do jogador em todas as versões. O nome do atributo mudou na 1.21.2.
- **Tempo e Clima:** o `/tempo congelar` e o `/tempo descongelar` usam a regra certa de cada versão. A regra de passagem do tempo mudou de nome na 1.21.11.
- **Mensagens de Eventos:** a mensagem de morte na tela "Você morreu!" só aparece nas versões que permitem trocar essa tela. Nas outras, fica a padrão do Minecraft. A mensagem no chat funciona em todas.

## Para quem compila o plugin

- O código é compilado contra a API do **Paper 1.21.1** (a mais antiga suportada) e sai em **Java 21**.
- O que só existe em versões mais novas passa por `core/Compat.java`, que procura o recurso na hora e usa uma alternativa ou avisa quando ele não existe.
- As telas de diálogo da autenticação ficam em `src/moderno/java`. Elas são compiladas contra o Paper 1.21.8 e só são carregadas nas versões que as têm.
- **Pasta `paper/`:** precisa ter pelo menos o `paper-1.21.1-xxx.jar` e o `paper-1.21.8-xxx.jar`.
- **`.\build.ps1 -Verificar`:** compila contra **todas** as versões da pasta `paper/` e confere se o `.jar` combina com a API de cada uma, usando `ferramentas/VerificarLigacoes.java`.
- **`ferramentas/testar-servidores.ps1`:** sobe um servidor de teste de cada versão com o plugin, roda comandos pelo console e mostra os erros do plugin no log.

## Atualizando do b4

- Troque o .jar e reinicie. Nada precisa ser feito à mão: configurações, dados e idiomas não mudaram de formato.
- Se o seu servidor é 1.21.1 a 1.21.7 e usa a Autenticação no modo `antes-de-entrar`, ela passa a funcionar como `no-jogo` (login pelo chat).

---

cpEssencial — feito por **zPorto**. © 2026 zPorto. Todos os direitos reservados.
