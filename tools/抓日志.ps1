# 抓取闪退日志的辅助脚本
#
# 用法：在 PowerShell 里跑
#     powershell -ExecutionPolicy Bypass -File .\tools\抓日志.ps1
# 然后按提示在模拟器里复现闪退，脚本会把完整日志写到桌面的 crash3.txt
#
# 之所以自己找 adb：Android Studio 不会把 platform-tools 加进 PATH

$ErrorActionPreference = 'Stop'

function Find-Adb {
    $candidates = @()

    if ($env:ANDROID_HOME) { $candidates += (Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe') }
    if ($env:ANDROID_SDK_ROOT) { $candidates += (Join-Path $env:ANDROID_SDK_ROOT 'platform-tools\adb.exe') }
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe') }
    $candidates += 'C:\Android\Sdk\platform-tools\adb.exe'
    $candidates += 'D:\Android\Sdk\platform-tools\adb.exe'

    foreach ($path in $candidates) {
        if (Test-Path -LiteralPath $path) { return $path }
    }
    return $null
}

$adb = Find-Adb
if (-not $adb) {
    Write-Host '没有找到 adb.exe。请把 Android SDK 的 platform-tools 路径告诉我，或手工执行：' -ForegroundColor Yellow
    Write-Host '  & "<你的SDK路径>\platform-tools\adb.exe" logcat -d -v time > crash3.txt'
    exit 1
}

Write-Host "使用 adb：$adb" -ForegroundColor Green

Write-Host '清空日志缓冲...'
& $adb logcat -c

Write-Host ''
Write-Host '现在请在模拟器里复现闪退（比如切到「我的」页）。' -ForegroundColor Cyan
Read-Host '复现完成后，回到这里按回车继续'

$out = Join-Path ([Environment]::GetFolderPath('Desktop')) 'crash3.txt'
& $adb logcat -d -v time > $out

Write-Host ''
Write-Host "完整日志已写入：$out" -ForegroundColor Green

$fatalLines = Select-String -LiteralPath $out -Pattern 'FATAL|AndroidRuntime|Caused by'
Write-Host ''
Write-Host "命中 FATAL / AndroidRuntime / Caused by 的行数：$($fatalLines.Count)" -ForegroundColor Green
if ($fatalLines.Count -gt 0) {
    Write-Host '（把这些行连同上下各 30 行发给我即可）' -ForegroundColor Cyan
}
