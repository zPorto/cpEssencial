package br.com.cpessencial.core;

/**
 * Todas as permissões do plugin em um só lugar.
 * Padrão: cpessencial.&lt;modulo&gt;.&lt;acao&gt; — e ".outros" quando a ação pode ser feita em outro jogador.
 * Os grupos prontos (jogador, vip, moderador, admin) ficam no plugin.yml.
 */
public final class Permissoes {

    private Permissoes() {}

    private static final String R = "cpessencial.";

    // ---- geral
    public static final String ADMIN = R + "admin";
    /** /cpessencial comandos, quando config.yml > lista-de-comandos.quem-pode-usar = permissao. */
    public static final String COMANDOS = R + "comandos";
    /** Recebe os avisos de versão nova do cpEssencial (config.yml > atualizacoes). */
    public static final String ATUALIZACOES = R + "atualizacoes";
    public static final String BYPASS_COOLDOWN = R + "bypass.cooldown";
    public static final String BYPASS_ESPERA = R + "bypass.espera";
    public static final String VER_INVISIVEIS = R + "bypass.invisiveis";

    // ---- teleporte
    public static final String TP = R + "teleporte.tp";
    public static final String TP_OUTROS = R + "teleporte.tp.outros";
    public static final String TPHERE = R + "teleporte.tphere";
    public static final String TPALL = R + "teleporte.tpall";
    public static final String TPPOS = R + "teleporte.tppos";
    public static final String TPA = R + "teleporte.tpa";
    public static final String TPAHERE = R + "teleporte.tpahere";
    public static final String TPACEITAR = R + "teleporte.tpaceitar";
    public static final String TPTOGGLE = R + "teleporte.tptoggle";
    public static final String VOLTAR = R + "teleporte.voltar";
    public static final String VOLTAR_MORTE = R + "teleporte.voltar.morte";
    public static final String CASA = R + "teleporte.casa";
    public static final String CASA_OUTROS = R + "teleporte.casa.outros";
    /** + nome do limite em configuracoes.casas.limites (ex.: cpessencial.teleporte.casas.vip). */
    public static final String CASAS_LIMITE = R + "teleporte.casas.";
    public static final String CASAS_ILIMITADO = R + "teleporte.casas.ilimitado";

    // ---- tempo e clima
    public static final String TEMPO_HORARIO = R + "tempo.horario";
    public static final String TEMPO_CLIMA = R + "tempo.clima";
    public static final String TEMPO_CONGELAR = R + "tempo.congelar";

    // ---- cura
    public static final String CURAR = R + "cura.curar";
    public static final String CURAR_OUTROS = R + "cura.curar.outros";
    public static final String ALIMENTAR = R + "cura.alimentar";
    public static final String ALIMENTAR_OUTROS = R + "cura.alimentar.outros";

    // ---- reparar (parte do módulo de inventário)
    public static final String REPARAR_MAO = R + "inventario.reparar";
    public static final String REPARAR_TODOS = R + "inventario.reparar.todos";

    // ---- entrada e saída
    public static final String EVENTOS_SILENCIOSO = R + "eventos.silencioso";
    public static final String EVENTOS_EDITAR = R + "eventos.editar";

    // ---- warps
    public static final String WARP_USAR = R + "warps.usar";
    public static final String WARP_USAR_OUTROS = R + "warps.usar.outros";
    public static final String WARP_CRIAR = R + "warps.criar";
    public static final String WARP_DELETAR = R + "warps.deletar";
    public static final String WARP_EDITAR = R + "warps.editar";
    public static final String WARP_PORTAL = R + "warps.portal";
    /** + nome da warp (ou *) — só exigida quando a warp é privada. */
    public static final String WARP_INDIVIDUAL = R + "warps.warp.";

    // ---- punições
    public static final String KICK = R + "punicoes.kick";
    public static final String BAN = R + "punicoes.ban";
    public static final String TEMPBAN = R + "punicoes.tempban";
    public static final String UNBAN = R + "punicoes.unban";
    public static final String BANIP = R + "punicoes.banip";
    public static final String UNBANIP = R + "punicoes.unbanip";
    public static final String VERBAN = R + "punicoes.verban";
    public static final String PUNICOES_NOTIFICAR = R + "punicoes.notificar";
    public static final String PUNICOES_IMUNE = R + "punicoes.imune";

