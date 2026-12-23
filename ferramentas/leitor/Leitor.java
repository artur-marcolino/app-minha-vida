import android.app.UiAutomation;
import android.graphics.Rect;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Lê a tela do emulador para o emu.py, no lugar de "uiautomator dump": aquele desiste ("could not get idle state") quando algo invisível do Android não para de se mexer,
 * o que acontece às vezes com a cortina de notificações aberta. Este espera a tela sossegar, mas lê de qualquer jeito depois de 2,5 s.
 */
public class Leitor {
    static final StringBuilder saida = new StringBuilder("<?xml version='1.0'?><hierarchy>");
    static String x(CharSequence t) {
        if (t == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : t.toString().toCharArray()) { if (c == '&') b.append("&amp;"); else if (c == '<') b.append("&lt;"); else if (c == '"') b.append("&quot;"); else if (c == '\n') b.append("&#10;"); else if (c >= ' ' && c != 0xFFFE && c != 0xFFFF && !Character.isSurrogate(c)) b.append(c); else b.append('.'); }
        return b.toString();
    }
    static void no(AccessibilityNodeInfo n, Rect tela) {
        Rect r = new Rect(); n.getBoundsInScreen(r); if (!r.intersect(tela)) r.setEmpty();
        saida.append("<node text=\"").append(x(n.getText())).append("\" content-desc=\"").append(x(n.getContentDescription())).append("\" class=\"").append(x(n.getClassName())).append("\" package=\"").append(x(n.getPackageName()))
            .append("\" clickable=\"").append(n.isClickable()).append("\" checked=\"").append(n.isChecked()).append("\" bounds=\"[").append(r.left).append(',').append(r.top).append("][").append(r.right).append(',').append(r.bottom).append("]\">");
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo f = n.getChild(i); if (f != null && f.isVisibleToUser()) no(f, tela); }
        saida.append("</node>");
    }
    public static void main(String[] a) throws Exception {
        Looper.prepareMainLooper(); HandlerThread fio = new HandlerThread("leitor"); fio.start();
        Class<?> conexao = Class.forName("android.app.UiAutomationConnection"), interfaceDela = Class.forName("android.app.IUiAutomationConnection");
        UiAutomation u = UiAutomation.class.getDeclaredConstructor(Looper.class, interfaceDela).newInstance(fio.getLooper(), conexao.getDeclaredConstructor().newInstance());
        UiAutomation.class.getMethod("connect").invoke(u);
        try {
            try { u.waitForIdle(400, 2500); } catch (java.util.concurrent.TimeoutException e) { System.err.println("sem sossego"); }
            AccessibilityNodeInfo raiz = null; for (int i = 0; i < 20 && raiz == null; i++) { raiz = u.getRootInActiveWindow(); if (raiz == null) Thread.sleep(150); }
            if (raiz == null) { System.err.println("sem janela"); System.exit(1); }
            no(raiz, new Rect(0, 0, Integer.parseInt(a[0]), Integer.parseInt(a[1]))); System.out.println(saida.append("</hierarchy>"));
        } finally { UiAutomation.class.getMethod("disconnect").invoke(u); }
        System.exit(0);
    }
}
