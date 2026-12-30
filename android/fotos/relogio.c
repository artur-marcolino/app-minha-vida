/* Relógio de parede parado em 23/12/2026, 10h, para as fotos de tela saírem iguais em qualquer dia. O build.gradle.kts compila e carrega (LD_PRELOAD) só no processo dos testes.
   Só o relógio de parede: o que conta tempo (monotônico, processador) continua de verdade. A libfaketime mexe em todos, e as threads do Java giram em falso: 3 min em vez de segundos. */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/time.h>
#include <time.h>
#include <unistd.h>
#define PARADO 1798030800L
static int (*de_verdade)(clockid_t, struct timespec *);
int clock_gettime(clockid_t c, struct timespec *t) {
  if (c == CLOCK_REALTIME || c == CLOCK_REALTIME_COARSE) { t->tv_sec = PARADO; t->tv_nsec = 0; return 0; }
  if (!de_verdade) de_verdade = dlsym(RTLD_NEXT, "clock_gettime");
  return de_verdade(c, t);
}
int gettimeofday(struct timeval *t, void *z) { if (t) { t->tv_sec = PARADO; t->tv_usec = 0; } return 0; }
/* Os testes do computador rodam várias classes ao mesmo tempo, cada uma num processo: antes de o Java nascer, a pasta de dados (MV_PASTA) vira uma só dele. O filho herda a marca e não abre outra. */
__attribute__((constructor)) static void pasta_so_minha(void) {
  const char *p = getenv("MV_PASTA"); char d[4096];
  if (!p || !*p || getenv("MV_PASTA_DE_TODOS")) return;
  snprintf(d, sizeof d, "%s/%d", p, (int)getpid()); setenv("MV_PASTA_DE_TODOS", p, 1); setenv("MV_PASTA", d, 1);
}
