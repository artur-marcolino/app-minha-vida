/* Relógio de parede parado em 23/12/2026, 10h, para as fotos de tela saírem iguais em qualquer dia. O build.gradle.kts compila e carrega (LD_PRELOAD) só no processo dos testes.
   Só o relógio de parede: o que conta tempo (monotônico, processador) continua de verdade. A libfaketime mexe em todos, e as threads do Java giram em falso: 3 min em vez de segundos. */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <sys/time.h>
#include <time.h>
#define PARADO 1798030800L
static int (*de_verdade)(clockid_t, struct timespec *);
int clock_gettime(clockid_t c, struct timespec *t) {
  if (c == CLOCK_REALTIME || c == CLOCK_REALTIME_COARSE) { t->tv_sec = PARADO; t->tv_nsec = 0; return 0; }
  if (!de_verdade) de_verdade = dlsym(RTLD_NEXT, "clock_gettime");
  return de_verdade(c, t);
}
int gettimeofday(struct timeval *t, void *z) { if (t) { t->tv_sec = PARADO; t->tv_usec = 0; } return 0; }
