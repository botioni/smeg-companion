Set-Location $PSScriptRoot
. C:\Espressif\esp-idf\export.ps1 | Out-Null
# sdkconfig.defaults se aplica doar la generarea sdkconfig: daca sdkconfig-ul vechi nu are
# CONFIG_FATFS_SECTOR_512=y + CONFIG_WL_SECTOR_SIZE_512=y (FF_MAX_SS=512, necesar ca montarea
# SD/FATFS sa incapa in heap), il regeneram.
if (Test-Path sdkconfig) {
    $sc = Get-Content sdkconfig -Raw -ErrorAction SilentlyContinue
    if (($sc -notmatch 'CONFIG_FATFS_SECTOR_512=y') -or ($sc -notmatch 'CONFIG_WL_SECTOR_SIZE_512=y') -or
        ($sc -notmatch 'CONFIG_BT_NIMBLE_SECURITY_ENABLE=y') -or ($sc -notmatch 'CONFIG_BT_NIMBLE_NVS_PERSIST=y') -or
        ($sc -notmatch 'CONFIG_BT_NIMBLE_MAX_BONDS=1')) {
        Remove-Item sdkconfig, sdkconfig.old -ErrorAction SilentlyContinue
    }
}
if ($args -contains "flash") {
    idf.py build flash monitor
} else {
    if (-not (Test-Path sdkconfig)) { idf.py set-target esp32s3 }
    idf.py build
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    python -m esptool --chip esp32s3 merge_bin -o build\smeg_modem_merged.bin --flash_mode dio --flash_freq 80m --flash_size 16MB 0x0 build\bootloader\bootloader.bin 0x8000 build\partition_table\partition-table.bin 0xf000 build\ota_data_initial.bin 0x20000 build\smeg_modem.bin
}
