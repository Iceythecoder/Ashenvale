$ErrorActionPreference = 'Stop'
$repository = Join-Path $env:USERPROFILE '.runelite/repository2'
$clientJar = Join-Path $repository 'client-1.10.50.jar'
$apiJar = Join-Path $repository 'runelite-api-1.10.50-runtime.jar'
$guiceJar = Join-Path $repository 'guice-4.1.0-no_aop.jar'
foreach ($dependency in $clientJar, $apiJar, $guiceJar) {
    if (!(Test-Path -LiteralPath $dependency)) { throw "Missing RuneLite dependency $dependency" }
}
$jdk = $env:JAVA_HOME
if (!$jdk -or !(Test-Path "$jdk/bin/javac.exe")) {
    $jdk = (Get-ChildItem "$env:LOCALAPPDATA/AlterToolchain" -Directory -Filter 'jdk-17*' | Select-Object -First 1).FullName
}
if (!$jdk -or !(Test-Path "$jdk/bin/javac.exe")) { throw 'Set JAVA_HOME to a JDK with javac' }
$build = Join-Path ([IO.Path]::GetTempPath()) ('alter-quest-outline-' + [guid]::NewGuid())
New-Item -ItemType Directory -Force $build | Out-Null
$sources = @(
    (Join-Path $PSScriptRoot 'QuestOutlinePlugin.java')
    (Join-Path $PSScriptRoot 'ObjectiveTrackerOverlay.java')
    (Join-Path $PSScriptRoot 'RapidStrikeOverlay.java')
    (Join-Path $PSScriptRoot 'LumbridgeHighlightOverlay.java')
    (Join-Path $PSScriptRoot 'SigilCooldownOverlay.java')
    (Join-Path $PSScriptRoot 'AbilityCooldownBar.java')
    (Join-Path $PSScriptRoot 'AbilityHotkeys.java')
    (Join-Path $PSScriptRoot 'MageGroundTargetOverlay.java')
    (Join-Path $PSScriptRoot 'WarriorImpactOverlay.java')
)
& "$jdk/bin/javac.exe" --release 11 -cp ($clientJar, $apiJar, $guiceJar -join ';') -d $build @sources
if ($LASTEXITCODE -ne 0) { throw 'Quest outline compilation failed' }
$jar = Join-Path $build 'alter-quest-outline.jar'
& "$jdk/bin/jar.exe" --create --file $jar -C $build .
if ($LASTEXITCODE -ne 0) { throw 'Quest outline packaging failed' }
# RSProx's patched RuneLite uses .rlcustom for its client data.
foreach ($profile in '.rlcustom', '.runelite') {
    $plugins = Join-Path $env:USERPROFILE "$profile/sideloaded-plugins"
    New-Item -ItemType Directory -Force $plugins | Out-Null
    $destination = Join-Path $plugins 'alter-quest-outline.jar'
    Copy-Item -LiteralPath $jar -Destination $destination -Force
    Write-Output "Installed $destination"
}
