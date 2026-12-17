Set-Location $PSScriptRoot
. C:\Espressif\esp-idf\export.ps1 | Out-Null
if ($args -contains "flash") {
    idf.py build flash monitor
} else {
    idf.py set-target esp32s3
    idf.py build
}
