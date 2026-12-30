$ErrorActionPreference = 'Stop'
$core = Join-Path $PSScriptRoot 'core'
if (Test-Path $core) { throw 'Use a fresh checkout. Move the existing core directory aside first.' }
git clone --filter=blob:none --no-checkout https://github.com/PaperMC/Paper.git $core
if ($LASTEXITCODE) { throw 'Paper clone failed' }
git -C $core checkout --detach 287332f2c9591e54bba6373ba9e910f038fa77a2
if ($LASTEXITCODE) { throw 'Paper checkout failed' }
git -C $core apply "$PSScriptRoot/RiftCore-26.4.1.patch"
if ($LASTEXITCODE) { throw 'Paper patch failed' }
Copy-Item "$PSScriptRoot/riftcmd" "$core/paper-server" -Recurse
$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot/core"
try {
    if ((Get-Content gradle.properties) -notcontains 'mcVersion=26.4.1') { throw 'Expected Minecraft 26.4.1' }
    if (!(Select-String -Quiet -Path paper-server/build.gradle.kts -SimpleMatch 'riftcore:server')) { throw 'Missing RiftCore patch' }
    if (!(Test-Path paper-server/src/minecraft/java/net/minecraft/server/MinecraftServer.java)) {
        & ./gradlew.bat --max-workers=4 --no-configuration-cache applyPatches
        if ($LASTEXITCODE) { throw 'Patching failed' }
    }
    $src = 'paper-server/src/minecraft/java'
    $patch = "$PSScriptRoot/RiftCore-network.patch"
    if (!(Select-String -Quiet -Path "$src/net/minecraft/server/players/PlayerList.java" -SimpleMatch 'RiftCore: check visibility')) {
        git -C $src apply $patch
        if ($LASTEXITCODE) { throw 'Network patch failed' }
    }
    git -C $src apply --reverse --check $patch
    if ($LASTEXITCODE) { throw 'Network patch verification failed' }
    $patch = "$PSScriptRoot/RiftCore-simulation.patch"
    if (!(Select-String -Quiet -Path "$src/net/minecraft/world/entity/ai/goal/GoalSelector.java" -SimpleMatch 'WrappedGoal[] lockedFlags')) {
        git -C $src apply $patch
        if ($LASTEXITCODE) { throw 'Simulation patch failed' }
    }
    git -C $src apply --reverse --check $patch
    if ($LASTEXITCODE) { throw 'Simulation patch verification failed' }
    & ./gradlew.bat --max-workers=4 --no-configuration-cache createPaperclipJar
    if ($LASTEXITCODE) { throw 'Server build failed' }
    $jar = @(Get-ChildItem paper-server/build/libs/*paperclip*.jar)
    if ($jar.Count -ne 1) { throw 'Check paper-server/build/libs' }
    New-Item -ItemType Directory -Force ../RiftCore-26.4.1-DEV18 | Out-Null
    Copy-Item $jar[0].FullName ../RiftCore-26.4.1-DEV18/RiftCore-26.4.1.jar
    Get-FileHash ../RiftCore-26.4.1-DEV18/RiftCore-26.4.1.jar
} finally { Pop-Location }
