// Mostra uma página HTML da conversa dentro da janela do app, com o WebKitGTK do Ubuntu. É conteúdo de fora: PaginaLinux.kt roda este programa numa caixa (bwrap) sem internet e sem a pasta do dono.
// Ela não tem como falar com o app. O que sai daqui é só: "pronta", "link <endereço>" (ele tocou num), "voltar", "caiu". O que entra: "tamanho l a", "recarregar", "foco".
//   gjs -m pagina.js <janela do app> <largura> <altura> <fundo #rrggbb> <quem tinha o teclado> <a lei da página> <codificação ou -> <calço>     a página está em /pagina.html
import Gtk from 'gi://Gtk?version=3.0'; import Gdk from 'gi://Gdk?version=3.0'; import GdkX11 from 'gi://GdkX11?version=3.0'; import WebKit from 'gi://WebKit2?version=4.1'; import Soup from 'gi://Soup?version=3.0'; import Gio from 'gi://Gio'; import GLib from 'gi://GLib'; import System from 'system';
const [janela, l0, a0, fundo, antes, lei, cod, calco] = ARGV; const ENDERECO = 'pagina://pagina/'; const diz = t => print(t.replace(/[\r\n]+/g, ' '));
Gtk.init(null); Gdk.error_trap_push(); const X = WebKit; // o app pode destruir a área antes de este programa acabar: erro de janela não o derruba
const ctx = new X.WebContext({ website_data_manager: X.WebsiteDataManager.new_ephemeral() }); ctx.set_cache_model(X.CacheModel.DOCUMENT_VIEWER); ctx.get_cookie_manager().set_accept_policy(X.CookieAcceptPolicy.NO_THIRD_PARTY); ctx.connect('download-started', (c, d) => d.cancel());
ctx.get_security_manager().register_uri_scheme_as_secure('pagina');
ctx.register_uri_scheme('pagina', r => { // só a própria página; qualquer outro endereço daqui não existe
  if (r.get_uri() !== ENDERECO) { r.finish_error(new GLib.Error(Gio.IOErrorEnum, Gio.IOErrorEnum.NOT_FOUND, 'nada aqui')); return; }
  const b = GLib.file_get_contents('/pagina.html')[1]; const x = X.URISchemeResponse.new(Gio.MemoryInputStream.new_from_bytes(new GLib.Bytes(b)), b.length); const h = Soup.MessageHeaders.new(Soup.MessageHeadersType.RESPONSE);
  h.append('Content-Security-Policy', lei); h.append('X-Content-Type-Options', 'nosniff'); h.append('Referrer-Policy', 'no-referrer'); x.set_http_headers(h); x.set_content_type(cod === '-' ? 'text/html' : `text/html; charset=${cod}`); r.finish_with_response(x); });
const dono = new X.UserContentManager(); dono.add_script(X.UserScript.new(calco, X.UserContentInjectedFrames.ALL_FRAMES, X.UserScriptInjectionTime.START, null, null));
const s = new X.Settings({ enable_html5_local_storage: false, enable_html5_database: false, enable_developer_extras: false, javascript_can_open_windows_automatically: false, allow_file_access_from_file_urls: false, allow_universal_access_from_file_urls: false, allow_top_navigation_to_data_urls: false, enable_webrtc: false, enable_media_stream: false, enable_dns_prefetching: false, enable_hyperlink_auditing: false, enable_fullscreen: false, enable_page_cache: false, enable_back_forward_navigation_gestures: false, enable_smooth_scrolling: true, media_playback_requires_user_gesture: true });
const v = new X.WebView({ web_context: ctx, user_content_manager: dono, settings: s }); const cor = new Gdk.RGBA(); cor.parse(fundo); v.set_background_color(cor);
v.connect('decide-policy', (w, d, tipo) => {
  if (tipo === X.PolicyDecisionType.RESPONSE) { if (d.is_mime_type_supported()) d.use(); else d.ignore(); return true; } // o que não se mostra viraria download
  const a = d.get_navigation_action(); const u = a.get_request().get_uri(); const nova = tipo === X.PolicyDecisionType.NEW_WINDOW_ACTION;
  if (!nova && (u.split('#')[0] === ENDERECO || /^(about:|data:|blob:)/.test(u))) { d.use(); return true; } // as três últimas são quadros de dentro: herdam a lei, e o motor não deixa a página inteira virar uma delas
  d.ignore(); if (a.is_user_gesture() && /^https?:/i.test(u)) diz('link ' + u); return true; });
v.connect('create', () => null); v.connect('permission-request', (w, p) => { p.deny(); return true; }); v.connect('script-dialog', () => true); v.connect('context-menu', () => true); v.connect('enter-fullscreen', () => true); v.connect('run-file-chooser', (w, r) => { r.cancel(); return true; }); v.connect('print', () => true);
v.connect('web-process-terminated', () => diz('caiu')); v.connect('load-changed', (w, e) => { if (e === X.LoadEvent.FINISHED) diz('pronta'); });
v.connect('key-press-event', (w, e) => { const [, k] = e.get_keyval(); const [, m] = e.get_state(); if (k === Gdk.KEY_Left && (m & Gdk.ModifierType.MOD1_MASK)) { diz('voltar'); return true; } if (k === Gdk.KEY_F5) { v.reload_bypass_cache(); return true; } return false; });
// a janela daqui vira filha da do app
const j = new Gtk.Window({ type: Gtk.WindowType.POPUP }); j.add(v); j.set_default_size(+l0, +a0); j.realize(); const g = j.get_window(); g.set_override_redirect(true);
const pai = GdkX11.X11Window.foreign_new_for_display(Gdk.Display.get_default(), +janela); if (!pai) { diz('caiu'); System.exit(1); } g.reparent(pai, 0, 0); j.show_all(); g.move_resize(0, 0, +l0, +a0);
const foca = () => { g.focus(Gdk.CURRENT_TIME); v.grab_focus(); }; v.connect('button-press-event', () => { foca(); return false; }); foca();
// fechou com o teclado aqui: devolve a quem o tinha. O app não percebe a troca, e a caixa de escrever ficaria muda
let com = false, saiu = 0; v.connect('focus-in-event', () => { com = true; return false; }); v.connect('focus-out-event', () => { com = false; saiu = Date.now(); return false; });
const acaba = () => { if (+antes > 1 && (com || Date.now() - saiu < 1500)) { const w = GdkX11.X11Window.foreign_new_for_display(Gdk.Display.get_default(), +antes); if (w) { w.focus(Gdk.CURRENT_TIME); Gdk.Display.get_default().sync(); } } Gtk.main_quit(); };
const entra = new Gio.DataInputStream({ base_stream: new Gio.UnixInputStream({ fd: 0 }) });
const le = () => entra.read_line_async(0, null, (o, r) => { const [b] = o.read_line_finish(r); if (b === null) { acaba(); return; } const p = new TextDecoder().decode(b).split(' ');
  if (p[0] === 'tamanho') { j.resize(+p[1], +p[2]); g.move_resize(0, 0, +p[1], +p[2]); } else if (p[0] === 'recarregar') v.load_uri(ENDERECO); else if (p[0] === 'foco') foca(); le(); });
le(); v.load_uri(ENDERECO); Gtk.main();
