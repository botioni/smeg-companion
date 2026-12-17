#pragma once
#include <stddef.h>

void modlog_init(void);
size_t modlog_dump(char *out, size_t outsz);
