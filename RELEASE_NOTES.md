# cpEssencial 1.0-SNAPSHOT-b3

Mudanças desde o **1.0-SNAPSHOT-b2**. Continua sendo uma versão de teste: faça backup de `plugins/cpEssencial/` antes de atualizar.

**Agora:** 18 módulos · 84 comandos (b2: 19 módulos · 84 comandos)

## Correção: menu do `/cpessencial comandos`
- O menu cortava módulos quando uma categoria tinha mais de 5. Inventário, Kits e Autenticação, entre outros, podiam não aparecer.
- Agora cabem até 8 módulos por categoria, numa linha só. Se uma categoria passar disso, os módulos dela continuam na linha de baixo. Se nem assim couber, o menu põe tudo em sequência. Nenhum módulo é cortado.
- Kits e Autenticação ganharam ícone próprio no menu.
- Continuam fora do menu, por design:
  - Módulos em que o jogador não tem nenhum comando permitido.
  - Árvores, que não tem comandos.

## Itens agora faz parte do Inventário
- O módulo **Itens** deixou de existir separado. Os comandos dele foram para o módulo **Inventário**: `/dar`, `/item`, `/encantar`, `/renomear`, `/lore`, `/editaritem` e `/tiraritem`.
  - Os comandos não mudaram.
  - Aparecem em `/inventario ?`, no menu, na documentação e no configurador.
- **Opções:** passaram de `modulos/itens.yml` para `modulos/inventario.yml`, na seção `itens:`.
- **Permissões:** passaram de `cpessencial.itens.*` para `cpessencial.inventario.*`.

| Antes (b2) | Agora (b3) |
|---|---|
| `cpessencial.itens.dar` | `cpessencial.inventario.dar` |
| `cpessencial.itens.item` | `cpessencial.inventario.item` |
| `cpessencial.itens.encantar` | `cpessencial.inventario.encantar` |
| `cpessencial.itens.encantar.inseguro` | `cpessencial.inventario.encantar.inseguro` |
| `cpessencial.itens.renomear` | `cpessencial.inventario.renomear` |
| `cpessencial.itens.lore` | `cpessencial.inventario.lore` |
| `cpessencial.itens.editar` | `cpessencial.inventario.editaritem` |
| `cpessencial.itens.tirar` | `cpessencial.inventario.tiraritem` |
| `cpessencial.itens.proibidos` | `cpessencial.inventario.itens-proibidos` |
| `cpessencial.itens.sem-limite` | `cpessencial.inventario.sem-limite` |

## Atualizando do b2
- Troque o .jar e reinicie.
- Se você deu permissões `cpessencial.itens.*` a algum grupo (LuckPerms ou `pacotes.yml`), troque pelas novas da tabela acima. Quem tem `cpessencial.inventario.*` ou `cpessencial.*` já recebe todas.
- Se você mudou opções no `modulos/itens.yml`, copie para `modulos/inventario.yml` > `itens:`. Depois pode apagar o `itens.yml`, que não é mais lido.
- Se você personalizou a mensagem `itens.item-recebido` em `idiomas/<idioma>.yml`, mova o texto para `inventario.item-recebido`.

## Limitações
- Nada disto foi testado num servidor rodando, só compilado e verificado fora do jogo. Isso inclui o menu novo do `/cpessencial comandos`. Relate qualquer erro.

---

cpEssencial — feito por **zPorto**. © 2026 zPorto. Todos os direitos reservados.
