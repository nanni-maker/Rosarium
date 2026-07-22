$ErrorActionPreference = "Stop"

$projectRoot = (Get-Location).Path
$outputDirectory = Join-Path $projectRoot "rosarium_cleanup_audit"
$zipPath = Join-Path $projectRoot "rosarium_cleanup_audit.zip"

if (-not (Test-Path (Join-Path $projectRoot "app"))) {
    throw "La cartella corrente non sembra essere la root del progetto Rosarium."
}

if (Test-Path $outputDirectory) {
    Remove-Item $outputDirectory -Recurse -Force
}

if (Test-Path $zipPath) {
    Remove-Item $zipPath -Force
}

New-Item `
    -ItemType Directory `
    -Path $outputDirectory `
    -Force | Out-Null

function Copy-ProjectFile {
    param(
        [Parameter(Mandatory = $true)]
        [string]$RelativePath
    )

    $sourcePath = Join-Path $projectRoot $RelativePath

    if (-not (Test-Path $sourcePath -PathType Leaf)) {
        return
    }

    $destinationPath = Join-Path $outputDirectory $RelativePath
    $destinationDirectory = Split-Path $destinationPath -Parent

    New-Item `
        -ItemType Directory `
        -Path $destinationDirectory `
        -Force | Out-Null

    Copy-Item `
        -Path $sourcePath `
        -Destination $destinationPath `
        -Force
}

$kotlinRoots = @(
    "app\src\main\java",
    "app\src\main\kotlin"
)

foreach ($relativeRoot in $kotlinRoots) {
    $fullRoot = Join-Path $projectRoot $relativeRoot

    if (-not (Test-Path $fullRoot -PathType Container)) {
        continue
    }

    Get-ChildItem `
        -Path $fullRoot `
        -Filter "*.kt" `
        -File `
        -Recurse |
    Sort-Object FullName |
    ForEach-Object {
        $relativePath = $_.FullName.Substring($projectRoot.Length + 1)
        Copy-ProjectFile -RelativePath $relativePath
    }
}

$importantFiles = @(
    "app\src\main\AndroidManifest.xml",
    "app\build.gradle.kts",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradle\libs.versions.toml",
    "app\src\main\res\xml\automotive_app_desc.xml"
)

foreach ($relativePath in $importantFiles) {
    Copy-ProjectFile -RelativePath $relativePath
}

$reportDirectory = Join-Path $outputDirectory "_reports"

New-Item `
    -ItemType Directory `
    -Path $reportDirectory `
    -Force | Out-Null

$allKotlinFiles = @()

foreach ($relativeRoot in $kotlinRoots) {
    $fullRoot = Join-Path $projectRoot $relativeRoot

    if (Test-Path $fullRoot -PathType Container) {
        $allKotlinFiles += Get-ChildItem `
            -Path $fullRoot `
            -Filter "*.kt" `
            -File `
            -Recurse
    }
}

$structureReport = Join-Path $reportDirectory "01_struttura_progetto.txt"

$structureLines = @(
    "ROSARIUM - STRUTTURA PROGETTO"
    "Generato: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
)

$allKotlinFiles |
Sort-Object FullName |
ForEach-Object {
    $relativePath = $_.FullName.Substring($projectRoot.Length + 1)
    $structureLines += $relativePath
}

Set-Content `
    -Path $structureReport `
    -Value $structureLines `
    -Encoding UTF8

$duplicateReport = Join-Path $reportDirectory "02_file_kotlin_duplicati.txt"

$duplicateGroups = $allKotlinFiles |
Group-Object Name |
Where-Object Count -gt 1 |
Sort-Object Name

$duplicateLines = @(
    "ROSARIUM - FILE KOTLIN CON LO STESSO NOME"
    "Generato: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
)

if ($duplicateGroups.Count -eq 0) {
    $duplicateLines += "Nessun nome duplicato."
}
else {
    foreach ($group in $duplicateGroups) {
        $duplicateLines += "[$($group.Name)]"

        foreach ($file in $group.Group) {
            $duplicateLines += "  $($file.FullName.Substring($projectRoot.Length + 1))"
        }

        $duplicateLines += ""
    }
}

Set-Content `
    -Path $duplicateReport `
    -Value $duplicateLines `
    -Encoding UTF8

