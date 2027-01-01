package app.outro;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.*;
import android.widget.TextView;
import java.io.*;
import java.util.*;

/* Um app de fora, só para as provas de colar (roteiros/novo_colar.py): copia imagem como o Chrome, a galeria e o WhatsApp, e tem um teclado que manda imagem como a prévia do Gboard. As imagens são dele, e só quem cola ganha licença. */
class Outro {
    static final Uri BASE = Uri.parse("content://app.outro.fotos/");
    static Uri u(String n) { return Uri.withAppendedPath(BASE, n); }
}
class Copiar extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().build()); String caso = i.getStringExtra("caso"); ContentResolver r = c.getContentResolver(); ClipData d = null;
        switch (caso) {
            case "foto": d = ClipData.newUri(r, "foto", Outro.u("foto.png")); break;
            case "duas": d = ClipData.newUri(r, "fotos", Outro.u("foto.png")); d.addItem(r, new ClipData.Item(Outro.u("outra.jpg"))); break;
            case "grande": d = ClipData.newUri(r, "grande", Outro.u("grande.jpg")); break;
            case "pdf": d = ClipData.newUri(r, "conta", Outro.u("conta.pdf")); break;
            // navegador: o endereço, o html e a imagem no mesmo item
            case "navegador": d = new ClipData("imagem", new String[] {"text/html", "text/plain", "image/png"}, new ClipData.Item("https://exemplo.com/gato.png", "<img src=\"https://exemplo.com/gato.png\">", null, Outro.u("foto.png"))); break;
            case "legenda": d = new ClipData("imagem", new String[] {"text/plain", "image/png"}, new ClipData.Item("olha a foto", null, Outro.u("foto.png"))); break;
            case "texto": d = ClipData.newPlainText("t", "so texto"); break;
            case "sumiu": d = ClipData.newUri(r, "foto", Outro.u("sumiu.png")); break;
            // tentam fazer o app ler um arquivo dele mesmo
            case "dele": d = new ClipData("x", new String[] {"image/png"}, new ClipData.Item(Uri.parse("file:///data/data/" + i.getStringExtra("quem") + "/shared_prefs/prefs.xml"))); break;
            case "dele2": d = new ClipData("x", new String[] {"image/png"}, new ClipData.Item(Uri.parse("content://" + i.getStringExtra("quem") + ".arquivos/x/prefs.xml"))); break;
            case "nada": c.getSystemService(ClipboardManager.class).clearPrimaryClip(); Log.i("Outro", "copiado nada"); return;
            case "teclado": Log.i("Outro", "teclado " + Teclado.manda(Outro.u(i.getStringExtra("foto")), i.getStringExtra("tipo"))); return;
        }
        // o aviso "copiado" do Android ficaria por cima dos botões por uns segundos; em emulador, este sinal o dispensa
        PersistableBundle x = new PersistableBundle(); x.putBoolean("com.android.systemui.SUPPRESS_CLIPBOARD_OVERLAY", true); d.getDescription().setExtras(x);
        try { c.getSystemService(ClipboardManager.class).setPrimaryClip(d); Log.i("Outro", "copiado " + caso); } catch (SecurityException e) { Log.i("Outro", "recusado pelo Android " + caso); }
    }
}
class Fotos extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { String n = u.getLastPathSegment(); return n.endsWith(".png") ? "image/png" : n.endsWith(".jpg") ? "image/jpeg" : "application/pdf"; }
    private File arquivo(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment(); if (n.startsWith("sumiu")) throw new FileNotFoundException(n); File f = new File(getContext().getCacheDir(), n); if (f.exists()) return f;
        try (FileOutputStream o = new FileOutputStream(f)) {
            if (n.endsWith(".pdf")) { o.write("%PDF-1.4 prova".getBytes()); return f; }
            boolean g = n.startsWith("grande"); int l = g ? 5000 : 600, a = g ? 3750 : 400; Bitmap b = Bitmap.createBitmap(l, a, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(b); k.drawColor(0xFFC81E5A); Paint p = new Paint(); Random r = new Random(3);
            for (int i = 0; i < (g ? 60000 : 60); i++) { p.setColor(0xFF000000 | r.nextInt(0xFFFFFF)); float x = r.nextInt(l), y = r.nextInt(a); k.drawRect(x, y, x + 40, y + 30, p); } b.compress(n.endsWith(".png") ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 95, o); b.recycle();
        } catch (IOException e) { throw new FileNotFoundException(e.toString()); } return f;
    }
    @Override public ParcelFileDescriptor openFile(Uri u, String m) throws FileNotFoundException { return ParcelFileDescriptor.open(arquivo(u), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] c, String a, String[] b, String d) { try { File f = arquivo(u); if (c == null) c = new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}; MatrixCursor m = new MatrixCursor(c); Object[] l = new Object[c.length]; for (int i = 0; i < l.length; i++) l[i] = c[i].equals(OpenableColumns.DISPLAY_NAME) ? f.getName() : c[i].equals(OpenableColumns.SIZE) ? (Object) f.length() : null; m.addRow(l); return m; } catch (FileNotFoundException e) { return null; } }
    @Override public Uri insert(Uri u, ContentValues v) { return null; } @Override public int delete(Uri u, String a, String[] b) { return 0; } @Override public int update(Uri u, ContentValues v, String a, String[] b) { return 0; }
}
class Teclado extends InputMethodService {
    static Teclado vivo;
    @Override public void onCreate() { super.onCreate(); vivo = this; } @Override public void onDestroy() { vivo = null; super.onDestroy(); }
    @Override public View onCreateInputView() { TextView t = new TextView(this); t.setText("teclado da prova"); t.setPadding(40, 160, 40, 160); return t; }
    static String manda(Uri u, String tipo) { if (vivo == null) return "fechado"; EditorInfo e = vivo.getCurrentInputEditorInfo(); InputConnection c = vivo.getCurrentInputConnection(); if (c == null) return "sem campo";
        return c.commitContent(new InputContentInfo(u, new ClipDescription("foto", new String[] {tipo}), null), InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null) + " aceita " + Arrays.toString(e.contentMimeTypes); }
}
