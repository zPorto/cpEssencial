<#
  Compila o cpEssencial sem precisar de Maven/Gradle.

  ─── JEITO MAIS FÁCIL ────────────────────────────────────────────────────────
    Mude as linhas de CONFIGURAÇÃO logo abaixo do param(...) e rode só:
      .\build.ps1
    (ou abra este arquivo no VS Code e aperte F5 / o botão ▶ "Run")

      $modoSnapshot = $true    -> SNAPSHOT: target\cpEssencial-1.0-SNAPSHOT-b1.jar, depois b2, b3...
      $modoSnapshot = $false   -> LANÇAMENTO: target\cpEssencial-1.0.jar

  ─── PELA LINHA DE COMANDO (ignora a configuração só desta vez) ──────────────
      .\build.ps1 -Snapshot                  força SNAPSHOT
      .\build.ps1 -Release                   força LANÇAMENTO
      .\build.ps1 -Servidor "C:\meu-server"  também copia o .jar para C:\meu-server\plugins
      .\build.ps1 -VerContagem               mostra em que build está, sem compilar
      .\build.ps1 -Snapshot -ZerarContagem   recomeça a contagem (a build gerada vira b1)

  ─── COMO O SNAPSHOT FUNCIONA ────────────────────────────────────────────────
    - Cada compilação em modo SNAPSHOT soma +1 na build daquela versão (b1, b2, b3...).
      A versão aparece no nome do .jar e no /cpessencial dentro do jogo, então dá
      para saber exatamente qual build está rodando no servidor.
    - A contagem fica em build-snapshots.txt (uma linha por versão, ex.: 1.0=7).
    - Mudou a $versao abaixo (ex.: de 1.0 para 1.1)? A contagem da nova começa do b1.
    - Quer recomeçar a contagem da versão atual? .\build.ps1 -Snapshot -ZerarContagem
    - Para ver a build atual sem compilar:        .\build.ps1 -VerContagem

  Fluxo comum: $modoSnapshot = $true enquanto mexe -> ficou bom -> $false e compila o
  lançamento -> aumenta a $versao para a próxima e volta para $true.

  ─── VERSÕES DO PAPER ────────────────────────────────────────────────────────
    O plugin é compilado contra a API da versão $paperBase (a mais antiga suportada) e com
    Java $javaAlvo, para o mesmo .jar rodar de 1.21.1 até a versão mais nova.
    A API de cada versão é extraída do jar paper-<versão>-<build>.jar da pasta "paper"
    e fica em .build\libs\<versão>. Ao trocar um jar, apague a pasta da versão em .build\libs.
      .\build.ps1 -Verificar     para TODAS as versões da pasta "paper" (sem gerar .jar): compila o
                                 código contra cada uma e confere se o .jar "liga" com a API dela
                                 (ferramentas\VerificarLigacoes.java: métodos/classes que sumiram ou
                                 mudaram, erros que só apareceriam no jogo).
    O código de src\moderno\java (telas de diálogo da autenticação) é compilado contra o Paper
    $paperModerno e só é carregado nas versões que têm essas APIs.
#>
param(
    [string]$Servidor = "",
    # Força SNAPSHOT só desta vez (ignora $modoSnapshot).
    [switch]$Snapshot,
    # Força LANÇAMENTO só desta vez (ignora $modoSnapshot).
    [switch]$Release,
    # Junto com o modo SNAPSHOT: recomeça a contagem desta versão (a build gerada vira b1).
    [switch]$ZerarContagem,
    # Só mostra em que build está a contagem de snapshots, sem compilar.
    [switch]$VerContagem,
    # Só compila contra cada versão do Paper da pasta "paper" e mostra o resultado.
    [switch]$Verificar
)

# ════════════════════════════════ CONFIGURAÇÃO ════════════════════════════════
$versao       = '1.0'     # versão do plugin. Aumente ao começar a próxima (a contagem de snapshot recomeça).
$modoSnapshot = $true     # $true = SNAPSHOT (testes, conta b1, b2...)   $false = LANÇAMENTO (versão final)
$pastaServidor = ''       # opcional: ex. 'C:\meu-server' para copiar o .jar para plugins\ a cada build
$paperBase    = '1.21.1'  # versão do Paper usada para compilar (a mais antiga suportada)
$paperModerno = '1.21.8'  # versão usada para compilar src\moderno\java (telas de diálogo da autenticação)
$javaAlvo     = 21        # versão do Java do .jar (o Paper 1.21.x roda com Java 21)
# ══════════════════════════════════════════════════════════════════════════════

