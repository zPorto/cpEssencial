<#
  Sobe um servidor Paper de cada versão da pasta "paper" com o cpEssencial, roda uma lista de comandos
  pelo console e procura erros do plugin no log. Serve para conferir que o mesmo .jar carrega e funciona
  em todas as versões suportadas.

    .\ferramentas\testar-servidores.ps1 -AceitarEula                      todas as versões, com o .jar mais novo de target\
    .\ferramentas\testar-servidores.ps1 -AceitarEula -Versoes 1.21.1,26.3 só essas versões
    .\ferramentas\testar-servidores.ps1 -AceitarEula -Jar target\cpEssencial-1.0.jar
    .\ferramentas\testar-servidores.ps1 -AceitarEula -Tipo purpur         Purpur (pasta purpur)
    .\ferramentas\testar-servidores.ps1 -AceitarEula -Tipo folia          Folia (pasta folia)

  Os jars do Purpur, do Folia e de outros servidores são baixados pelo ferramentas\baixar-jars.ps1.

  -AceitarEula é obrigatório: subir um servidor exige aceitar a EULA do Minecraft (https://aka.ms/MinecraftEULA).

  Os servidores ficam em .build\servidores\<versão> (Paper) ou <tipo>-<versão> (o mundo é reaproveitado entre execuções; o
  plugin e a pasta plugins\cpEssencial são recriados a cada vez). O módulo de autenticação é ligado
  no teste. O teste não substitui jogar: comandos que precisam de um jogador só mostram o aviso de
  "só jogadores".
#>
param(
    [string[]]$Versoes = @(),
    [string]$Jar = '',
    # paper, purpur, folia... (a pasta com o mesmo nome)
    [string]$Tipo = 'paper',
    [int]$TempoLimiteSegundos = 240,
    # Rodar um servidor exige aceitar a EULA do Minecraft (https://aka.ms/MinecraftEULA).
    # O script só a aceita (eula=true) se você passar esta opção.
    [switch]$AceitarEula
)

$ErrorActionPreference = 'Stop'
if (-not $AceitarEula) {
    throw 'Para subir os servidores de teste é preciso aceitar a EULA do Minecraft (https://aka.ms/MinecraftEULA). Leia e, se concordar, rode de novo com -AceitarEula.'
}
$raiz = Split-Path $PSScriptRoot -Parent
$pastaServidores = Join-Path $raiz '.build\servidores'

function Find-Java {
    $c = @()
    if ($env:JAVA_HOME) { $c += (Join-Path $env:JAVA_HOME 'bin\java.exe') }
    $c += Get-ChildItem 'C:\Program Files\Java\jdk-*', 'C:\Program Files\Eclipse Adoptium\jdk-*' -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName 'bin\java.exe' }
    foreach ($x in $c) { if (Test-Path $x) { return $x } }
    throw 'java.exe não encontrado (instale um JDK ou defina JAVA_HOME).'
}
$java = Find-Java

if (-not $Jar) {
    $Jar = Get-ChildItem (Join-Path $raiz 'target\cpEssencial-*.jar') | Sort-Object LastWriteTime -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $Jar -or -not (Test-Path $Jar)) { throw 'Nenhum .jar do cpEssencial em target\ (rode o build.ps1 antes).' }
Write-Host "Plugin: $Jar"

$Tipo = $Tipo.ToLowerInvariant()
$pastaJars = Join-Path $raiz $Tipo
$jars = Get-ChildItem (Join-Path $pastaJars "$Tipo-*.jar") -ErrorAction SilentlyContinue | ForEach-Object {
    if ($_.Name -match "^$Tipo-(.+)-(\d+)\.jar$") { [pscustomobject]@{ Versao = $Matches[1]; Arquivo = $_ } }
} | Sort-Object { [version]($_.Versao -replace '^(\d+\.\d+)$', '$1.0') }
if ($Versoes.Count -gt 0) { $jars = $jars | Where-Object { $Versoes -contains $_.Versao } }