    // ---- inventário
    public static final String INV_VER = R + "inventario.ver";
    public static final String INV_EDITAR = R + "inventario.editar";
    public static final String INV_ENDER = R + "inventario.ender";
    public static final String INV_ENDER_EDITAR = R + "inventario.ender.editar";
    public static final String INV_ENDERCHEST = R + "inventario.enderchest";
    public static final String INV_LIMPAR = R + "inventario.limpar";
    public static final String INV_LIMPAR_OUTROS = R + "inventario.limpar.outros";
    public static final String INV_IMUNE = R + "inventario.imune";
    public static final String INV_LIXEIRA = R + "inventario.lixeira";
    // containers virtuais (abrem sem o bloco): /bancada, /bigorna, /encantamento, /rebolo, /cortador, /tear, /cartografia, /ferraria
    public static final String INV_BANCADA = R + "inventario.bancada";
    public static final String INV_BIGORNA = R + "inventario.bigorna";
    public static final String INV_ENCANTAMENTO = R + "inventario.encantamento";
    public static final String INV_REBOLO = R + "inventario.rebolo";
    public static final String INV_CORTADOR = R + "inventario.cortador";
    public static final String INV_TEAR = R + "inventario.tear";
    public static final String INV_CARTOGRAFIA = R + "inventario.cartografia";
    public static final String INV_FERRARIA = R + "inventario.ferraria";
    /** Abrir um container virtual para outro jogador (/bigorna Steve). */
    public static final String INV_VIRTUAL_OUTROS = R + "inventario.virtual.outros";

    // ---- árvores
    // ---- cadeia
    public static final String CADEIA_PRENDER = R + "cadeia.prender";
    public static final String CADEIA_SOLTAR = R + "cadeia.soltar";
    public static final String CADEIA_VER = R + "cadeia.ver";
    public static final String CADEIA_CELAS = R + "cadeia.celas";
    public static final String CADEIA_IMUNE = R + "cadeia.imune";
    public static final String CADEIA_NOTIFICAR = R + "cadeia.notificar";
    public static final String CADEIA_PENA = R + "cadeia.pena";

    // ---- spawn
    public static final String SPAWN = R + "spawn.usar";
    public static final String SPAWN_OUTROS = R + "spawn.outros";
    public static final String SPAWN_DEFINIR = R + "spawn.definir";

    // ---- nick
    public static final String NICK = R + "nick.usar";
    public static final String NICK_OUTROS = R + "nick.outros";
    public static final String NICK_CORES = R + "nick.cores";
    public static final String NICK_FORMATACAO = R + "nick.formatacao";
    public static final String NICK_GRADIENTE = R + "nick.gradiente";
    public static final String NICK_LIVRE = R + "nick.livre";
    public static final String NICK_NOMEREAL = R + "nick.nomereal";
    public static final String NICK_SO_CORES = R + "nick.so-cores";
    public static final String NICK_SEM_PREFIXO = R + "nick.sem-prefixo";
    public static final String NICK_CARACTERES_LIVRES = R + "nick.caracteres-livres";
    public static final String NICK_IGNORAR_PROIBIDAS = R + "nick.ignorar-proibidas";
    public static final String NICK_HEX = R + "nick.hex";
    public static final String NICK_MAGICO = R + "nick.magico";
    /** + nome da cor (red, gold...): só aquela cor. */
    public static final String NICK_COR = R + "nick.cor.";
    /** + negrito, italico, sublinhado ou riscado: só aquele formato. */
    public static final String NICK_FORMATO = R + "nick.formato.";

    // ---- entidades
    public static final String ENTIDADES_REMOVER = R + "entidades.remover";