if ($Snapshot -and $Release) { throw "Use -Snapshot ou -Release, não os dois." }
if ($Snapshot) { $modoSnapshot = $true }
if ($Release) { $modoSnapshot = $false }
$Snapshot = [bool]$modoSnapshot
if (-not $Servidor) { $Servidor = $pastaServidor }

$ErrorActionPreference = 'Stop'
$raiz = $PSScriptRoot
$build = Join-Path $raiz '.build'
$libs = Join-Path $build 'libs'
$classes = Join-Path $build 'classes'
$saida = Join-Path $raiz 'target'
$arqContagem = Join-Path $raiz 'build-snapshots.txt'

# ---------------------------------------------------------------- contagem de snapshots
function Read-Contagem {
    $mapa = [ordered]@{}
    if (Test-Path $arqContagem) {
        foreach ($l in [System.IO.File]::ReadAllLines($arqContagem)) {
            if ($l -match '^\s*([^#=\s][^=]*?)\s*=\s*(\d+)\s*$') { $mapa[$Matches[1]] = [int]$Matches[2] }
        }
    }
    return $mapa
}
function Save-Contagem($mapa) {
    $linhas = @('# Quantas builds -Snapshot já foram feitas de cada versão (usado pelo build.ps1).',
                '# Pode editar o número à mão; apagar a linha recomeça a contagem daquela versão.')
    foreach ($k in $mapa.Keys) { $linhas += "$k=$($mapa[$k])" }
    [System.IO.File]::WriteAllLines($arqContagem, $linhas)
}

if ($VerContagem) {
    $mapa = Read-Contagem
    $n = if ($mapa.Contains($versao)) { $mapa[$versao] } else { 0 }
    if ($n -eq 0) { Write-Host "Versão $versao`: nenhuma build SNAPSHOT ainda. A próxima será b1." }
    else { Write-Host "Versão $versao`: última build foi $versao-SNAPSHOT-b$n. A próxima será b$($n + 1)." }
    return
}
if ($ZerarContagem -and -not $Snapshot) { throw "-ZerarContagem só funciona no modo SNAPSHOT (ex.: .\build.ps1 -Snapshot -ZerarContagem)." }
if ($Snapshot) { Write-Host "Modo: SNAPSHOT (teste)" -ForegroundColor Yellow } else { Write-Host "Modo: LANÇAMENTO" -ForegroundColor Green }

# ---------------------------------------------------------------- JDK
function Find-JdkTool([string]$nome) {
    $candidatos = @()
    if ($env:JAVA_HOME) { $candidatos += (Join-Path $env:JAVA_HOME "bin\$nome.exe") }
    # JDKs instalados nas pastas comuns (Oracle, Eclipse Adoptium/Temurin, Microsoft, Zulu, Corretto),
    # do mais novo para o mais antigo (pelo número: "jdk-25" vem antes de "jdk-8")
    $pastas = 'C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Microsoft',
              'C:\Program Files\Zulu', 'C:\Program Files\Amazon Corretto'
    $candidatos += $pastas | ForEach-Object { Get-ChildItem (Join-Path $_ 'jdk*') -Directory -ErrorAction SilentlyContinue } |
        Sort-Object { if ($_.Name -match 'jdk-?(\d+)') { [int]$Matches[1] } else { 0 } } -Descending |
        ForEach-Object { Join-Path $_.FullName "bin\$nome.exe" }
    foreach ($c in $candidatos) { if (Test-Path $c) { return $c } }
    throw "Ferramenta '$nome' do JDK não encontrada. Instale um JDK 25+ ou defina JAVA_HOME."
}
$javac = Find-JdkTool 'javac'
$jar = Find-JdkTool 'jar'

# ---------------------------------------------------------------- bibliotecas do Paper
# Jars da pasta "paper", da versão mais antiga para a mais nova.
function Get-JarsPaper {
    Get-ChildItem (Join-Path $raiz 'paper\paper-*.jar') | ForEach-Object {
        if ($_.Name -match '^paper-(.+)-(\d+)\.jar$') {
            [pscustomobject]@{ Versao = $Matches[1]; Build = [int]$Matches[2]; Arquivo = $_ }
        }
    } | Sort-Object { [version]($_.Versao -replace '^(\d+\.\d+)$', '$1.0') }, Build
}

