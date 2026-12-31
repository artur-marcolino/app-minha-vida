import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Build;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Olhos e mãos do emu.py dentro do emulador. Fica ligado e atende por um soquete: abrir um programa novo a cada olhada custava mais que a olhada.
 * No lugar de "uiautomator dump", que desiste ("could not get idle state") quando algo invisível do Android não para de se mexer: aqui a tela tem um prazo para sossegar e é lida de qualquer jeito.
 * pinca <x> <y> <r1> <r2> <ms>: dois dedos, abrindo ou fechando.
 * Uma linha por conexão:  ler <largura> <altura> <quieta ms> <prazo ms> | tocar <x> <y> <vezes> <segurar ms> | arrastar <x1> <y1> <x2> <y2> <ms> | teclas <código...> | texto <letras sem acento, com %20 no lugar do espaço>
 */
public class Leitor {
    static UiAutomation u;
    static final boolean ANTIGO = Build.VERSION.SDK_INT < 31;
    static String x(CharSequence t) {
        if (t == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : t.toString().toCharArray()) { if (c == '&') b.append("&amp;"); else if (c == '<') b.append("&lt;"); else if (c == '"') b.append("&quot;"); else if (c == '\n') b.append("&#10;"); else if (c >= ' ' && c != 0xFFFE && c != 0xFFFF && !Character.isSurrogate(c)) b.append(c); else b.append('.'); }
        return b.toString();
    }
    static void no(StringBuilder saida, AccessibilityNodeInfo n, Rect tela) {
        Rect r = new Rect(); n.getBoundsInScreen(r); if (!r.intersect(tela)) r.setEmpty();
        saida.append("<node text=\"").append(x(n.getText())).append("\" content-desc=\"").append(x(n.getContentDescription())).append("\" state=\"").append(Build.VERSION.SDK_INT >= 30 ? x(n.getStateDescription()) : "").append("\" class=\"").append(x(n.getClassName())).append("\" package=\"").append(x(n.getPackageName()))
            .append("\" clickable=\"").append(n.isClickable()).append("\" checked=\"").append(n.isChecked()).append("\" bounds=\"[").append(r.left).append(',').append(r.top).append("][").append(r.right).append(',').append(r.bottom).append("]\">");
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo f = n.getChild(i); if (f != null && f.isVisibleToUser()) no(saida, f, tela); }
        saida.append("</node>");
    }
    /** O processo guarda o que já leu: sem esvaziar, a árvore pode vir velha. */
    static void esquecer() {
        try { UiAutomation.class.getMethod("clearCache").invoke(u); return; } catch (Throwable e) { /* antes do Android 14 */ }
        try { Class<?> k = Class.forName("android.view.accessibility.AccessibilityInteractionClient"); k.getMethod("clearCache").invoke(k.getMethod("getInstance").invoke(null)); } catch (Throwable e) { /* fica com a de antes */ }
    }
    static String ler(int l, int a, long quieta, long prazo) throws Exception {
        try { u.waitForIdle(quieta, prazo); } catch (java.util.concurrent.TimeoutException e) { /* lê assim mesmo */ }
        AccessibilityNodeInfo raiz = null; for (int i = 0; i < (ANTIGO ? 5 : 20) && raiz == null; i++) { esquecer(); raiz = u.getRootInActiveWindow(); if (raiz == null) Thread.sleep(100); }
        if (raiz == null && ANTIGO) for (AccessibilityWindowInfo w : u.getWindows()) if ((raiz = w.getRoot()) != null) break; // depois de destrancar, o Android 11 perde a conta de qual janela está ativa: vale a de cima
        if (raiz == null) return "sem janela";
        StringBuilder s = new StringBuilder("<?xml version='1.0'?><hierarchy>"); no(s, raiz, new Rect(0, 0, l, a)); return s.append("</hierarchy>").toString();
    }
    /** As outras janelas, que ler não vê: o balão de copiar e colar e o teclado. A permissão de olhar todas só fica ligada enquanto isso, porque deixa a leitura comum mais lenta. */
    static String balao(int l, int a) throws Exception {
        AccessibilityServiceInfo i = u.getServiceInfo(); int antes = i.flags; i.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; u.setServiceInfo(i); Thread.sleep(300);
        try { esquecer(); StringBuilder s = new StringBuilder("<?xml version='1.0'?><hierarchy>"); for (AccessibilityWindowInfo w : u.getWindows()) { AccessibilityNodeInfo r = w.isActive() ? null : w.getRoot(); if (r != null) no(s, r, new Rect(0, 0, l, a)); } return s.append("</hierarchy>").toString(); }
        finally { i.flags = antes; u.setServiceInfo(i); }
    }
    static void dedo(long desceu, int acao, float x, float y) {
        // diz que é um dedo: o seletor de arquivos do Android ignora toque sem tipo
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties(); p.id = 0; p.toolType = MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords(); c.x = x; c.y = y; c.pressure = acao == MotionEvent.ACTION_UP ? 0f : 1f; c.size = 1f;
        MotionEvent e = MotionEvent.obtain(desceu, SystemClock.uptimeMillis(), acao, 1, new MotionEvent.PointerProperties[] { p }, new MotionEvent.PointerCoords[] { c }, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        // mover não espera o app: dedo de verdade não espera, e um quadro lento zeraria a velocidade do arremesso
        u.injectInputEvent(e, acao != MotionEvent.ACTION_MOVE); e.recycle();
    }
    /** Dois dedos na vertical, em volta de (x, y): a distância de cada um ao meio vai de r1 a r2. */
    static void dois(long desceu, int acao, int quantos, float x, float y, float r) {
        MotionEvent.PointerProperties[] p = new MotionEvent.PointerProperties[quantos]; MotionEvent.PointerCoords[] c = new MotionEvent.PointerCoords[quantos];
        for (int i = 0; i < quantos; i++) { p[i] = new MotionEvent.PointerProperties(); p[i].id = i; p[i].toolType = MotionEvent.TOOL_TYPE_FINGER; c[i] = new MotionEvent.PointerCoords(); c[i].x = x; c[i].y = i == 0 ? y - r : y + r; c[i].pressure = 1f; c[i].size = 1f; }
        MotionEvent e = MotionEvent.obtain(desceu, SystemClock.uptimeMillis(), acao, quantos, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0); u.injectInputEvent(e, acao != MotionEvent.ACTION_MOVE); e.recycle();
    }
    static String atender(String[] p) throws Exception {
        float[] f = new float[p.length]; if (!p[0].equals("ler") && !p[0].equals("texto")) for (int i = 1; i < p.length; i++) f[i] = Float.parseFloat(p[i]);
        long t = SystemClock.uptimeMillis();
        switch (p[0]) {
            case "ler": return ler(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Long.parseLong(p[3]), Long.parseLong(p[4]));
            case "balao": return balao((int) f[1], (int) f[2]);
            case "tocar": for (int i = (int) f[3]; i > 0; i--) { t = SystemClock.uptimeMillis(); dedo(t, MotionEvent.ACTION_DOWN, f[1], f[2]); Thread.sleep((long) f[4]); dedo(t, MotionEvent.ACTION_UP, f[1], f[2]); if (i > 1) Thread.sleep(60); } return "ok";
            case "arrastar": dedo(t, MotionEvent.ACTION_DOWN, f[1], f[2]);
                for (long d; (d = SystemClock.uptimeMillis() - t) < f[5]; Thread.sleep(8)) dedo(t, MotionEvent.ACTION_MOVE, f[1] + (f[3] - f[1]) * d / f[5], f[2] + (f[4] - f[2]) * d / f[5]);
                dedo(t, MotionEvent.ACTION_MOVE, f[3], f[4]); dedo(t, MotionEvent.ACTION_UP, f[3], f[4]); return "ok";
            case "levar": dedo(t, MotionEvent.ACTION_DOWN, f[1], f[2]); Thread.sleep((long) f[5]); // segura parado, leva em f[6] ms, para um instante e solta
                for (long d, t0 = SystemClock.uptimeMillis(); (d = SystemClock.uptimeMillis() - t0) < f[6]; Thread.sleep(8)) dedo(t, MotionEvent.ACTION_MOVE, f[1] + (f[3] - f[1]) * d / f[6], f[2] + (f[4] - f[2]) * d / f[6]);
                for (int i = 0; i < 30; i++) { dedo(t, MotionEvent.ACTION_MOVE, f[3] + i % 2, f[4]); Thread.sleep(16); } dedo(t, MotionEvent.ACTION_UP, f[3], f[4]); return "ok";
            case "pinca": { int segundo = 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT; dois(t, MotionEvent.ACTION_DOWN, 1, f[1], f[2], f[3]); dois(t, MotionEvent.ACTION_POINTER_DOWN | segundo, 2, f[1], f[2], f[3]);
                for (long d; (d = SystemClock.uptimeMillis() - t) < f[5]; Thread.sleep(8)) dois(t, MotionEvent.ACTION_MOVE, 2, f[1], f[2], f[3] + (f[4] - f[3]) * d / f[5]);
                dois(t, MotionEvent.ACTION_MOVE, 2, f[1], f[2], f[4]); dois(t, MotionEvent.ACTION_POINTER_UP | segundo, 2, f[1], f[2], f[4]); dois(t, MotionEvent.ACTION_UP, 1, f[1], f[2], f[4]); return "ok"; }
            case "teclas": for (int i = 1; i < p.length; i++) for (int acao : new int[] { KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP }) u.injectInputEvent(new KeyEvent(t, SystemClock.uptimeMillis(), acao, (int) f[i], 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), true); return "ok";
            case "texto": { KeyEvent[] l = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(java.net.URLDecoder.decode(p[1], "UTF-8").toCharArray()); if (l == null) return "erro: letra sem tecla";
                for (KeyEvent e : l) { u.injectInputEvent(KeyEvent.changeTimeRepeat(e, SystemClock.uptimeMillis(), 0), true); } return "ok"; }
            default: return "não conheço";
        }
    }
    public static void main(String[] a) throws Exception {
        Looper.prepareMainLooper(); HandlerThread fio = new HandlerThread("leitor"); fio.start();
        Class<?> conexao = Class.forName("android.app.UiAutomationConnection"), interfaceDela = Class.forName("android.app.IUiAutomationConnection");
        u = UiAutomation.class.getDeclaredConstructor(Looper.class, interfaceDela).newInstance(fio.getLooper(), conexao.getDeclaredConstructor().newInstance());
        UiAutomation.class.getMethod("connect").invoke(u);
        if (ANTIGO) { AccessibilityServiceInfo i = u.getServiceInfo(); i.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; u.setServiceInfo(i); }
        LocalServerSocket porta = new LocalServerSocket(a[0]);
        while (true) try (LocalSocket s = porta.accept()) {
            String linha = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8")).readLine(); if (linha == null) continue;
            String r; try { r = atender(linha.split(" ")); } catch (Exception e) { r = "erro " + e; }
            s.getOutputStream().write(r.getBytes("UTF-8")); s.getOutputStream().flush(); s.shutdownOutput();
        } catch (java.io.IOException e) { /* quem pediu desistiu */ }
    }
}