$referenceReport = Join-Path $reportDirectory "03_riferimenti_architettura.txt"

$patterns = @(
    "RosaryPlaybackService",
    "RosaryMediaLibraryService",
    "PlayerController",
    "RosaryPlaybackGateway",
    "RosaryMediaIds",
    "MediaLibrarySession",
    "MediaSession.Builder",
    "startForegroundService",
    "startService",
    "asset:///"
)

$referenceLines = @(
    "ROSARIUM - RIFERIMENTI ARCHITETTURALI"
    "Generato: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
)

foreach ($pattern in $patterns) {
    $referenceLines += "===== $pattern ====="

    $matches = $allKotlinFiles |
        Select-String `
            -Pattern $pattern `
            -SimpleMatch

    if ($matches) {
        foreach ($match in $matches) {
            $relativePath = $match.Path.Substring($projectRoot.Length + 1)
            $referenceLines += (
                "{0}:{1}: {2}" -f
                $relativePath,
                $match.LineNumber,
                $match.Line.Trim()
            )
        }
    }
    else {
        $referenceLines += "Nessun riferimento."
    }

    $referenceLines += ""
}

Set-Content `
    -Path $referenceReport `
    -Value $referenceLines `
    -Encoding UTF8

$audioDirectory = Join-Path $projectRoot "app\src\main\assets\audio"
$audioReport = Join-Path $reportDirectory "04_asset_audio.txt"

$expectedComastriFiles = @(
    "comastri_gaudiosi.mp3",
    "comastri_dolorosi.mp3",
    "comastri_gloriosi.mp3",
    "comastri_luminosi.mp3"
)

$audioLines = @(
    "ROSARIUM - ASSET AUDIO"
    "Generato: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
    "FILE COMASTRI ATTESI"
)

foreach ($fileName in $expectedComastriFiles) {
    $fullPath = Join-Path $audioDirectory $fileName

    if (Test-Path $fullPath -PathType Leaf) {
        $file = Get-Item $fullPath
        $sizeMb = [math]::Round($file.Length / 1MB, 2)

        $audioLines += "[OK] $fileName - $sizeMb MB"
    }
    else {
        $audioLines += "[MANCANTE] $fileName"
    }
}

$audioLines += ""
$audioLines += "TUTTI GLI MP3 PRESENTI"

if (Test-Path $audioDirectory -PathType Container) {
    $mp3Files = Get-ChildItem `
        -Path $audioDirectory `
        -Filter "*.mp3" `
        -File |
        Sort-Object Name

    if ($mp3Files.Count -eq 0) {
        $audioLines += "Nessun MP3 presente."
    }
    else {
        foreach ($file in $mp3Files) {
            $sizeMb = [math]::Round($file.Length / 1MB, 2)
            $audioLines += "$($file.Name) - $sizeMb MB"
        }
    }
}
else {
    $audioLines += "Cartella audio non trovata."
}

Set-Content `
    -Path $audioReport `
    -Value $audioLines `
    -Encoding UTF8

$assetReferenceReport = Join-Path $reportDirectory "05_riferimenti_mp3_nel_codice.txt"

$assetReferenceLines = @(
    "ROSARIUM - RIFERIMENTI MP3 NEL CODICE"
    "Generato: $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
    ""
)

$assetMatches = $allKotlinFiles |
    Select-String `
        -Pattern "\.mp3|audio/" `
        -AllMatches

if ($assetMatches) {
    foreach ($match in $assetMatches) {
        $relativePath = $match.Path.Substring($projectRoot.Length + 1)

        $assetReferenceLines += (
            "{0}:{1}: {2}" -f
            $relativePath,
            $match.LineNumber,
            $match.Line.Trim()
        )
    }
}
else {
    $assetReferenceLines += "Nessun riferimento MP3 trovato nel codice Kotlin."
}

Set-Content `
    -Path $assetReferenceReport `
    -Value $assetReferenceLines `
    -Encoding UTF8

Compress-Archive `
    -Path "$outputDirectory\*" `
    -DestinationPath $zipPath `
    -CompressionLevel Optimal

Write-Host ""
Write-Host "Audit Rosarium completato."
Write-Host ""
Write-Host "Archivio:"
Write-Host $zipPath
Write-Host ""
Write-Host "Gli MP3 non sono stati inclusi nello ZIP."