$ErrorActionPreference = "Stop"

$src = "C:\Users\user\smeg\car.html"
$html = [System.IO.File]::ReadAllText($src, [System.Text.Encoding]::UTF8)
$html = [regex]::Replace($html, "var B='[^']*';", "var B='http://10.165.237.41:8080';", 1)
$html = [regex]::Replace($html, "var PB=\d+;", "var PB=999;", 1)

function sh([string]$cmd, [int]$ms = 8000) {
    $u = "http://100.66.4.51:8080/api/sh?cmd=" + [uri]::EscapeDataString($cmd) + "&ms=$ms"
    try { return (Invoke-WebRequest -Uri $u -UseBasicParsing -TimeoutSec 40).Content }
    catch { return "ERR " + $_.Exception.Message }
}

"open: " + (sh 'f=fopen("/USER_DATA/internet_user/our.html","w")' 8000)

$chunk = 100
$total = [math]::Ceiling($html.Length / $chunk)
"chunks: $total  (len $($html.Length))"

for ($k = 0; $k -lt $html.Length; $k += $chunk) {
    $part = $html.Substring($k, [Math]::Min($chunk, $html.Length - $k))
    $part = $part.Replace('\', '\\').Replace('"', '\"').Replace('%', '%%').Replace("`r", '').Replace("`n", '\n')
    $r = sh ('fprintf(f,"' + $part + '")') 8000
    $i = [math]::Floor($k / $chunk) + 1
    if ($i % 20 -eq 0) { "  $i / $total" }
    if ($r -match "C interp:" -or $r -match "value = -1") { "ERR la $i : $r"; break }
}

"close: " + (sh 'fclose(f)' 8000)
"size: " + (sh 'f=fopen("/USER_DATA/internet_user/our.html","r")' 5000)
"seek: " + (sh 'fseek(f,0,2)' 5000)
"tell: " + (sh 'ftell(f)' 5000)
"close2: " + (sh 'fclose(f)' 5000)
"ls: " + (sh 'ls("/USER_DATA/internet_user")' 6000)
