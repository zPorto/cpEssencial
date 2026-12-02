<#
  Baixa os .jar de servidor (Paper, Purpur, Folia...) das versões que o cpEssencial suporta, para testar a
  compatibilidade. Usa a API do mcjars.app (https://mcjars.app), que lista as builds de cada tipo de servidor, e
  baixa sempre a build mais recente de cada versão.

    .\ferramentas\baixar-jars.ps1                               Purpur e Folia, nas versões da pasta "paper"
    .\ferramentas\baixar-jars.ps1 -Tipos PURPUR                  só o Purpur
    .\ferramentas\baixar-jars.ps1 -Tipos FOLIA -Versoes 26.3     só o Folia 26.3
    .\ferramentas\baixar-jars.ps1 -Tipos PAPER                   atualiza também a pasta "paper" (base da compilação)
    .\ferramentas\baixar-jars.ps1 -Listar                        só mostra o que existe, sem baixar

  Os jars vão para <tipo>\<tipo>-<versão>-<build>.jar (como a pasta "paper", que o build.ps1 usa).
  Versões que o tipo não tem (ex.: o Folia não tem 1.21.1) são puladas com um aviso. Um jar que já está na pasta não é
  baixado de novo; o de uma build mais antiga da mesma versão é apagado.

  Segurança: cada download é conferido pelo tamanho informado pelo mcjars e, quando o site oficial publica, pelo hash
  (SHA-256 que vem na URL do PaperMC, MD5 da API do Purpur). Se não bater, o arquivo é apagado.
  Os jars de servidor não podem ser redistribuídos: a pasta de cada tipo fica fora do git (o script a acrescenta no .gitignore).
#>
param(
    [string[]]$Tipos = @('PURPUR', 'FOLIA'),
    # Vazio = as versões que o plugin suporta (as que estão na pasta "paper").
    [string[]]$Versoes = @(),
    [switch]$Listar
)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot -Parent
$api = 'https://mcjars.app/api/v2/builds'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

if (-not $Versoes) {
    $Versoes = Get-ChildItem (Join-Path $raiz 'paper') -Filter 'paper-*.jar' -ErrorAction SilentlyContinue |
        ForEach-Object { if ($_.Name -match '^paper-(.+)-(\d+)\.jar$') { $Matches[1] } } | Sort-Object -Unique
    if (-not $Versoes) { throw 'Nenhuma versão encontrada na pasta "paper". Use -Versoes 1.21.1,26.3' }
}

function Get-Hash([string]$arquivo, [string]$algoritmo) {
    (Get-FileHash -Path $arquivo -Algorithm $algoritmo).Hash.ToLowerInvariant()
}

$resumo = @()
foreach ($tipo in $Tipos) {
    $tipo = $tipo.ToUpperInvariant()
    $nome = $tipo.ToLowerInvariant()
    $pasta = Join-Path $raiz $nome
    # a pasta de cada tipo fica fora do git (jars de servidor não podem ser redistribuídos)
    $gitignore = Join-Path $raiz '.gitignore'
    if ((Test-Path $gitignore) -and -not ((Get-Content $gitignore -Encoding UTF8) -contains "$nome/")) {
        Add-Content -Path $gitignore -Value "$nome/" -Encoding UTF8
    }
    Write-Host "`n=== $tipo ===" -ForegroundColor Cyan
    try {
        $todas = (Invoke-RestMethod -Uri "$api/$tipo" -TimeoutSec 60).builds
    } catch {
        Write-Warning "Não consegui consultar o mcjars para $tipo`: $($_.Exception.Message)"
        continue
    }
    foreach ($v in $Versoes) {
        $info = $todas.$v
        if (-not $info -or -not $info.latest.jarUrl) {
            Write-Host "  $v`: não existe build de $tipo (pulado)" -ForegroundColor DarkGray
            $resumo += [pscustomobject]@{ Tipo = $tipo; Versao = $v; Build = '-'; Resultado = 'não existe' }
            continue
        }
        $b = $info.latest
        $build = $b.buildNumber
        $destino = Join-Path $pasta "$nome-$v-$build.jar"
        if ($Listar) {
            Write-Host "  $v`: build $build ($([math]::Round($b.jarSize / 1MB, 1)) MB, Java $($info.java))"
            $resumo += [pscustomobject]@{ Tipo = $tipo; Versao = $v; Build = $build; Resultado = 'disponível' }
            continue
        }
        New-Item -ItemType Directory -Force $pasta | Out-Null
        if ((Test-Path $destino) -and (Get-Item $destino).Length -eq $b.jarSize) {
            Write-Host "  $v`: build $build já baixada"
            $resumo += [pscustomobject]@{ Tipo = $tipo; Versao = $v; Build = $build; Resultado = 'já tinha' }
            continue
        }
        Write-Host "  $v`: baixando build $build ($([math]::Round($b.jarSize / 1MB, 1)) MB)..."
        $tmp = "$destino.baixando"
        try {
            Invoke-WebRequest -Uri $b.jarUrl -OutFile $tmp -TimeoutSec 600 -UseBasicParsing
            $tamanho = (Get-Item $tmp).Length
            if ($b.jarSize -and $tamanho -ne $b.jarSize) { throw "tamanho diferente ($tamanho, esperado $($b.jarSize))" }
            if ($b.jarUrl -match '/objects/([0-9a-f]{64})/') {
                if ((Get-Hash $tmp 'SHA256') -ne $Matches[1]) { throw 'SHA-256 não confere' }
            } elseif ($tipo -eq 'PURPUR') {
                $md5 = (Invoke-RestMethod -Uri "https://api.purpurmc.org/v2/purpur/$v/$build" -TimeoutSec 60).md5
                if ($md5 -and (Get-Hash $tmp 'MD5') -ne $md5.ToLowerInvariant()) { throw 'MD5 não confere' }
            }
            Move-Item -Force $tmp $destino
            # builds antigas da mesma versão saem (fica só a mais nova)
            Get-ChildItem $pasta -Filter "$nome-$v-*.jar" | Where-Object { $_.FullName -ne $destino } | Remove-Item -Force
            $resumo += [pscustomobject]@{ Tipo = $tipo; Versao = $v; Build = $build; Resultado = 'baixado e conferido' }
        } catch {
            if (Test-Path $tmp) { Remove-Item -Force $tmp }
            Write-Warning "  $v`: falhou ($($_.Exception.Message))"
            $resumo += [pscustomobject]@{ Tipo = $tipo; Versao = $v; Build = $build; Resultado = "FALHOU: $($_.Exception.Message)" }
        }
    }
}
$resumo | Format-Table -AutoSize | Out-String | Write-Host