# Comandos de console que passam pelos módulos (os que precisam de jogador só respondem com aviso).
$comandos = @(
    'cpessencial', 'cpessencial modulos', 'cpessencial pacotes', 'cpessencial comandos',
    'dia', 'noite todos', 'tempo 12:00', 'tempo congelar todos', 'tempo descongelar todos',
    'sol', 'chuva', 'tempestade', 'clima sol',
    'remover hostis todos', 'remover itens todos', 'remover tudo todos',
    'playtime top', 'aliases lista', 'gm 1 TesteCpe',
    'warps', 'kits', 'celas', 'presos', 'spawns',
    'msgeventos ver entrada', 'msgeventos ver mortes',
    'ban TesteCpe teste', 'verban TesteCpe', 'unban TesteCpe', 'tempban TesteCpe 1m teste', 'unban TesteCpe',
    'banip 10.20.30.40', 'unbanip 10.20.30.40',
    'prender TesteCpe', 'presos TesteCpe', 'soltar TesteCpe',
    'contas info TesteCpe', 'contas ip 127.0.0.1',
    'dar todos diamond 1', 'curar TesteCpe', 'ajuda', 'nomereal TesteCpe',
    'cpessencial comandos gestao', 'anunciar &aTeste de anúncio', 'visto TesteCpe', 'info TesteCpe',
    'silenciar TesteCpe 1m teste', 'dessilenciar TesteCpe', 'expulsartodos teste', 'perto',
    'limparchat todos', 'travarchat teste', 'travarchat', 'chatlento 5', 'chatlento desligar', 'historicochat TesteCpe',
    'bigorna TesteCpe', 'bancada',
    'mspt', 'cpessencial recarregar',
    # desempenho (só leitura local, nada é enviado): tempo de cada tick e TPS
    'mspt', 'spark tps'
)

