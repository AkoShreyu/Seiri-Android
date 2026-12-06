param(
    [switch]$Update
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$planPath = Join-Path $repoRoot 'docs\SEIRI_BRIDGE_PLAN.md'
$fixturesDir = Join-Path $PSScriptRoot 'fixtures'
$manifestPath = Join-Path $PSScriptRoot 'contract.sha256'

function Get-LfSha256([string]$text) {
    $normalized = $text -replace "`r`n", "`n"
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($normalized)
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        $hash = $sha.ComputeHash($bytes)
        return ([System.BitConverter]::ToString($hash) -replace '-', '').ToLowerInvariant()
    } finally {
        $sha.Dispose()
    }
}

$planText = [System.IO.File]::ReadAllText($planPath, [System.Text.Encoding]::UTF8) -replace "`r`n", "`n"
$startMarker = "## 5. Protocol / API (v1)"
$endMarker = "`n## 6. PC side"
$startIdx = $planText.IndexOf($startMarker, [System.StringComparison]::Ordinal)
$endIdx = $planText.IndexOf($endMarker, [System.StringComparison]::Ordinal)
if ($startIdx -lt 0 -or $endIdx -le $startIdx) {
    throw "Could not locate §5 bounds in $planPath"
}
$section5 = $planText.Substring($startIdx, $endIdx - $startIdx).TrimEnd("`n") + "`n"

$entries = [System.Collections.Generic.List[string]]::new()
$entries.Add("$(Get-LfSha256 $section5)  docs/SEIRI_BRIDGE_PLAN.md#section-5")

$fixtureFiles = Get-ChildItem -Path $fixturesDir -Filter '*.json' | Sort-Object Name
foreach ($f in $fixtureFiles) {
    $content = [System.IO.File]::ReadAllText($f.FullName, [System.Text.Encoding]::UTF8)
    $entries.Add("$(Get-LfSha256 $content)  docs/seiri-bridge/fixtures/$($f.Name)")
}

$output = ($entries -join "`n") + "`n"

if ($Update) {
    [System.IO.File]::WriteAllText($manifestPath, $output, [System.Text.UTF8Encoding]::new($false))
    Write-Host "Updated $manifestPath ($($entries.Count) entries)."
    exit 0
}

if (-not (Test-Path $manifestPath)) {
    throw "Missing $manifestPath. Run with -Update first."
}

$expected = [System.IO.File]::ReadAllText($manifestPath, [System.Text.Encoding]::UTF8) -replace "`r`n", "`n"
if ($expected -ne $output) {
    Write-Error "Contract drift detected!`nExpected:`n$expected`nActual:`n$output"
    exit 1
}

Write-Host "Contract verified ($($entries.Count) entries match seiri-bridge-contract/1.0)."
