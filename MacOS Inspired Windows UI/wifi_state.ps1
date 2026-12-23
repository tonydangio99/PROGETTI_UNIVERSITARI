param([string]$Mode = 'on')
$ErrorActionPreference = 'SilentlyContinue'

# Make text JSON-safe (special characters -> \uXXXX)
function Esc([string]$t) {
  $sb = New-Object System.Text.StringBuilder
  foreach ($c in $t.ToCharArray()) {
    $n = [int]$c
    if ($n -gt 126 -or $n -lt 32 -or $c -eq '"' -or $c -eq '\') {
      [void]$sb.AppendFormat('\u{0:x4}', $n)
    } else {
      [void]$sb.Append($c)
    }
  }
  $sb.ToString()
}

function Fmt([double]$bps) {
  if ($bps -lt 0) { $bps = 0 }
  if ($bps -ge 1MB) { '{0:N1} MB/s' -f ($bps / 1MB) } else { '{0:N0} KB/s' -f ($bps / 1KB) }
}

$wlan = netsh wlan show interfaces | Out-String
$ssid = ''
if ($wlan -match '(?m)^\s*SSID\s*:\s*(.+?)\s*$') { $ssid = $Matches[1] }

# Mode "off": print something only when NOT connected
if ($Mode -eq 'off') {
  if (-not $ssid) { Write-Output 'Disconnected' }
  exit
}

# Mode "on": print only when connected
if (-not $ssid) { exit }

$signal = '?'
if ($wlan -match '(\d+)%') { $signal = $Matches[1] + '%' }

$rate = '?'
$m = [regex]::Matches($wlan, '\(Mbps\)\s*:\s*([\d.,]+)')
if ($m.Count -gt 0) { $rate = $m[0].Groups[1].Value + ' Mbps' }

$down = '-'; $up = '-'
$ad = [System.Net.NetworkInformation.NetworkInterface]::GetAllNetworkInterfaces() |
  Where-Object { $_.NetworkInterfaceType -eq 'Wireless80211' -and $_.OperationalStatus -eq 'Up' } |
  Select-Object -First 1
if ($ad) {
  $st = $ad.GetIPStatistics()
  if ($st) {
    $f = Join-Path $env:TEMP 'yasb_wifi_stats2.txt'
    $now = [DateTime]::UtcNow
    if (Test-Path $f) {
      $p = (Get-Content $f -Raw).Trim().Split(' ')
      if ($p.Count -eq 3) {
        $dt = ($now - [DateTime]::new([long]$p[0], [DateTimeKind]::Utc)).TotalSeconds
        if ($dt -gt 0.5 -and $dt -lt 60) {
          $down = Fmt (([double]$st.BytesReceived - [double]$p[1]) / $dt)
          $up   = Fmt (([double]$st.BytesSent     - [double]$p[2]) / $dt)
        }
      }
    }
    Set-Content -Path $f -Value ('{0} {1} {2}' -f $now.Ticks, $st.BytesReceived, $st.BytesSent)
  }
}

Write-Output ('{"ssid":"' + (Esc $ssid) + '","signal":"' + $signal + '","rate":"' + $rate + '","down":"' + $down + '","up":"' + $up + '"}')