# Prepara (uma vez) as bibliotecas de uma versão e devolve a pasta delas.
function Get-LibsPaper($jarPaper) {
    $pasta = Join-Path $libs $jarPaper.Versao
    $marca = Join-Path $pasta '.pronto'   # o nome do jar da API muda entre versões (paper-api / paper-mojangapi)
    if (Test-Path $marca) { return $pasta }
    # O Paperclip (modo patchonly) prepara todas as bibliotecas sem iniciar o servidor.
    # Na primeira vez ele baixa o jar oficial da Mojang (precisa de internet).
    Write-Host "Preparando bibliotecas a partir de $($jarPaper.Arquivo.Name)..."
    $pc = Join-Path $build "paperclip\$($jarPaper.Versao)"
    New-Item -ItemType Directory -Force $pc, $pasta | Out-Null
    $java = Find-JdkTool 'java'
    Push-Location $pc
    try {
        & $java '-Dpaperclip.patchonly=true' -jar $jarPaper.Arquivo.FullName | Out-Host
        if ($LASTEXITCODE -ne 0) { throw "Falha ao preparar as bibliotecas do Paper $($jarPaper.Versao)." }
    } finally { Pop-Location }
    Get-ChildItem (Join-Path $pc 'libraries') -Recurse -Filter *.jar | Copy-Item -Destination $pasta -Force
    Set-Content -Path $marca -Value $jarPaper.Arquivo.Name
    return $pasta
}

function ConvertTo-Versao([string]$v) { [version]($v -replace '^(\d+\.\d+)$', '$1.0') }

# Duas pastas de código:
#   src\main\java     roda em todas as versões: compilado contra o Paper $paperBase
#   src\moderno\java  usa APIs novas (telas de diálogo): compilado contra o Paper $paperModerno e
#                     carregado por reflexão só quando o servidor tem essas APIs (ver core\Compat.java)
New-Item -ItemType Directory -Force $build | Out-Null
function Write-ListaFontes([string]$pasta, [string]$arquivo) {
    $f = @(Get-ChildItem (Join-Path $raiz $pasta) -Recurse -Filter *.java -ErrorAction SilentlyContinue |
        ForEach-Object { '"' + ($_.FullName -replace '\\', '/') + '"' })
    [System.IO.File]::WriteAllLines($arquivo, [string[]]$f)
    return $f.Count
}
$listaBase = Join-Path $build 'fontes-base.txt'
$listaModerno = Join-Path $build 'fontes-moderno.txt'
$qtdBase = Write-ListaFontes 'src\main\java' $listaBase
$qtdModerno = Write-ListaFontes 'src\moderno\java' $listaModerno
# Integrações com plugins opcionais (ex.: PlaceholderAPI): compiladas contra cascas das APIs deles
# (src\integracoes\stubs, que NÃO entram no .jar) e carregadas só quando o plugin existe no servidor.
$listaIntegracoes = Join-Path $build 'fontes-integracoes.txt'
$listaCascas = Join-Path $build 'fontes-cascas.txt'
$qtdIntegracoes = Write-ListaFontes 'src\integracoes\java' $listaIntegracoes
$qtdCascas = Write-ListaFontes 'src\integracoes\stubs' $listaCascas
$cascas = Join-Path $build 'cascas'

function Invoke-Javac([string]$classpath, [string]$destino, [string]$lista) {
    # Os erros do javac saem no stderr; sem isto o PowerShell os trata como exceção e para no primeiro.
    $ErrorActionPreference = 'Continue'
    & $javac --release $javaAlvo -encoding UTF-8 -nowarn -Xlint:none -proc:none -Xmaxerrs 1000 -cp $classpath -d $destino "@$lista" 2>&1 |
        ForEach-Object { "$_" } | Out-Host
    return ($LASTEXITCODE -eq 0)
}

