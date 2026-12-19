$ErrorActionPreference = 'Stop'
$repository = Join-Path $env:USERPROFILE '.runelite/repository2'
$dependencies = @('client-1.10.50.jar', 'runelite-api-1.10.50-runtime.jar', 'guice-4.1.0-no_aop.jar') |
    ForEach-Object { (Resolve-Path -LiteralPath (Join-Path $repository $_)).Path }
$jdk = (Get-ChildItem "$env:LOCALAPPDATA/AlterToolchain" -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue | Select-Object -First 1).FullName
if (!$jdk -or !(Test-Path "$jdk/bin/javac.exe")) {
    $jdk = $env:JAVA_HOME
}
if (!$jdk -or !(Test-Path "$jdk/bin/javac.exe")) { throw 'Set JAVA_HOME to a JDK with javac' }
$build = Join-Path ([IO.Path]::GetTempPath()) ('alter-color-picker-' + [guid]::NewGuid())
$classes = Join-Path $build 'classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$sources = (Get-ChildItem -LiteralPath $PSScriptRoot -Filter '*.java').FullName
& "$jdk/bin/javac.exe" --release 11 -cp ($dependencies -join ';') -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'Color Picker compilation failed' }
$jar = Join-Path $build 'alter-color-picker.jar'
& "$jdk/bin/jar.exe" --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Color Picker packaging failed' }
$plugins = Join-Path $env:USERPROFILE '.rlcustom/sideloaded-plugins'
New-Item -ItemType Directory -Force $plugins | Out-Null
$destination = Join-Path $plugins 'alter-color-picker.jar'
Copy-Item -LiteralPath $jar -Destination $destination -Force
Write-Output "Installed $destination"
