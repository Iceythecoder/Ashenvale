param(
    [string]$RuneLiteRepository = (Join-Path $env:USERPROFILE '.runelite/repository2'),
    [string]$Output = (Join-Path $PSScriptRoot 'build/alter-pet-mounts.jar'),
    [switch]$Test
)

$ErrorActionPreference = 'Stop'
$jdk = $env:JAVA_HOME
if (!$jdk -or !(Test-Path "$jdk/bin/javac.exe") -or
    (Get-Content "$jdk/release" -ErrorAction SilentlyContinue | Select-String '^JAVA_VERSION="1\.' )) {
    $jdk = (Get-ChildItem "$env:LOCALAPPDATA/AlterToolchain" -Directory -Filter 'jdk-17*' | Select-Object -First 1).FullName
}
if (!$jdk) { throw 'Set JAVA_HOME to a JDK with javac' }
$client = Join-Path $RuneLiteRepository 'client-1.10.50.jar'
$api = Join-Path $RuneLiteRepository 'runelite-api-1.10.50-runtime.jar'
foreach ($dependency in $client, $api) {
    if (!(Test-Path -LiteralPath $dependency)) { throw "Missing RSProx dependency $dependency" }
}

$build = Join-Path ([IO.Path]::GetTempPath()) ('alter-pet-mounts-' + [guid]::NewGuid())
$classes = New-Item -ItemType Directory -Path "$build/classes"
function MavenJar($path) {
    $file = Join-Path $build ([IO.Path]::GetFileName($path))
    & curl.exe -fsSL "https://repo.maven.apache.org/maven2/$path" -o $file
    if ($LASTEXITCODE -ne 0) { throw "Download failed for $path" }
    return $file
}

$lombok = MavenJar 'org/projectlombok/lombok/1.18.30/lombok-1.18.30.jar'
if ((Get-FileHash $lombok).Hash -ne '14151B47582D570B4DE16A147ECE3BDBD19ACE4AEE5BDE3A5578C87DB9ECB998') {
    throw 'Lombok checksum mismatch'
}
$classpath = "$client;$api;$RuneLiteRepository/*"
$sources = @(Get-ChildItem "$PSScriptRoot/src/main/java" -Recurse -Filter '*.java' | Select-Object -ExpandProperty FullName)
& "$jdk/bin/javac.exe" --release 11 -encoding UTF-8 -cp "$classpath;$lombok" -processorpath $lombok -d $classes.FullName @sources
if ($LASTEXITCODE -ne 0) { throw 'Pet Mounts compilation failed' }

if ($Test) {
    $junit = MavenJar 'junit/junit/4.13.2/junit-4.13.2.jar'
    $hamcrest = MavenJar 'org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar'
    $tests = @(Get-ChildItem "$PSScriptRoot/src/test/java" -Recurse -Filter '*Test.java' |
        Where-Object Name -ne 'PetMountsPluginTest.java')
    $testSources = @($tests | Select-Object -ExpandProperty FullName)
    $testNames = @($tests | ForEach-Object { 'com.petmounts.' + $_.BaseName })
    $testClasses = New-Item -ItemType Directory -Path "$build/tests"
    $testClasspath = "$($testClasses.FullName);$($classes.FullName);$PSScriptRoot/src/main/resources;$classpath;$junit;$hamcrest"
    & "$jdk/bin/javac.exe" --release 11 -encoding UTF-8 -cp $testClasspath -d $testClasses.FullName @testSources
    if ($LASTEXITCODE -ne 0) { throw 'Pet Mounts test compilation failed' }
    & "$jdk/bin/java.exe" -cp $testClasspath org.junit.runner.JUnitCore @testNames
    if ($LASTEXITCODE -ne 0) { throw 'Pet Mounts tests failed' }
}

New-Item -ItemType Directory -Force (Split-Path -Parent $Output) | Out-Null
& "$jdk/bin/jar.exe" --create --file $Output -C $classes.FullName . -C "$PSScriptRoot/src/main/resources" . `
    -C $PSScriptRoot LICENSE -C $PSScriptRoot THIRD_PARTY_NOTICES.md -C $PSScriptRoot runelite-plugin.properties
if ($LASTEXITCODE -ne 0) { throw 'Pet Mounts packaging failed' }
Write-Output $Output