# Compila as duas pastas em $destino. $libsModerno = $null pula a pasta moderna (versões sem as APIs novas).
function Invoke-Compilar([string]$libsBase, $libsModerno, [string]$destino) {
    if (Test-Path $destino) { Remove-Item -Recurse -Force $destino }
    New-Item -ItemType Directory -Force $destino | Out-Null
    if (-not (Invoke-Javac "$libsBase\*" $destino $listaBase)) { return $false }
    if ($qtdIntegracoes -gt 0) {
        if (Test-Path $cascas) { Remove-Item -Recurse -Force $cascas }
        New-Item -ItemType Directory -Force $cascas | Out-Null
        if ($qtdCascas -gt 0 -and -not (Invoke-Javac "$libsBase\*" $cascas $listaCascas)) { return $false }
        if (-not (Invoke-Javac "$destino;$cascas;$libsBase\*" $destino $listaIntegracoes)) { return $false }
    }
    if ($null -eq $libsModerno -or $qtdModerno -eq 0) { return $true }
    return (Invoke-Javac "$destino;$libsModerno\*" $destino $listaModerno)
}

# Confere a organização dos menus (GUIs) com as classes compiladas; para o build se algo estiver fora do lugar.
function Invoke-VerificarMenus([string]$classesDir, [string]$libsDir) {
    Write-Host "Conferindo a organização dos menus..."
    $java = Find-JdkTool 'java'
    $ErrorActionPreference = 'Continue'
    & $java '-Dstdout.encoding=UTF-8' -cp "$classesDir;$libsDir\*" (Join-Path $raiz 'ferramentas\VerificarMenus.java') 2>&1 | ForEach-Object { "  $_" } | Out-Host
    $ok = ($LASTEXITCODE -eq 0)
    $ErrorActionPreference = 'Stop'
    if (-not $ok) { throw "Menus desorganizados (veja acima). Corrija antes de gerar o .jar." }
}

# Classes de src\integracoes\java (falam com plugins opcionais): o verificador não as confere contra o Paper.
function Get-ClassesIntegracoes {
    $raizI = Join-Path $raiz 'src\integracoes\java'
    Get-ChildItem $raizI -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object {
        $_.FullName.Substring($raizI.Length + 1) -replace '\\', '/' -replace '\.java$', ''
    }
}

# Classes que vêm de src\moderno\java (nomes internos), para o verificador não conferir nas versões antigas.
function Get-ClassesModernas {
    $raizModerno = Join-Path $raiz 'src\moderno\java'
    Get-ChildItem $raizModerno -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object {
        $_.FullName.Substring($raizModerno.Length + 1) -replace '\\', '/' -replace '\.java$', ''
    }
}

$jarsPaper = @(Get-JarsPaper)
if (-not $jarsPaper) { throw "Nenhum jar do Paper (paper-<versão>-<build>.jar) encontrado na pasta 'paper'." }
$base = $jarsPaper | Where-Object Versao -eq $paperBase | Select-Object -Last 1
if (-not $base) { throw "O jar do Paper $paperBase (versão base) não está na pasta 'paper'." }
$moderno = $jarsPaper | Where-Object Versao -eq $paperModerno | Select-Object -Last 1
if (-not $moderno -and $qtdModerno -gt 0) { throw "O jar do Paper $paperModerno (usado por src\moderno\java) não está na pasta 'paper'." }

if ($Verificar) {
    # 1) o código compila contra cada versão? (a pasta moderna só nas versões >= $paperModerno)
    # 2) o .jar de verdade (base $paperBase + moderno $paperModerno) liga com a API de cada versão?
    $final = Join-Path $build 'verificar\final'
    if (-not (Invoke-Compilar (Get-LibsPaper $base) (Get-LibsPaper $moderno) $final)) { throw "Falha na compilação." }
    Invoke-VerificarMenus $final (Get-LibsPaper $base)
    $ignorar = Join-Path $build 'verificar\modernas.txt'
    [System.IO.File]::WriteAllLines($ignorar, [string[]]@(@(Get-ClassesModernas) + @(Get-ClassesIntegracoes)))
    $ignorarIntegracoes = Join-Path $build 'verificar\integracoes.txt'
    [System.IO.File]::WriteAllLines($ignorarIntegracoes, [string[]]@(Get-ClassesIntegracoes))
    $java = Find-JdkTool 'java'
    $verificador = Join-Path $raiz 'ferramentas\VerificarLigacoes.java'
    $resultado = foreach ($p in $jarsPaper) {
        Write-Host "`n=== Paper $($p.Versao) ===" -ForegroundColor Cyan
        $libsV = Get-LibsPaper $p
        $temModerno = (ConvertTo-Versao $p.Versao) -ge (ConvertTo-Versao $paperModerno)
        $ok = Invoke-Compilar $libsV $(if ($temModerno) { $libsV } else { $null }) (Join-Path $build "verificar\$($p.Versao)")
        Write-Host "Ligações do .jar com a API $($p.Versao):"
        $argsV = @("$verificador", "$libsV", "$final")
        if (-not $temModerno) { $argsV += "$ignorar" } else { $argsV += "$ignorarIntegracoes" }
        $ErrorActionPreference = 'Continue'
        & $java '-Dstdout.encoding=UTF-8' @argsV 2>&1 | ForEach-Object { "$_" } | Out-Host
        $liga = ($LASTEXITCODE -eq 0)
        $ErrorActionPreference = 'Stop'
        [pscustomobject]@{
            Versao   = $p.Versao
            Compila  = if ($ok) { 'sim' } else { 'NÃO' }
            Ligacoes = if ($liga) { 'ok' } else { 'QUEBRADAS' }
            Telas    = if ($temModerno) { 'sim' } else { 'não (só /login no chat)' }
        }
    }
    $resultado | Format-Table -AutoSize | Out-Host
    return
}

