#pragma once
// Creste la fiecare firmware nou care trebuie livrat prin OTA (Bridge compara numere).
#define SMEG_FW_VERSION 37
#define SMEG_FW_VERSION_STR "0.37"
// 1 = USB CDC-EEM (cheie PSA 243a:0001, 192.168.0.2); 0 = vechiul modem CDC-ACM + AT + PPP
#define SMEG_USB_EEM 1
