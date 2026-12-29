#pragma once

// RAM watchdog: urmareste heap-ul liber si elibereaza resursele optionale (loguri in RAM,
// framebuffer LCD); daca memoria ramane critic de mica, reseteaza ESP-ul la o stare curata.
void ramwdt_start(void);
