// Avisos do GNOME com botões. Roda no gjs, que vem com ele: o notify-send do Ubuntu 26.04 não manda os botões.
// Entra uma linha JSON por ordem: {chave, titulo, texto, botoes} mostra (ou troca a de mesma chave), {tirar: chave} tira. Sai {chave, acao}.
// Quando o programa fecha ou cai, a entrada acaba e os avisos saem junto: botão que ninguém escuta não fica na tela.
const { Gio, GLib } = imports.gi;
const N = 'org.freedesktop.Notifications', P = '/org/freedesktop/Notifications', bus = Gio.DBus.session, ids = new Map(), laco = new GLib.MainLoop(null, false);
const chamar = (m, v) => bus.call_sync(N, P, N, m, v, null, Gio.DBusCallFlags.NONE, 5000, null);
const donoDe = id => [...ids].find(([, i]) => i === id)?.[0];
const escapar = t => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const tirar = chave => { const id = ids.get(chave); ids.delete(chave); if (id) try { chamar('CloseNotification', new GLib.Variant('(u)', [id])); } catch (e) { printerr(e.message); } };
function mostrar(o) {
  const acoes = ['default', 'Abrir', ...(o.botoes ? ['sim', 'Aprovar', 'nao', 'Recusar'] : [])];
  // urgente: o GNOME mantém na tela, com os botões à vista, até ele responder
  const dicas = { urgency: new GLib.Variant('y', o.botoes ? 2 : 1), 'image-path': new GLib.Variant('s', ARGV[0]) };
  const [id] = chamar('Notify', new GLib.Variant('(susssasa{sv}i)', ['Minha Vida', ids.get(o.chave) || 0, '', o.titulo, escapar(o.texto), acoes, dicas, -1])).deepUnpack();
  ids.set(o.chave, id);
}
bus.signal_subscribe(N, N, 'ActionInvoked', P, null, Gio.DBusSignalFlags.NONE, (c, s, p, i, g, v) => {
  const [id, acao] = v.deepUnpack(), chave = donoDe(id);
  if (chave) print(JSON.stringify({ chave, acao: acao === 'default' ? 'abrir' : acao }));
});
bus.signal_subscribe(N, N, 'NotificationClosed', P, null, Gio.DBusSignalFlags.NONE, (c, s, p, i, g, v) => { const chave = donoDe(v.deepUnpack()[0]); if (chave) ids.delete(chave); });
let Entrada;
try { Entrada = imports.gi.GioUnix.InputStream; } catch { Entrada = Gio.UnixInputStream; } // o nome mudou no GLib novo
const entrada = new Gio.DataInputStream({ base_stream: new Entrada({ fd: 0 }) });
const ler = () => entrada.read_line_async(GLib.PRIORITY_DEFAULT, null, (e, r) => {
  let l = null;
  try { [l] = e.read_line_finish_utf8(r); } catch (x) { printerr(x.message); }
  if (l === null) { [...ids.keys()].forEach(tirar); return laco.quit(); }
  try { const o = JSON.parse(l); if (o.tirar) tirar(o.tirar); else mostrar(o); } catch (x) { printerr(x.message); }
  ler();
});
ler(); laco.run();
