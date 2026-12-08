// Minha Vida · Web Worker da otimização do FSRS-5.
// Roda as 200 iterações de gradiente (Adam) fora da thread principal, sem travar a interface.
import { fOptSync, type PackedHistory } from '../../shared/fsrs-opt.ts';

interface OptRequest {
  P: PackedHistory;
}

type OptMessage =
  | { type: 'progress'; p: number }
  | { type: 'done'; w: number[] }
  | { type: 'error'; message: string };

self.addEventListener('message', (e: MessageEvent<OptRequest>) => {
  try {
    const w = fOptSync(e.data.P, p => {
      const msg: OptMessage = { type: 'progress', p };
      self.postMessage(msg);
    });
    const done: OptMessage = { type: 'done', w };
    self.postMessage(done);
  } catch (err) {
    const msg: OptMessage = {
      type: 'error',
      message: err instanceof Error ? err.message : String(err),
    };
    self.postMessage(msg);
  }
});
