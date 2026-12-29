# SPDX-License-Identifier: GPL-3.0-or-later
# HyperEnhanced CLI PC Thin Forwarder (PowerShell 7+)
#
# Forwards commands to on-device `/system/bin/hectl` via `adb shell`, preserving exit codes (0..5).
# If the KernelSU Zygisk module is not yet installed on the device, prints installation guidance
# and offers a minimal online fallback via `adb shell content call` for supported commands.

param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ForwardArgs
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Quote-PosixArg {
    param([Parameter(Mandatory = $true)][string]$Value)
    return "'" + ($Value -replace "'", "'\\''") + "'"
}

function Invoke-Adb {
    param([string[]]$AdbArgs)
    $prefix = @()
    if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_SERIAL)) {
        $prefix += @('-s', $env:ANDROID_SERIAL)
    } elseif (-not [string]::IsNullOrWhiteSpace($env:HECTL_SERIAL)) {
        $prefix += @('-s', $env:HECTL_SERIAL)
    }
    & adb @prefix @AdbArgs
}

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    [Console]::Error.WriteLine('error[1]: adb not found in PATH. Install Android Platform-Tools first.')
    exit 1
}

if ($null -eq $ForwardArgs -or $ForwardArgs.Count -eq 0) {
    $ForwardArgs = @('--help')
}

# Check device connection
$null = Invoke-Adb @('get-state') 2>&1
if ($LASTEXITCODE -ne 0) {
    [Console]::Error.WriteLine('error[4]: No connected Android device found via adb.')
    exit 4
}

# Check if /system/bin/hectl is installed on device
$null = Invoke-Adb @('shell', '[ -x /system/bin/hectl ]') 2>&1
if ($LASTEXITCODE -eq 0) {
    $quoted = ($ForwardArgs | ForEach-Object { Quote-PosixArg $_ }) -join ' '
    Invoke-Adb @('shell', "/system/bin/hectl $quoted")
    exit $LASTEXITCODE
}

# Device does not have /system/bin/hectl installed yet -> warn & minimal online fallback
[Console]::Error.WriteLine('warn: /system/bin/hectl is not installed on the connected device.')
[Console]::Error.WriteLine('hint: Flash APKS/HyperEnhanced-Zygisk-<channel>.zip in KernelSU and reboot.')

$cleanArgs = @($ForwardArgs | Where-Object { $_ -notin @('--json', '--no-color') })
if ($cleanArgs -contains '--offline') {
    [Console]::Error.WriteLine('error[4]: --offline mode requires on-device /system/bin/hectl (KernelSU Zygisk module).')
    exit 4
}

if ($cleanArgs.Count -eq 0 -or $cleanArgs[0] -in @('-h', '--help')) {
    Write-Output 'PC thin forwarder for HyperEnhanced hectl (device binary missing).'
    Write-Output 'Supported fallback online commands without module: health, audit, config dump, switch list, diag bundle.'
    exit 0
}

$method = $null
$argVal = ''
$extras = @('--extra', 'source:s:hectl-pc')

switch ($cleanArgs[0]) {
    { $_ -in @('health', 'status') } {
        $method = 'health'
        if ($cleanArgs.Count -ge 2) {
            $argVal = $cleanArgs[1]
            $extras += @('--extra', "target:s:$argVal")
        }
    }
    'audit' {
        $method = 'audit.list'
        if ($cleanArgs -contains '--denied-only') {
            $extras += @('--extra', 'denied_only:b:true')
        }
    }
    'config' {
        if ($cleanArgs.Count -ge 2 -and $cleanArgs[1] -eq 'dump') {
            $method = 'config.dump'
        }
    }
    'switch' {
        if ($cleanArgs.Count -ge 2 -and $cleanArgs[1] -eq 'list') {
            $method = 'switch.list'
        } elseif ($cleanArgs.Count -ge 3 -and $cleanArgs[1] -eq 'get') {
            $method = 'switch.get'
            $argVal = $cleanArgs[2]
            $extras += @('--extra', "key:s:$argVal")
        }
    }
    'diag' {
        if ($cleanArgs.Count -ge 2 -and $cleanArgs[1] -eq 'bundle') {
            $method = 'diag.bundle'
            $extras += @('--extra', 'format:s:json')
        }
    }
    { $_ -in @('exec', 'shell', 'sh', 'su', 'cmd', 'eval', 'raw') } {
        [Console]::Error.WriteLine('error[3]: Policy denied (-403): arbitrary shell execution is strictly forbidden.')
        exit 3
    }
}

if ($null -eq $method) {
    [Console]::Error.WriteLine("error[4]: Command '$($cleanArgs[0])' requires on-device /system/bin/hectl. Flash APKS/HyperEnhanced-Zygisk-*.zip first.")
    exit 4
}

$contentArgs = @('content', 'call', '--uri', 'content://com.hyper.enhanced.debug', '--method', $method)
if (-not [string]::IsNullOrEmpty($argVal)) {
    $contentArgs += @('--arg', $argVal)
}
$contentArgs += $extras

$quotedFallback = ($contentArgs | ForEach-Object { Quote-PosixArg $_ }) -join ' '
Invoke-Adb @('shell', $quotedFallback)
if ($LASTEXITCODE -ne 0) {
    exit 4
}
exit 0