# ---------------------------------------------------------------- compilar
Write-Host "Compilando $qtdBase arquivos contra o Paper $paperBase e $qtdModerno contra o Paper $paperModerno (Java $javaAlvo)..."
if (-not (Invoke-Compilar (Get-LibsPaper $base) (Get-LibsPaper $moderno) $classes)) { throw "Falha na compilação." }
Invoke-VerificarMenus $classes (Get-LibsPaper $base)

# ---------------------------------------------------------------- versão final (snapshot só conta se compilou)
$versaoFinal = $versao
if ($Snapshot) {
    $mapa = Read-Contagem
    $n = if ($ZerarContagem -or -not $mapa.Contains($versao)) { 1 } else { $mapa[$versao] + 1 }
    $mapa[$versao] = $n
    $versaoFinal = "$versao-SNAPSHOT-b$n"
}

# ---------------------------------------------------------------- recursos (plugin.yml recebe a versão)
Copy-Item -Recurse -Force (Join-Path $raiz 'src\main\resources\*') $classes
$pluginYml = Join-Path $classes 'plugin.yml'
$conteudo = [System.IO.File]::ReadAllText($pluginYml).Replace('${versao}', $versaoFinal)
[System.IO.File]::WriteAllText($pluginYml, $conteudo, (New-Object System.Text.UTF8Encoding $false))

# ---------------------------------------------------------------- empacotar
New-Item -ItemType Directory -Force $saida | Out-Null
$destino = Join-Path $saida "cpEssencial-$versaoFinal.jar"
if (Test-Path $destino) { Remove-Item -Force $destino }
& $jar --create --file $destino -C $classes .
if ($LASTEXITCODE -ne 0) { throw "Falha ao gerar o .jar." }
if ($Snapshot) {
    Save-Contagem $mapa   # só grava depois que o .jar saiu, para uma falha não "gastar" um número
    # deixa só os 5 snapshots mais recentes desta versão na pasta target
    Get-ChildItem (Join-Path $saida "cpEssencial-$versao-SNAPSHOT-b*.jar") | Sort-Object LastWriteTime -Descending |
        Select-Object -Skip 5 | Remove-Item -Force
    Write-Host "OK -> $destino" -ForegroundColor Yellow
    Write-Host "     SNAPSHOT build $n da versão $versao (para lançar: `$modoSnapshot = `$false no build.ps1, ou .\build.ps1 -Release)" -ForegroundColor Yellow
} else {
    Write-Host "OK -> $destino" -ForegroundColor Green
    Write-Host "     Versão de lançamento $versao (para testes: `$modoSnapshot = `$true no build.ps1, ou .\build.ps1 -Snapshot)" -ForegroundColor Green
}

if ($Servidor) {
    $plugins = Join-Path $Servidor 'plugins'
    New-Item -ItemType Directory -Force $plugins | Out-Null
    Get-ChildItem (Join-Path $plugins 'cpEssencial-*.jar') -ErrorAction SilentlyContinue | Remove-Item -Force
    Copy-Item $destino $plugins
    Write-Host "Copiado para $plugins" -ForegroundColor Green
}
