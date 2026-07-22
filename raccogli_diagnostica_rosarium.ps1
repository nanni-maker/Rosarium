$ErrorActionPreference = "Stop"

$projectRoot = (Get-Location).Path
$outputDir = Join-Path $projectRoot "rosarium_diagnostica"
$zipPath = Join-Path $projectRoot "rosarium_diagnostica.zip"
$reportPath = Join-Path $outputDir "verifica_mp3.txt"

$filesToCollect = @(
    "app\src\main\java\com\cambria\rosarium\MainActivity.kt",
    "app\src\main\java\com\cambria\rosarium\media\RosaryMediaLibraryService.kt",
    "app\src\main\java\com\cambria\rosarium\player\RosaryAudioPlayer.kt",
    "app\src\main\java\com\cambria\rosarium\player\PlayerController.kt",
    "app\src\main\AndroidManifest.xml"
)

$expectedMp3Files = @(
    "app\src\main\assets\audio\comastri_gioiosi.mp3",
    "app\src\main\assets\audio\comastri_dolorosi.mp3",
    "app\src\main\assets\audio\comastri_gloriosi.mp3",
    "app\src\main\assets\audio\comastri_luminosi.mp3"
)

if (Test-Path $outputDir) {
    Remove-Item $outputDir -Recurse -Force
}

if (Test-Path $zipPath) {
    Remove-Item $zipPath -Force
}

New-Item -ItemType Directory -Path $outputDir | Out-Null

$missingSourceFiles = @()

foreach ($relativePath in $filesToCollect) {
    $sourcePath = Join-Path $projectRoot $relativePath

    if (Test-Path $sourcePath -PathType Leaf) {
        $destinationPath = Join-Path $outputDir $relativePath
        $destinationDirectory = Split-Path $destinationPath -Parent

        New-Item -ItemType Directory `
            -Path $destinationDirectory `
            -Force | Out-Null

        Copy-Item `
            -Path $sourcePath `
            -Destination $destinationPath `
            -Force
    }
    else {
        $missingSourceFiles += $relativePath
    }
}

$reportLines = @(
    "ROSARIUM - VERIFICA FILE AUDIO"
    "Data: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
)

$missingMp3Files = @()

foreach ($relativePath in $expectedMp3Files) {
    $fullPath = Join-Path $projectRoot $relativePath

    if (Test-Path $fullPath -PathType Leaf) {
        $file = Get-Item $fullPath
        $sizeMb = [math]::Round($file.Length / 1MB, 2)

        $reportLines += "[OK]      $relativePath"
        $reportLines += "          Dimensione: $sizeMb MB"
    }
    else {
        $reportLines += "[MANCANTE] $relativePath"
        $missingMp3Files += $relativePath
    }
}

$reportLines += ""
$reportLines += "ALTRI FILE MP3 PRESENTI NELLA CARTELLA AUDIO"

$audioDirectory = Join-Path $projectRoot "app\src\main\assets\audio"

if (Test-Path $audioDirectory -PathType Container) {
    $allMp3Files = Get-ChildItem `
        -Path $audioDirectory `
        -Filter "*.mp3" `
        -File |
        Sort-Object Name

    if ($allMp3Files.Count -eq 0) {
        $reportLines += "Nessun file MP3 trovato."
    }
    else {
        foreach ($file in $allMp3Files) {
            $sizeMb = [math]::Round($file.Length / 1MB, 2)
            $reportLines += "- $($file.Name) ($sizeMb MB)"
        }
    }
}
else {
    $reportLines += "Cartella audio non trovata: app\src\main\assets\audio"
}

$reportLines += ""
$reportLines += "FILE SORGENTE NON TROVATI"

if ($missingSourceFiles.Count -eq 0) {
    $reportLines += "Nessuno."
}
else {
    foreach ($relativePath in $missingSourceFiles) {
        $reportLines += "- $relativePath"
    }
}

Set-Content `
    -Path $reportPath `
    -Value $reportLines `
    -Encoding UTF8

Compress-Archive `
    -Path "$outputDir\*" `
    -DestinationPath $zipPath `
    -CompressionLevel Optimal

Write-Host ""
Write-Host "Archivio creato:"
Write-Host $zipPath
Write-Host ""

if ($missingMp3Files.Count -eq 0) {
    Write-Host "OK: tutti i quattro file MP3 attesi sono presenti."
}
else {
    Write-Warning "Mancano uno o più file MP3 attesi:"
    $missingMp3Files | ForEach-Object {
        Write-Warning $_
    }
}

if ($missingSourceFiles.Count -gt 0) {
    Write-Warning "Alcuni file sorgente non sono stati trovati."
}

Write-Host ""
Write-Host "Report incluso nello ZIP:"
Write-Host $reportPath