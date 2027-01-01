// Imita, na área de transferência da tela virtual, o que cada programa deixa ao copiar. Quem copia fica vivo até ser morto, como no Linux de verdade.
//   GDK_BACKEND=x11 gjs -m copiado.js <caso> <pasta com foto.png e outra.jpg>
import Gdk from 'gi://Gdk?version=4.0'; import Gtk from 'gi://Gtk?version=4.0'; import GLib from 'gi://GLib';
const [caso, pasta] = ARGV; Gtk.init(); const d = Gdk.Display.get_default();
const b = t => new GLib.Bytes(typeof t === 'string' ? new TextEncoder().encode(t) : t); const de = (m, x) => Gdk.ContentProvider.new_for_bytes(m, b(x)); const foto = n => GLib.file_get_contents(`${pasta}/${n}`)[1];
const texto = t => [de('text/plain;charset=utf-8', t), de('UTF8_STRING', t), de('text/plain', t), de('STRING', t)]; const png = n => [de('image/png', foto(n ?? 'foto.png'))]; const u = n => GLib.filename_to_uri(`${pasta}/${n}`, null);
const casos = {
  print: () => png(), grande: () => png('grande.png'),
  chrome: () => [de('text/html', '<meta http-equiv="content-type" content="text/html; charset=utf-8"><img src="https://exemplo.com/gato.png" alt="Um gato"/>'), ...png()],
  firefox: () => [de('text/html', '<img src="https://exemplo.com/gato.png" alt="Um gato">'), ...texto('https://exemplo.com/gato.png'), ...png()],
  arquivos: () => [de('x-special/gnome-copied-files', `copy\n${u('foto.png')}\n${u('outra.jpg')}`), de('text/uri-list', `${u('foto.png')}\r\n${u('outra.jpg')}\r\n`), ...texto(`${pasta}/foto.png\n${pasta}/outra.jpg`)],
  planilha: () => [...texto('Item\tValor\nLuz\t140'), de('text/html', '<table><tr><td>Item</td><td>Valor</td></tr><tr><td>Luz</td><td>140</td></tr></table>'), ...png()],
  misto: () => [...texto('Olha este grafico'), de('text/html', '<p>Olha este grafico</p><img src="file:///tmp/x.png">'), ...png()],
  texto: () => texto('so texto'), estragada: () => [de('image/png', 'isto nao e um png')],
};
d.get_clipboard().set_content(Gdk.ContentProvider.new_union(casos[caso]())); print('posto ' + caso); new GLib.MainLoop(null, false).run();
