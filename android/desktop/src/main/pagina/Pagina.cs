// Mostra uma página HTML da conversa dentro da janela do app, com o WebView2 que já vem no Windows 11. É conteúdo de fora: nenhuma função do app, arquivo ou sessão chega até ela.
// O que sai: "pronta", "link <endereço>" (ele tocou num), "voltar", "caiu". O que entra: a lei e o calço em base64, e depois "tamanho l a", "recarregar", "foco". Fechou a entrada, este programa acaba.
//   pagina.exe <janela do app> <largura> <altura> <rede 0|1> <codificação ou -> <pasta do motor> <arquivo da página>
// Compilado pelo csc que vem no Windows (C# 5): desktop/build.gradle.kts, tarefa montarPagina.
using System; using System.Collections.Generic; using System.Drawing; using System.IO; using System.Net; using System.Runtime.InteropServices; using System.Text; using System.Threading; using System.Windows.Forms; using Microsoft.Web.WebView2.Core;
[assembly: System.Reflection.AssemblyTitle("Minha Vida: página")]
class Quadro : Control {
  readonly IntPtr pai; public Quadro(IntPtr p, int l, int a) { pai = p; Size = new Size(l, a); BackColor = Color.White; }
  protected override CreateParams CreateParams { get { CreateParams c = base.CreateParams; c.Parent = pai; c.Style = 0x40000000 | 0x10000000 | 0x02000000; return c; } } // filha, visível, sem pintar por cima das de dentro
}
static class Pagina {
  [DllImport("user32")] static extern bool SetProcessDpiAwarenessContext(IntPtr v); [DllImport("user32")] static extern bool IsWindow(IntPtr h);
  const string ENDERECO = "https://pagina.invalid/"; static CoreWebView2Controller ctl; static CoreWebView2 v; static Quadro q; static string lei, calco, cod, arquivo; static bool rede; static StreamReader entra;
  static void Diz(string s) { Console.Out.WriteLine(s.Replace('\r', ' ').Replace('\n', ' ')); Console.Out.Flush(); }
  static string De64(string s) { return Encoding.UTF8.GetString(Convert.FromBase64String(s)); }
  static bool Dela(string u) { int i = u.IndexOf('#'); return (i < 0 ? u : u.Substring(0, i)) == ENDERECO; }
  static bool Internet(string u) { return u.StartsWith("https://", StringComparison.OrdinalIgnoreCase) || u.StartsWith("http://", StringComparison.OrdinalIgnoreCase); }
  /* Endereço da casa (roteador, outro computador, este): nem com a internet permitida. A lei já só deixa passar https. */
  static bool DaCasa(string u) { Uri x; if (!Uri.TryCreate(u, UriKind.Absolute, out x)) return true; string h = x.DnsSafeHost.ToLowerInvariant(); IPAddress ip;
    if (!IPAddress.TryParse(h, out ip)) return h.IndexOf('.') < 0 || h.EndsWith(".local") || h.EndsWith(".lan") || h.EndsWith(".home") || h.EndsWith(".internal") || h.EndsWith(".localhost") || h.EndsWith(".invalid");
    byte[] b = ip.GetAddressBytes(); return b.Length != 4 || b[0] == 0 || b[0] == 10 || b[0] == 127 || b[0] >= 224 || b[0] == 100 && b[1] >= 64 && b[1] < 128 || b[0] == 169 && b[1] == 254 || b[0] == 172 && b[1] >= 16 && b[1] < 32 || b[0] == 192 && b[1] == 168; }
  [STAThread] static int Main(string[] a) {
    try { SetProcessDpiAwarenessContext(new IntPtr(-4)); } catch (EntryPointNotFoundException) { }
    entra = new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false)); Console.SetOut(new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true });
    IntPtr pai = new IntPtr(long.Parse(a[0])); if (!IsWindow(pai)) { Diz("caiu"); return 1; } rede = a[3] == "1"; cod = a[4]; arquivo = a[6]; lei = De64(entra.ReadLine()); calco = De64(entra.ReadLine());
    SynchronizationContext.SetSynchronizationContext(new WindowsFormsSynchronizationContext()); q = new Quadro(pai, int.Parse(a[1]), int.Parse(a[2])); IntPtr h = q.Handle; SynchronizationContext tela = SynchronizationContext.Current;
    Thread le = new Thread(delegate () { string s; while ((s = entra.ReadLine()) != null) { string t = s; tela.Post(delegate { Manda(t); }, null); } tela.Post(delegate { Sai(); }, null); Thread.Sleep(1500); Environment.Exit(0); }); le.IsBackground = true; le.Start();
    Abre(a[5]); Application.Run(); return 0; }
  static void Sai() { try { if (ctl != null) ctl.Close(); } catch (Exception) { } Application.ExitThread(); }
  static void Manda(string s) { string[] p = s.Split(' '); try {
    if (p[0] == "tamanho") { q.Size = new Size(int.Parse(p[1]), int.Parse(p[2])); if (ctl != null) ctl.Bounds = new Rectangle(Point.Empty, q.Size); }
    else if (p[0] == "recarregar" && v != null) v.Navigate(ENDERECO); else if (p[0] == "foco" && ctl != null) ctl.MoveFocus(CoreWebView2MoveFocusReason.Programmatic); } catch (Exception e) { Console.Error.WriteLine(e); } }
  const string SAIDA = "function FindProxyForURL(u,h){var n='PROXY 127.0.0.1:9';if(u.substring(0,6)!='https:'&&u.substring(0,4)!='wss:')return n;if(isPlainHostName(h)||h.indexOf(':')>=0)return n;var i=dnsResolve(h);if(!i)return n;var r=[['0.0.0.0','255.0.0.0'],['10.0.0.0','255.0.0.0'],['100.64.0.0','255.192.0.0'],['127.0.0.0','255.0.0.0'],['169.254.0.0','255.255.0.0'],['172.16.0.0','255.240.0.0'],['192.168.0.0','255.255.0.0'],['224.0.0.0','224.0.0.0']];for(var k=0;k<r.length;k++)if(isInNet(i,r[k][0],r[k][1]))return n;return 'DIRECT';}";
  static async void Abre(string pasta) { try {
      string op = "--no-pings --disable-background-networking --disable-component-update --disable-sync --disable-domain-reliability --force-webrtc-ip-handling-policy=disable_non_proxied_udp --webrtc-ip-handling-policy=disable_non_proxied_udp";
      // desligada: o motor inteiro fica com uma saída que não leva a lugar nenhum, e nenhum nome tem endereço
      if (!rede) op += " --proxy-server=127.0.0.1:9 --proxy-bypass-list=<-loopback> --host-resolver-rules=\"MAP * ~NOTFOUND\"";
      // ligada: só https, e nunca a casa. A lei da página não alcança tudo (as regras de especulação do Chromium passam por fora dela), então a saída do motor também recusa
      else op += " --proxy-pac-url=\"data:application/x-ns-proxy-autoconfig;base64," + Convert.ToBase64String(Encoding.ASCII.GetBytes(SAIDA)) + "\" --host-resolver-rules=\"MAP localhost ~NOTFOUND, MAP *.localhost ~NOTFOUND, MAP 127.* ~NOTFOUND, MAP 0.0.0.0 ~NOTFOUND, MAP [::1] ~NOTFOUND, MAP 10.* ~NOTFOUND, MAP 192.168.* ~NOTFOUND, MAP 169.254.* ~NOTFOUND\"";
      CoreWebView2EnvironmentOptions o = new CoreWebView2EnvironmentOptions(op, "pt-BR"); o.AreBrowserExtensionsEnabled = false; o.IsCustomCrashReportingEnabled = true; o.EnableTrackingPrevention = false;
      CoreWebView2Environment amb = await CoreWebView2Environment.CreateAsync(null, pasta, o); CoreWebView2ControllerOptions c = amb.CreateCoreWebView2ControllerOptions(); c.IsInPrivateModeEnabled = true;
      ctl = await amb.CreateCoreWebView2ControllerAsync(q.Handle, c); v = ctl.CoreWebView2; ctl.DefaultBackgroundColor = Color.White; ctl.Bounds = new Rectangle(Point.Empty, q.Size); ctl.IsVisible = true; ctl.AllowExternalDrop = false;
      CoreWebView2Settings s = v.Settings; s.IsWebMessageEnabled = false; s.AreHostObjectsAllowed = false; s.AreDevToolsEnabled = false; s.AreDefaultContextMenusEnabled = false; s.AreDefaultScriptDialogsEnabled = false; s.AreBrowserAcceleratorKeysEnabled = false; s.IsStatusBarEnabled = false; s.IsBuiltInErrorPageEnabled = false; s.IsPasswordAutosaveEnabled = false; s.IsGeneralAutofillEnabled = false; s.IsSwipeNavigationEnabled = false; s.IsReputationCheckingRequired = false;
      v.ScriptDialogOpening += delegate { }; v.ContextMenuRequested += delegate(object x, CoreWebView2ContextMenuRequestedEventArgs e) { e.Handled = true; };
      await v.AddScriptToExecuteOnDocumentCreatedAsync(calco + "\ntry { delete window.chrome.webview; } catch (e) {}");
      v.AddWebResourceRequestedFilter("*", CoreWebView2WebResourceContext.All, CoreWebView2WebResourceRequestSourceKinds.All);
      v.WebResourceRequested += delegate(object x, CoreWebView2WebResourceRequestedEventArgs e) { string u = e.Request.Uri;
        if (Dela(u) && e.ResourceContext == CoreWebView2WebResourceContext.Document) { string h = "Content-Security-Policy: " + lei + "\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-DNS-Prefetch-Control: off\r\nCache-Control: no-store\r\nContent-Type: text/html" + (cod == "-" ? "" : "; charset=" + cod); e.Response = amb.CreateWebResourceResponse(new MemoryStream(File.ReadAllBytes(arquivo)), 200, "OK", h); return; }
        if (u.StartsWith("data:") || u.StartsWith("blob:")) return; if (!rede || !u.StartsWith("https://", StringComparison.OrdinalIgnoreCase) || DaCasa(u)) e.Response = amb.CreateWebResourceResponse(null, 403, "Fechado", "Cache-Control: no-store"); };
      v.NavigationStarting += delegate(object x, CoreWebView2NavigationStartingEventArgs e) { if (Dela(e.Uri)) return; e.Cancel = true; if (e.IsUserInitiated && Internet(e.Uri)) Diz("link " + e.Uri); };
      v.FrameNavigationStarting += delegate(object x, CoreWebView2NavigationStartingEventArgs e) { if (!e.Uri.StartsWith("about:") && !e.Uri.StartsWith("data:") && !e.Uri.StartsWith("blob:")) e.Cancel = true; };
      v.NewWindowRequested += delegate(object x, CoreWebView2NewWindowRequestedEventArgs e) { e.Handled = true; if (e.IsUserInitiated && Internet(e.Uri)) Diz("link " + e.Uri); };
      v.LaunchingExternalUriScheme += delegate(object x, CoreWebView2LaunchingExternalUriSchemeEventArgs e) { e.Cancel = true; }; v.DownloadStarting += delegate(object x, CoreWebView2DownloadStartingEventArgs e) { e.Cancel = true; e.Handled = true; };
      v.PermissionRequested += delegate(object x, CoreWebView2PermissionRequestedEventArgs e) { e.State = CoreWebView2PermissionState.Deny; e.Handled = true; }; v.BasicAuthenticationRequested += delegate(object x, CoreWebView2BasicAuthenticationRequestedEventArgs e) { e.Cancel = true; }; v.ClientCertificateRequested += delegate(object x, CoreWebView2ClientCertificateRequestedEventArgs e) { e.Cancel = true; e.Handled = true; };
      v.ProcessFailed += delegate(object x, CoreWebView2ProcessFailedEventArgs e) { if (e.ProcessFailedKind == CoreWebView2ProcessFailedKind.BrowserProcessExited || e.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessExited) Diz("caiu"); }; v.DOMContentLoaded += delegate { Diz("pronta"); };
      ctl.AcceleratorKeyPressed += delegate(object x, CoreWebView2AcceleratorKeyPressedEventArgs e) { bool desce = e.KeyEventKind == CoreWebView2KeyEventKind.KeyDown || e.KeyEventKind == CoreWebView2KeyEventKind.SystemKeyDown; if (!desce) return; if (e.VirtualKey == 0x25 && (Control.ModifierKeys & Keys.Alt) != 0) { e.Handled = true; Diz("voltar"); } else if (e.VirtualKey == 0x74) { e.Handled = true; v.Navigate(ENDERECO); } };
      v.Navigate(ENDERECO); ctl.MoveFocus(CoreWebView2MoveFocusReason.Programmatic);
    } catch (Exception e) { Console.Error.WriteLine(e); Diz("caiu"); Sai(); } }
}
