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

  A API do Paper é extraída automaticamente do jar na pasta "paper" (o mais recente).
  Ao atualizar o Paper, basta trocar o jar dessa pasta e apagar a pasta .build\libs.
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
    [switch]$VerContagem
)

# ════════════════════════════════ CONFIGURAÇÃO ════════════════════════════════
$versao       = '1.0'     # versão do plugin. Aumente ao começar a próxima (a contagem de snapshot recomeça).
$modoSnapshot = $true     # $true = SNAPSHOT (testes, conta b1, b2...)   $false = LANÇAMENTO (versão final)
$pastaServidor = ''       # opcional: ex. 'C:\meu-server' para copiar o .jar para plugins\ a cada build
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
    $candidatos += Get-ChildItem 'C:\Program Files\Java\jdk-*' -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | ForEach-Object { Join-Path $_.FullName "bin\$nome.exe" }
    foreach ($c in $candidatos) { if (Test-Path $c) { return $c } }
    throw "Ferramenta '$nome' do JDK não encontrada. Instale um JDK 25+ ou defina JAVA_HOME."
}
$javac = Find-JdkTool 'javac'
$jar = Find-JdkTool 'jar'

# ---------------------------------------------------------------- bibliotecas do Paper
if (-not (Test-Path (Join-Path $libs 'paper-api-*.jar')) -or -not (Test-Path (Join-Path $libs 'brigadier-*.jar'))) {
    $paper = Get-ChildItem (Join-Path $raiz 'paper\paper-*.jar') | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $paper) { throw "Nenhum jar do Paper encontrado na pasta 'paper'." }
    # O Paperclip (modo patchonly) prepara todas as bibliotecas sem iniciar o servidor.
    # Na primeira vez ele baixa o jar oficial da Mojang (precisa de internet).
    Write-Host "Preparando bibliotecas a partir de $($paper.Name)..."
    $pc = Join-Path $build 'paperclip'
    New-Item -ItemType Directory -Force $pc, $libs | Out-Null
    $java = Find-JdkTool 'java'
    Push-Location $pc
    try {
        & $java '-Dpaperclip.patchonly=true' -jar $paper.FullName | Out-Host
        if ($LASTEXITCODE -ne 0) { throw "Falha ao preparar as bibliotecas do Paper." }
    } finally { Pop-Location }
    Get-ChildItem (Join-Path $pc 'libraries') -Recurse -Filter *.jar | Copy-Item -Destination $libs -Force
}

# ---------------------------------------------------------------- compilar
if (Test-Path $classes) { Remove-Item -Recurse -Force $classes }
New-Item -ItemType Directory -Force $classes | Out-Null

$fontes = Get-ChildItem (Join-Path $raiz 'src\main\java') -Recurse -Filter *.java | ForEach-Object { '"' + ($_.FullName -replace '\\', '/') + '"' }
$listaFontes = Join-Path $build 'fontes.txt'
[System.IO.File]::WriteAllLines($listaFontes, $fontes)

Write-Host "Compilando $($fontes.Count) arquivos..."
& $javac --release 25 -encoding UTF-8 -nowarn -Xlint:none -proc:none -cp "$libs\*" -d $classes "@$listaFontes"
if ($LASTEXITCODE -ne 0) { throw "Falha na compilação." }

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
