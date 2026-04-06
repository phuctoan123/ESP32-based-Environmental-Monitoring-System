param(
  [Parameter(Mandatory=$false)][string]$XlsxPath = "$PSScriptRoot\..\data\esp32_sensor_log.xlsx",
  [Parameter(Mandatory=$false)][string]$OutJsonPath = "$PSScriptRoot\..\app\src\main\assets\forecast_model.json",
  [Parameter(Mandatory=$false)][int]$HorizonSeconds = 60,
  [Parameter(Mandatory=$false)][int]$SampleSeconds = 2,
  [Parameter(Mandatory=$false)][double]$RidgeLambda = 1e-3
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Get-SharedStrings([System.IO.Compression.ZipArchive]$zip) {
  $entry = $zip.GetEntry("xl/sharedStrings.xml")
  if (-not $entry) { return @() }
  $xml = New-Object xml
  $sr = New-Object System.IO.StreamReader($entry.Open())
  try { $xml.Load($sr) } finally { $sr.Dispose() }
  $ns = New-Object System.Xml.XmlNamespaceManager($xml.NameTable)
  $ns.AddNamespace("s", "http://schemas.openxmlformats.org/spreadsheetml/2006/main")
  $out = @()
  foreach ($si in $xml.SelectNodes("//s:si", $ns)) {
    $tNodes = $si.SelectNodes(".//s:t", $ns)
    $text = ""
    foreach ($t in $tNodes) { $text += $t.InnerText }
    $out += $text
  }
  return $out
}

function Get-FirstSheetPath([System.IO.Compression.ZipArchive]$zip) {
  # Prefer sheet1.xml
  $sheet1 = $zip.GetEntry("xl/worksheets/sheet1.xml")
  if ($sheet1) { return "xl/worksheets/sheet1.xml" }
  # Fallback: first sheet xml
  $first = $zip.Entries | Where-Object { $_.FullName -like "xl/worksheets/sheet*.xml" } | Sort-Object FullName | Select-Object -First 1
  if (-not $first) { throw "No worksheets found in XLSX." }
  return $first.FullName
}

function Read-SheetRows([string]$xlsxPath) {
  Add-Type -AssemblyName System.IO.Compression.FileSystem | Out-Null
  Add-Type -AssemblyName System.IO.Compression | Out-Null
  $fs = [System.IO.File]::OpenRead($xlsxPath)
  $zip = New-Object System.IO.Compression.ZipArchive($fs, [System.IO.Compression.ZipArchiveMode]::Read, $false)
  try {
    $shared = Get-SharedStrings $zip
    $sheetPath = Get-FirstSheetPath $zip
    $entry = $zip.GetEntry($sheetPath)
    if (-not $entry) { throw "Sheet not found: $sheetPath" }

    $xml = New-Object xml
    $sr = New-Object System.IO.StreamReader($entry.Open())
    try { $xml.Load($sr) } finally { $sr.Dispose() }

    $ns = New-Object System.Xml.XmlNamespaceManager($xml.NameTable)
    $ns.AddNamespace("s", "http://schemas.openxmlformats.org/spreadsheetml/2006/main")

    $rows = @()
    foreach ($row in $xml.SelectNodes("//s:sheetData/s:row", $ns)) {
      $cells = @{}
      foreach ($c in $row.SelectNodes("s:c", $ns)) {
        $r = $c.GetAttribute("r")
        if (-not $r) { continue }
        $t = $c.GetAttribute("t")
        $vNode = $c.SelectSingleNode("s:v", $ns)
        if (-not $vNode) { continue }
        $vRaw = $vNode.InnerText
        if ($t -eq "s") {
          $idx = [int]$vRaw
          $cells[$r] = $shared[$idx]
        } else {
          $cells[$r] = $vRaw
        }
      }
      $rows += ,$cells
    }
    return $rows
  } finally {
    $zip.Dispose()
    $fs.Dispose()
  }
}

function Col-Index([string]$cellRef) {
  # "A1" -> A; "AA1" -> AA
  $col = ($cellRef -replace "\d","")
  $sum = 0
  foreach ($ch in $col.ToCharArray()) {
    $sum = $sum * 26 + ([int][char]::ToUpper($ch) - [int][char]'A' + 1)
  }
  return $sum
}

function Build-Table($rows) {
  if ($rows.Count -lt 2) { throw "Not enough rows in sheet." }

  # Map header by column index using first row.
  $headerRow = $rows[0]
  $headerByCol = @{}
  foreach ($k in $headerRow.Keys) {
    $colIdx = Col-Index $k
    $headerByCol[$colIdx] = $headerRow[$k].Trim()
  }

  $data = @()
  for ($i = 1; $i -lt $rows.Count; $i++) {
    $r = $rows[$i]
    $obj = @{}
    foreach ($k in $r.Keys) {
      $colIdx = Col-Index $k
      $name = $headerByCol[$colIdx]
      if (-not $name) { continue }
      $obj[$name] = $r[$k]
    }
    if ($obj.Count -gt 0) { $data += ,$obj }
  }
  return $data
}

function To-Double($v) {
  if ($null -eq $v) { return $null }
  $s = [string]$v
  if ([string]::IsNullOrWhiteSpace($s)) { return $null }
  return [double]::Parse($s, [System.Globalization.CultureInfo]::InvariantCulture)
}

function Ridge-Fit([double[][]]$X, [double[]]$y, [double]$lambda) {
  $n = $X.Length
  $p = $X[0].Length

  # XtX and Xty
  $XtX = New-JaggedMatrix $p $p
  $Xty = New-Object 'double[]' $p

  for ($i = 0; $i -lt $n; $i++) {
    $xi = $X[$i]
    $yi = $y[$i]
    for ($a = 0; $a -lt $p; $a++) {
      $Xty[$a] += $xi[$a] * $yi
      for ($b = 0; $b -lt $p; $b++) {
        $XtX[$a][$b] += $xi[$a] * $xi[$b]
      }
    }
  }

  for ($d = 0; $d -lt $p; $d++) {
    $XtX[$d][$d] += $lambda
  }

  return Solve-LinearSystem $XtX $Xty
}

function New-JaggedMatrix([int]$rows, [int]$cols) {
  $m = New-Object 'double[][]' $rows
  for ($i = 0; $i -lt $rows; $i++) {
    $m[$i] = New-Object 'double[]' $cols
  }
  return $m
}

function Solve-LinearSystem([double[][]]$A, [double[]]$b) {
  $n = $b.Length
  # Augmented matrix
  $M = New-JaggedMatrix $n ($n + 1)
  for ($i = 0; $i -lt $n; $i++) {
    for ($j = 0; $j -lt $n; $j++) { $M[$i][$j] = $A[$i][$j] }
    $M[$i][$n] = $b[$i]
  }

  for ($k = 0; $k -lt $n; $k++) {
    # Pivot
    $maxRow = $k
    $maxVal = [Math]::Abs($M[$k][$k])
    for ($r = $k + 1; $r -lt $n; $r++) {
      $v = [Math]::Abs($M[$r][$k])
      if ($v -gt $maxVal) { $maxVal = $v; $maxRow = $r }
    }
    if ($maxVal -lt 1e-12) { throw "Singular matrix." }
    if ($maxRow -ne $k) {
      $tmpRow = $M[$k]
      $M[$k] = $M[$maxRow]
      $M[$maxRow] = $tmpRow
    }

    # Normalize row
    $pivot = $M[$k][$k]
    for ($c = $k; $c -lt $n + 1; $c++) { $M[$k][$c] /= $pivot }

    # Eliminate
    for ($r = 0; $r -lt $n; $r++) {
      if ($r -eq $k) { continue }
      $factor = $M[$r][$k]
      if ([Math]::Abs($factor) -lt 1e-12) { continue }
      for ($c = $k; $c -lt $n + 1; $c++) {
        $M[$r][$c] -= $factor * $M[$k][$c]
      }
    }
  }

  $x = New-Object 'double[]' $n
  for ($i = 0; $i -lt $n; $i++) { $x[$i] = $M[$i][$n] }
  return $x
}

Write-Host "Reading XLSX: $XlsxPath"
$rows = Read-SheetRows $XlsxPath
$table = Build-Table $rows

$horizonSteps = [int]([Math]::Round($HorizonSeconds / $SampleSeconds))
if ($horizonSteps -lt 1) { throw "Invalid horizonSteps" }

# Expect columns written by exporter: timestampMs,deviceIp,temperature,humidity,deltaTemp,buzzerState,light
$temps = @()
$hums = @()
$deltas = @()
$lights = @()

foreach ($r in $table) {
  $t = To-Double $r["temperature"]
  $h = To-Double $r["humidity"]
  $d = To-Double $r["deltaTemp"]
  $l = [string]($r["light"])
  if ($null -eq $t -or $null -eq $h -or $null -eq $d) { continue }
  $temps += $t
  $hums += $h
  $deltas += $d
  $lights += $l
}

if ($temps.Count -lt ($horizonSteps + 10)) { throw "Not enough data rows to train for horizonSteps=$horizonSteps" }

$X = @()
$yTemp = @()
$yHum = @()

for ($i = 0; $i -lt ($temps.Count - $horizonSteps); $i++) {
  $lightBright = 0.0
  if ($lights[$i] -and ($lights[$i].Trim().ToUpper() -in @("SANG","BRIGHT","TRUE","1"))) { $lightBright = 1.0 }

  # Feature order: [1, temp, hum, deltaTemp, lightBright]
  $X += ,([double[]]@(1.0, $temps[$i], $hums[$i], $deltas[$i], $lightBright))
  $yTemp += $temps[$i + $horizonSteps]
  $yHum += $hums[$i + $horizonSteps]
}

Write-Host "Training samples: $($X.Count)  horizonSteps=$horizonSteps"
$wTemp = Ridge-Fit $X $yTemp $RidgeLambda
$wHum = Ridge-Fit $X $yHum $RidgeLambda

$model = [ordered]@{
  tempWeights = $wTemp
  humWeights  = $wHum
}

$json = ($model | ConvertTo-Json -Depth 4)
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $OutJsonPath) | Out-Null
Set-Content -Path $OutJsonPath -Value $json -Encoding UTF8

Write-Host "Wrote model: $OutJsonPath"
Write-Host "tempWeights: $($wTemp -join ', ')"
Write-Host "humWeights:  $($wHum -join ', ')"
