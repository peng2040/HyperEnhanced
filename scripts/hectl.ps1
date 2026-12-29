# SPDX-License-Identifier: GPL-3.0-or-later
# HyperEnhanced PC-first CLI thin launcher (PowerShell 7+)

param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ForwardArgs
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$EntryScript = Join-Path $PSScriptRoot '..\tools\hectl\hectl.py'
if (-not (Test-Path -LiteralPath $EntryScript)) {
    [Console]::Error.WriteLine("error[1]: hectl entry not found: $EntryScript")
    exit 1
}

$PythonCmd = $null
$PythonPrefix = @()
if (Get-Command python -ErrorAction SilentlyContinue) {
    $PythonCmd = 'python'
} elseif (Get-Command python3 -ErrorAction SilentlyContinue) {
    $PythonCmd = 'python3'
} elseif (Get-Command py -ErrorAction SilentlyContinue) {
    $PythonCmd = 'py'
    $PythonPrefix = @('-3')
} else {
    [Console]::Error.WriteLine('error[1]: Python 3 not found in PATH. Install Python 3.9+ first.')
    exit 1
}

$env:PYTHONIOENCODING = 'utf-8'
if ($null -eq $ForwardArgs) {
    $ForwardArgs = @()
}
& $PythonCmd @PythonPrefix $EntryScript @ForwardArgs
exit $LASTEXITCODE