$porta = 25600
$resumo = foreach ($v in $jars) {
    $porta++
    $dir = if ($Tipo -eq 'paper') { Join-Path $pastaServidores $v.Versao } else { Join-Path $pastaServidores "$Tipo-$($v.Versao)" }
    Write-Host "`n=== $Tipo $($v.Versao) (porta $porta) ===" -ForegroundColor Cyan
    New-Item -ItemType Directory -Force $dir | Out-Null
    $plugins = Join-Path $dir 'plugins'
    if (Test-Path $plugins) {
        Get-ChildItem $plugins -Filter 'cpEssencial*.jar' | Remove-Item -Force
        if (Test-Path (Join-Path $plugins 'cpEssencial')) { Remove-Item -Recurse -Force (Join-Path $plugins 'cpEssencial') }
    }
    New-Item -ItemType Directory -Force (Join-Path $plugins 'cpEssencial') | Out-Null
    Copy-Item $Jar $plugins
    # liga a autenticação para testar também o carregamento dela
    $conf = [IO.File]::ReadAllText((Join-Path $raiz 'src\main\resources\config.yml')) -replace '(?m)^(\s+autenticacao:\s*)false', '${1}true'
    [IO.File]::WriteAllText((Join-Path $plugins 'cpEssencial\config.yml'), $conf, (New-Object Text.UTF8Encoding $false))
    Set-Content (Join-Path $dir 'eula.txt') 'eula=true'
    @(
        'online-mode=false', "server-port=$porta", 'level-type=minecraft\:flat', 'generate-structures=false',
        'view-distance=3', 'simulation-distance=3', 'spawn-protection=0', 'motd=teste cpEssencial'
    ) | Set-Content (Join-Path $dir 'server.properties')
    $log = Join-Path $dir 'logs\latest.log'
    if (Test-Path $log) { Remove-Item -Force $log }

    $psi = New-Object Diagnostics.ProcessStartInfo $java
    $psi.Arguments = "-Xms512M -Xmx2G -Dpaper.disableChannelLimit=true -jar `"$($v.Arquivo.FullName)`" --nogui"
    $psi.WorkingDirectory = $dir
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $p = [Diagnostics.Process]::Start($psi)
    $saida = $p.StandardOutput.ReadToEndAsync()   # esvazia a saída enquanto o servidor roda
    $erros = $p.StandardError.ReadToEndAsync()

    $inicio = Get-Date
    $pronto = $false
    while (((Get-Date) - $inicio).TotalSeconds -lt $TempoLimiteSegundos -and -not $p.HasExited) {
        Start-Sleep -Seconds 2
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'Done \(' -Quiet)) { $pronto = $true; break }
    }
    if ($pronto) {
        $p.StandardInput.WriteLine('')   # o PowerShell 5.1 manda um BOM no início da entrada; ele vai nesta linha vazia
        foreach ($c in $comandos) { $p.StandardInput.WriteLine($c); Start-Sleep -Milliseconds 400 }
        Start-Sleep -Seconds 4
        $p.StandardInput.WriteLine('stop')
    }
    if (-not $p.WaitForExit(120000)) { $p.Kill(); Write-Host 'Servidor não parou: encerrado à força.' -ForegroundColor Yellow }
    $null = $saida.Result; $null = $erros.Result

    # se o servidor passou da meia-noite, o começo do log foi compactado em logs<data>-N.log.gz: lê esse pedaço também
    $linhas = @()
    Get-ChildItem (Join-Path $dir 'logs*.log.gz') -ErrorAction SilentlyContinue |
        Where-Object { $_.LastWriteTime -ge $inicio } | Sort-Object LastWriteTime | ForEach-Object {
            $fs = [IO.File]::OpenRead($_.FullName)
            try {
                $gz = New-Object IO.Compression.GZipStream($fs, [IO.Compression.CompressionMode]::Decompress)
                $leitor = New-Object IO.StreamReader($gz, [Text.Encoding]::UTF8)
                $linhas += $leitor.ReadToEnd() -split "`r?`n"
                $leitor.Close()
            } finally { $fs.Close() }
        }
    if (Test-Path $log) { $linhas += Get-Content $log -Encoding UTF8 }
    $ligou = [bool]($linhas | Select-String -Pattern 'Enabling cpEssencial' -Quiet)
    # erros do plugin: linhas de ERROR/WARN do cpEssencial e exceções com classes dele
    $problemas = @()
    for ($i = 0; $i -lt $linhas.Count; $i++) {
        $l = $linhas[$i]
        if ($l -match '(ERROR|WARN)\]: \[cpEssencial\]' -or $l -match 'br\.com\.cpessencial' -or
            $l -match '(NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|IncompatibleClassChangeError|AbstractMethodError)') {
            $problemas += $l
        }
    }
    if (-not $pronto) { Write-Host 'O servidor não terminou de ligar a tempo.' -ForegroundColor Red }
    Write-Host "Plugin ligou: $ligou"
    if ($problemas) {
        Write-Host "Avisos/erros do plugin ($($problemas.Count)):" -ForegroundColor Yellow
        $problemas | Select-Object -Unique | ForEach-Object { Write-Host "  $_" }
    } else { Write-Host 'Nenhum erro do plugin no log.' -ForegroundColor Green }
    [pscustomobject]@{
        Versao  = $v.Versao
        Ligou   = if ($pronto) { 'sim' } else { 'NÃO' }
        Plugin  = if ($ligou) { 'carregou' } else { 'NÃO CARREGOU' }
        Avisos  = @($problemas | Where-Object { $_ -match 'WARN' -and $_ -notmatch 'Exception|Error' } | Select-Object -Unique).Count
        Erros   = @($problemas | Where-Object { $_ -notmatch 'WARN\]' } | Select-Object -Unique).Count
        Log     = $log
    }
}
$resumo | Format-Table Versao, Ligou, Plugin, Avisos, Erros -AutoSize | Out-Host