    // ---- gestão (comandos da equipe para cuidar dos jogadores)
    public static final String GESTAO_VANISH = R + "gestao.vanish";
    public static final String GESTAO_VANISH_OUTROS = R + "gestao.vanish.outros";
    public static final String GESTAO_VANISH_VER = R + "gestao.vanish.ver";
    public static final String GESTAO_DEUS = R + "gestao.deus";
    public static final String GESTAO_DEUS_OUTROS = R + "gestao.deus.outros";
    public static final String GESTAO_VOAR = R + "gestao.voar";
    public static final String GESTAO_VOAR_OUTROS = R + "gestao.voar.outros";
    public static final String GESTAO_VELOCIDADE = R + "gestao.velocidade";
    public static final String GESTAO_VELOCIDADE_OUTROS = R + "gestao.velocidade.outros";
    public static final String GESTAO_MODOJOGO = R + "gestao.modojogo";
    public static final String GESTAO_MODOJOGO_OUTROS = R + "gestao.modojogo.outros";
    public static final String GESTAO_SILENCIAR = R + "gestao.silenciar";
    public static final String GESTAO_SILENCIAR_IMUNE = R + "gestao.silenciar.imune";
    public static final String GESTAO_VISTO = R + "gestao.visto";
    public static final String GESTAO_INFO = R + "gestao.info";
    public static final String GESTAO_INFO_IP = R + "gestao.info.ip";
    public static final String GESTAO_SUDO = R + "gestao.sudo";
    public static final String GESTAO_SUDO_IMUNE = R + "gestao.sudo.imune";
    public static final String GESTAO_ANUNCIAR = R + "gestao.anunciar";
    public static final String GESTAO_EXPULSAR_TODOS = R + "gestao.expulsartodos";
    public static final String GESTAO_EXPULSAR_TODOS_IMUNE = R + "gestao.expulsartodos.imune";
    public static final String GESTAO_PERTO = R + "gestao.perto";
    public static final String GESTAO_PERTO_SEM_LIMITE = R + "gestao.perto.sem-limite";
    public static final String GESTAO_POSICAO = R + "gestao.posicao";
    public static final String GESTAO_POSICAO_OUTROS = R + "gestao.posicao.outros";
    public static final String GESTAO_APAGAR_FOGO = R + "gestao.apagarfogo";
    public static final String GESTAO_APAGAR_FOGO_OUTROS = R + "gestao.apagarfogo.outros";
    public static final String GESTAO_QUEIMAR = R + "gestao.queimar";
    public static final String GESTAO_RELAMPAGO = R + "gestao.relampago";

    // ---- cluster (o antigo módulo Árvores; cpessencial.arvores.* continua valendo pelo plugin.yml)
    public static final String CLUSTER_USAR = R + "cluster.usar";
    public static final String CLUSTER_QUEBRAR_MUDAS = R + "cluster.quebrar-mudas";

    // ---- vitrine (MOTD e popup da lista de servidores)
    public static final String VITRINE_GERENCIAR = R + "vitrine.gerenciar";
    public static final String VITRINE_MANUTENCAO = R + "vitrine.manutencao";
    public static final String VITRINE_ENTRAR_NA_MANUTENCAO = R + "vitrine.manutencao.entrar";
    /** Conta como equipe no {equipe} do popup da lista de servidores. */
    public static final String VITRINE_EQUIPE = R + "vitrine.equipe";

    // Discord
    public static final String DISCORD_VER = R + "discord.ver";
    public static final String DISCORD_VINCULAR = R + "discord.vincular";
    public static final String DISCORD_DESVINCULAR_OUTROS = R + "discord.desvincular.outros";
    public static final String DISCORD_SEM_VINCULO = R + "discord.sem-vinculo";

    // ---- chat
    public static final String CHAT_LIMPAR = R + "chat.limpar";
    public static final String CHAT_LIMPAR_TODOS = R + "chat.limpar.todos";
    /** Não perde o chat quando alguém limpa o de todos. */
    public static final String CHAT_LIMPAR_IMUNE = R + "chat.limpar.imune";
    public static final String CHAT_TRAVAR = R + "chat.travar";
    /** Fala mesmo com o chat travado. */
    public static final String CHAT_FALAR_TRAVADO = R + "chat.falar-travado";
    public static final String CHAT_LENTO = R + "chat.lento";
    /** Ignora o chat lento e o bloqueio de repetição. */
    public static final String CHAT_BYPASS = R + "chat.bypass";
    public static final String CHAT_ESPIAR = R + "chat.espiar";
    /** Os comandos desta pessoa não aparecem para quem espia. */
    public static final String CHAT_ESPIAR_IMUNE = R + "chat.espiar.imune";
    public static final String CHAT_HISTORICO = R + "chat.historico";

    // ---- tutorial e ajuda
    public static final String TUTORIAL_AJUDA = R + "tutorial.ajuda";
    public static final String TUTORIAL_VER = R + "tutorial.ver";
    public static final String TUTORIAL_OUTROS = R + "tutorial.outros";
    public static final String TUTORIAL_EDITAR = R + "tutorial.editar";

    // ---- aliases
    public static final String ALIASES_GERENCIAR = R + "aliases.gerenciar";

    // ---- playtime
    public static final String PLAYTIME = R + "playtime.ver";
    public static final String PLAYTIME_OUTROS = R + "playtime.ver.outros";
    public static final String PLAYTIME_TOP = R + "playtime.top";
}
