/* Roda antes de tudo em cada quadro da página, nos três sistemas. Não é ponte: não fala com o app, só tira e troca coisas do próprio navegador. */
(() => { 'use strict';
  // conexão direta entre máquinas: passaria por fora da trava da internet
  for (const n of ['RTCPeerConnection', 'webkitRTCPeerConnection', 'RTCDataChannel', 'WebTransport', 'WebSocketStream']) try { Object.defineProperty(window, n, { value: undefined, writable: false, configurable: false }); } catch (e) {}
  // o que o WebView do Android põe a mais que um navegador comum
  try { delete window.android; } catch (e) {}
  // a página não tem onde guardar: muitas param no primeiro localStorage que dá erro. Este vive só enquanto ela está aberta
  const guarda = () => { const m = new Map(); const f = { getItem: k => m.has(String(k)) ? m.get(String(k)) : null, setItem: (k, v) => { m.set(String(k), String(v)); }, removeItem: k => { m.delete(String(k)); }, clear: () => m.clear(), key: i => [...m.keys()][i] ?? null };
    return new Proxy(f, { get: (o, k) => k === 'length' ? m.size : typeof k === 'symbol' ? undefined : k in o ? o[k] : m.get(k), set: (o, k, v) => { m.set(String(k), String(v)); return true; }, deleteProperty: (o, k) => { m.delete(String(k)); return true; }, has: (o, k) => k in o || m.has(k), ownKeys: () => [...m.keys()], getOwnPropertyDescriptor: (o, k) => m.has(k) ? { value: m.get(k), writable: true, enumerable: true, configurable: true } : undefined }); };
  for (const n of ['localStorage', 'sessionStorage']) try { Object.defineProperty(window, n, { value: guarda(), configurable: true }); } catch (e) {}
  try { Object.defineProperty(document, 'cookie', { get: () => '', set: () => {}, configurable: true }); } catch (e) {}
})();
