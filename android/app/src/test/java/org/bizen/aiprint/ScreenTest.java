package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.*;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import org.bizen.aiprint.doc.*;
import org.bizen.aiprint.printer.MonoImage;
import org.bizen.aiprint.ui.MainActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

/** Ouvre le vrai écran, crée un ticket, relit les codes imprimés et enregistre des captures. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w411dp-h823dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScreenTest {
    static final File OUT = new File(System.getProperty("shots", "build/shots"));

    @Before public void language() { Lang.choose(); }

    static void settle() throws Exception {
        for (int i = 0; i < 12; i++) {
            Thread.sleep(40);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }

    static void shot(String name, Activity a, Dialog d) throws Exception {
        settle();
        View root = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        root.draw(c);
        if (d != null && d.isShowing()) {
            View v = d.getWindow().getDecorView();
            int g = d.getWindow().getAttributes().gravity;
            c.translate((root.getWidth() - v.getWidth()) / 2f, (g & Gravity.BOTTOM) == Gravity.BOTTOM
                    ? root.getHeight() - v.getHeight() : (root.getHeight() - v.getHeight()) / 2f);
            v.draw(c);
        }
        OUT.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(OUT, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    /** Cherche le texte français donné, ou sa traduction dans la langue du test. */
    static View byText(View v, String s) {
        for (String t : Lang.of(s)) {
            View r = byExactText(v, t);
            if (r != null) return r;
        }
        return null;
    }

    private static View byExactText(View v, String s) {
        if (v instanceof TextView && s.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = byExactText(((ViewGroup) v).getChildAt(i), s);
            if (r != null) return r;
        }
        return null;
    }

    static EditText field(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            EditText r = field(((ViewGroup) v).getChildAt(i));
            if (r != null) return r;
        }
        return null;
    }

    static void tap(View v) { while (v != null && !v.performClick()) v = (View) v.getParent(); }

    static Bitmap scene() {
        Bitmap b = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, 600, 0xFF5B8FD0, 0xFFF3D9B0, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 900, 600, p);
        p.setShader(null);
        p.setColor(0xFFFFF4D0); c.drawCircle(660, 170, 60, p);
        p.setColor(0xFF6A7F92); Path m = new Path(); m.moveTo(0, 430); m.lineTo(240, 190); m.lineTo(430, 400); m.lineTo(620, 260); m.lineTo(900, 460); m.lineTo(900, 600); m.lineTo(0, 600); c.drawPath(m, p);
        p.setColor(0xFF2E4A38); c.drawRect(0, 480, 900, 600, p);
        return b;
    }

    static MainActivity launch(ActivityController<MainActivity> ctl) throws Exception {
        MainActivity a = ctl.setup().get();
        settle();
        return a;
    }

    @Test public void fullFlow() throws Exception {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class);
        MainActivity a = launch(ctl);
        View root = a.getWindow().getDecorView();
        shot("1-vide", a, null);

        tap(byText(root, "Texte"));
        settle();
        Dialog d = ShadowDialog.getLatestDialog();
        field(d.getWindow().getDecorView()).setText("Marché de samedi");
        tap(byText(d.getWindow().getDecorView(), "Gras"));
        tap(byText(d.getWindow().getDecorView(), "Centre"));
        shot("2-texte", a, d);
        tap(byText(d.getWindow().getDecorView(), "Terminé"));
        settle();
        assertFalse(d.isShowing());

        tap(byText(root, "Liste"));
        settle();
        d = ShadowDialog.getLatestDialog();
        field(d.getWindow().getDecorView()).setText("Pommes et poires\nŒufs, crème fraîche\nPain de campagne aux noix et au levain");
        tap(byText(d.getWindow().getDecorView(), "Terminé"));
        settle();
        tap(byText(root, "Trait"));
        settle();
        tap(byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Tirets"));
        tap(byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Terminé"));

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        scene().compress(Bitmap.CompressFormat.PNG, 100, png);
        Uri uri = Uri.parse("content://test/photo.png");
        Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri, new ByteArrayInputStream(png.toByteArray()));
        ctl.newIntent(new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri));
        settle();
        d = ShadowDialog.getLatestDialog();
        shot("3-image", a, d);
        if (d.isShowing()) d.dismiss();
        settle();

        tap(byText(root, "Code"));
        settle();
        d = ShadowDialog.getLatestDialog();
        field(d.getWindow().getDecorView()).setText("https://example.org/carte");
        shot("4-code", a, d);
        tap(byText(d.getWindow().getDecorView(), "Terminé"));
        shot("5-ticket", a, null);

        ctl.pause();
        String saved = a.getSharedPreferences("aiprint", 0).getString("ticket", "");
        Ticket t = Ticket.fromJson(saved);
        assertEquals("types: " + saved, 5, t.blocks.size());
        ctl.resume();

        // Impression sans imprimante choisie : l'application demande d'abord l'autorisation Bluetooth.
        tap(byText(root, "Imprimer"));
        settle();
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());

        // Le ticket entier, point par point.
        BlockRenderer r = new BlockRenderer(a, new ImageStore(a));
        java.util.List<MonoImage> parts = new java.util.ArrayList<>();
        for (Block b : t.blocks) parts.add(r.render(b, 576));
        MonoImage all = BlockRenderer.join(parts, 576);
        Bitmap flat = Bitmap.createBitmap(all.width, all.height, Bitmap.Config.ARGB_8888);
        flat.eraseColor(Color.WHITE);
        new Canvas(flat).drawBitmap(BlockRenderer.preview(all, Color.BLACK), 0, 0, null);
        try (FileOutputStream o = new FileOutputStream(new File(OUT, "impression.png"))) { flat.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    private static String scan(MonoImage m) throws Exception {
        int q = 40, w = m.width + 2 * q, h = m.height + 2 * q;
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, 0xFFFFFFFF);
        for (int y = 0; y < m.height; y++) for (int x = 0; x < m.width; x++) if (m.get(x, y)) px[(y + q) * w + x + q] = 0xFF000000;
        return new com.google.zxing.MultiFormatReader().decode(new com.google.zxing.BinaryBitmap(
                new com.google.zxing.common.HybridBinarizer(new com.google.zxing.RGBLuminanceSource(w, h, px)))).getText();
    }

    @Test public void codesAreReadable() throws Exception {
        Activity a = launch(Robolectric.buildActivity(MainActivity.class));
        BlockRenderer r = new BlockRenderer(a, new ImageStore(a));
        for (int width : new int[]{384, 576}) {
            Block b = new Block(Block.Type.CODE);
            b.text = "Café à 3 € : https://example.org";
            assertEquals(b.text, scan(r.render(b, width)));
            b.style = Block.BARCODE;
            b.text = "AP-2026-42";
            assertEquals(b.text, scan(r.render(b, width)));
            b.text = "é";
            try { r.render(b, width); fail(); } catch (BlockRenderer.RenderException e) { assertEquals(R.string.render_bad_barcode, e.messageRes); }
        }
    }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void smallDarkScreen() throws Exception {
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Bonjour ! 🎄 Joyeux Noël"));
        MainActivity a = launch(ctl);
        tap(byText(a.getWindow().getDecorView(), "Liste"));
        settle();
        Dialog d = ShadowDialog.getLatestDialog();
        shot("6-sombre", a, d);
        tap(byText(d.getWindow().getDecorView(), "Terminé"));
        shot("7-sombre", a, null);
        assertEquals(1, Ticket.fromJson(a.getSharedPreferences("aiprint", 0).getString("ticket", "")).blocks.size());
    }

    /** Autorisation, recherche, connexion et impression, avec le Bluetooth d'Android simulé. */
    @Test public void printsOverBluetooth() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT");
        final BluetoothAdapter adapter = ((BluetoothManager) app.getSystemService("bluetooth")).getAdapter();
        Shadows.shadowOf(adapter).setEnabled(true);
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Bonjour"));
        MainActivity a = launch(ctl);
        View root = a.getWindow().getDecorView();
        BluetoothDevice printer = adapter.getRemoteDevice("11:22:33:44:55:66");
        Shadows.shadowOf(printer).setName("M02 Pro");
        tap(byText(root, "Imprimer"));
        settle();
        announce(adapter, printer);
        settle();
        Dialog d = ShadowDialog.getLatestDialog();
        shot("8-recherche", a, d);
        tap(byText(d.getWindow().getDecorView(), "M02 Pro"));
        ByteArrayOutputStream received = new ByteArrayOutputStream();
        int seen = 0;
        final java.util.List<byte[]> written = new java.util.concurrent.CopyOnWriteArrayList<>();
        long end = System.currentTimeMillis() + 25000;
        BluetoothGatt gatt = null;
        while (System.currentTimeMillis() < end && byVisibleText(root, "Impression terminée") == null) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(5);
            if (gatt == null) {
                announce(adapter, printer);
                java.util.List<BluetoothGatt> l = Shadows.shadowOf(printer).getBluetoothGatts();
                if (l.isEmpty()) continue;
                gatt = l.get(0);
                BluetoothGattService s = new BluetoothGattService(java.util.UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb"), 0);
                s.addCharacteristic(new BluetoothGattCharacteristic(java.util.UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb"), BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, 16));
                BluetoothGattCharacteristic n = new BluetoothGattCharacteristic(java.util.UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb"), BluetoothGattCharacteristic.PROPERTY_NOTIFY, 1);
                s.addCharacteristic(n);
                Shadows.shadowOf(gatt).addDiscoverableService(s);
                Shadows.shadowOf(gatt).allowCharacteristicNotification(n);
                Thread.sleep(50);
                final BluetoothGattCallback real = Shadows.shadowOf(gatt).getGattCallback();
                final BluetoothGatt g0 = gatt;
                Shadows.shadowOf(gatt).setGattCallback(new BluetoothGattCallback() {
                    @Override public void onConnectionStateChange(BluetoothGatt g, int st, int n) { real.onConnectionStateChange(g, st, n); }
                    @Override public void onMtuChanged(BluetoothGatt g, int m, int st) { real.onMtuChanged(g, m, st); }
                    @Override public void onServicesDiscovered(BluetoothGatt g, int st) { real.onServicesDiscovered(g, st); }
                    @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor x, int st) { real.onDescriptorWrite(g, x, st); }
                    @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int st) {
                        written.add(Shadows.shadowOf(g0).getLatestWrittenBytes());
                        real.onCharacteristicWrite(g, c, st);
                    }
                    @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] v) { real.onCharacteristicChanged(g, c, v); }
                });
                Shadows.shadowOf(gatt).notifyConnection(printer.getAddress());
                continue;
            }
            java.util.List<byte[]> w = written;
            for (; seen < w.size(); seen++) {
                byte[] p = w.get(seen);
                byte[] reply = {1, 1};
                if (p.length == 3 && p[0] == 0x1F) { if (p[2] == 0x11) reply = new byte[]{0x1A, 6, (byte) 0x89}; if (p[2] == 8) reply = new byte[]{0x1A, 4, 47}; }
                else received.write(p);
                if (p.length >= 3 && p[p.length - 3] == 0x1B && p[p.length - 2] == 0x64) reply = new byte[]{0x1A, 0x0F, 0x0C};
                Shadows.shadowOf(gatt).getGattCallback().onCharacteristicChanged(gatt, gatt.getService(java.util.UUID.fromString("0000ff00-0000-1000-8000-00805f9b34fb")).getCharacteristic(java.util.UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb")), reply);
            }
        }
        shot("9-imprime", a, null);
        assertNotNull("pas terminé, dernier dialogue : " + ShadowDialog.getLatestDialog(), byVisibleText(root, "Impression terminée"));
        byte[] page = ProtocolTest.FakePrinter.decode(received.toByteArray());
        assertNotNull(page);
        Block b = new Block(Block.Type.TEXT);
        b.text = "Bonjour";
        assertArrayEquals(new BlockRenderer(a, new ImageStore(a)).render(b, 576).data, page);
        assertNotNull(byVisibleText(root, "M02 Pro · 47 %"));
    }

    /** Imprimante déjà associée à la tablette : elle ne s'annonce plus, on passe par le port série. */
    @Test @Config(qualifiers = "fr-w800dp-h1280dp-xhdpi") public void printsToPairedPrinterOnTablet() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).grantPermissions("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT");
        BluetoothAdapter adapter = ((BluetoothManager) app.getSystemService("bluetooth")).getAdapter();
        Shadows.shadowOf(adapter).setEnabled(true);
        BluetoothDevice printer = adapter.getRemoteDevice("11:22:33:44:55:77");
        Shadows.shadowOf(printer).setName("M02 Pro");
        Shadows.shadowOf(printer).setType(BluetoothDevice.DEVICE_TYPE_DUAL);
        Shadows.shadowOf(adapter).setBondedDevices(java.util.Collections.singleton(printer));
        // Robolectric rend toujours la même prise : on y branche une imprimante simulée.
        final ShadowBluetoothSocket socket = Shadows.shadowOf(printer.createRfcommSocketToServiceRecord(java.util.UUID.randomUUID()));
        final java.util.concurrent.atomic.AtomicReference<byte[]> page = new java.util.concurrent.atomic.AtomicReference<>();
        Thread fake = new Thread() {
            @Override public void run() {
                ByteArrayOutputStream in = new ByteArrayOutputStream();
                try {
                    while (page.get() == null) {
                        int v = socket.getOutputStreamSink().read();
                        if (v < 0) return;
                        in.write(v);
                        byte[] all = in.toByteArray();
                        if (all.length == 3 && all[0] == 0x1F) {
                            in.reset();
                            if (all[2] == 0x11) socket.getInputStreamFeeder().write(new byte[]{0x1A, 6, (byte) 0x89});
                        } else if (all.length > 9 && all[all.length - 3] == 0x1B && all[all.length - 2] == 0x64) {
                            page.set(ProtocolTest.FakePrinter.decode(all));
                        }
                    }
                    socket.getInputStreamFeeder().write(new byte[]{0x1A, 0x0F, 0x0C});
                    socket.getInputStreamFeeder().flush();
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }
        };
        fake.setDaemon(true);
        fake.start();
        MainActivity a = launch(Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Bonjour")));
        View root = a.getWindow().getDecorView();
        tap(byText(root, "Imprimer"));
        settle();
        Dialog d = ShadowDialog.getLatestDialog();
        shot("10-tablette", a, d);
        tap(byText(d.getWindow().getDecorView(), "M02 Pro"));
        long end = System.currentTimeMillis() + 20000;
        while (System.currentTimeMillis() < end && a.findViewById(android.R.id.content) != null
                && byText(root, "Impression terminée") == null && byStart(root, "Tout a été envoyé") == null) settle();
        String log = org.bizen.aiprint.ble.Journal.text();
        assertTrue(log, log.contains("classique : connecté"));
        assertTrue(log, log.contains("tout est envoyé"));
        assertNotNull(log, byText(root, "Impression terminée"));
        Block b = new Block(Block.Type.TEXT);
        b.text = "Bonjour";
        assertArrayEquals(new BlockRenderer(a, new ImageStore(a)).render(b, 576).data, page.get());
        tap(byText(root, "Texte"));
        settle();
        shot("11-tablette", a, ShadowDialog.getLatestDialog());
    }

    static View byStart(View v, String s) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(s)) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = byStart(((ViewGroup) v).getChildAt(i), s);
            if (r != null) return r;
        }
        return null;
    }

    /** Vignette demandée à un faux serveur, puis bouton « Nouveau ticket » et retour en arrière. */
    @Test public void vignetteAndNewTicket() throws Exception {
        assertEquals("https://exemple.fr/aiprint", org.bizen.aiprint.ia.DrawingClient.cleanAddress(" exemple.fr/aiprint/ "));
        assertNull(org.bizen.aiprint.ia.DrawingClient.cleanAddress("http://exemple.fr/aiprint"));
        assertNull(org.bizen.aiprint.ia.DrawingClient.cleanAddress(""));
        final java.util.List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        File sample = new File(System.getProperty("vignette", "/absent"));
        (sample.exists() ? BitmapFactory.decodeFile(sample.getPath()) : scene()).compress(Bitmap.CompressFormat.PNG, 100, png);
        final byte[] image = png.toByteArray();
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            int polls;
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws IOException {
                String path = x.getRequestURI().getPath();
                boolean ok = "Bearer abcd-efgh".equals(x.getRequestHeaders().getFirst("Authorization"));
                byte[] body = new byte[0];
                x.getRequestBody().transferTo(new ByteArrayOutputStream() {
                    @Override public void write(byte[] b, int off, int len) { calls.add(new String(b, off, len, java.nio.charset.StandardCharsets.UTF_8)); }
                });
                calls.add(x.getRequestMethod() + " " + path);
                if (path.endsWith("/image")) body = image;
                else if (!x.getRequestMethod().equals("DELETE") && !path.endsWith("/access")) body = (polls++ < 1 ? "{\"id\":\"a1\",\"state\":\"running\",\"remaining\":130}" : "{\"id\":\"a1\",\"state\":\"done\"}").getBytes();
                x.sendResponseHeaders(ok ? 200 : 401, body.length == 0 ? -1 : body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        try {
            ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class,
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Pour toi"));
            MainActivity a = launch(ctl);
            View root = a.getWindow().getDecorView();
            tap(byText(root, "Vignette"));
            settle();
            // Sans serveur, le bouton est grisé et mène au réglage.
            assertEquals(org.bizen.aiprint.ui.ServerActivity.class.getName(), Shadows.shadowOf(a).getNextStartedActivity().getComponent().getClassName());
            assertTrue(((View) byText(root, "Vignette").getParent()).getAlpha() < 0.5f);
            shot("12-grise", a, null);
            ctl.pause();
            a.getSharedPreferences("service", 0).edit().putString("address", "http://127.0.0.1:" + server.getAddress().getPort())
                    .putString("code", "abcd-efgh").commit();
            ctl.resume();
            settle();
            assertEquals(1, ((View) byText(root, "Vignette").getParent()).getAlpha(), 0);
            tap(byText(root, "Vignette"));
            settle();
            Dialog d = ShadowDialog.getLatestDialog();
            field(d.getWindow().getDecorView()).setText("Un chat qui lit un journal");
            tap(byText(d.getWindow().getDecorView(), "Gravure"));
            shot("13-vignette", a, d);
            tap(((AlertDialog) d).getButton(AlertDialog.BUTTON_POSITIVE));
            settle();
            assertNotNull(byVisibleText(root, "Vignette en cours, encore 3 min environ"));
            shot("14-attente", a, null);
            for (int i = 0; i < 20 && byVisibleText(root, "Vignette ajoutée au ticket") == null; i++) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
                settle();
            }
            shot("15-recue", a, null);
            assertTrue(calls.toString(), calls.contains("DELETE /api/images/a1"));
            assertTrue(calls.toString(), calls.toString().contains("\"style\":\"gravure\""));
            Ticket t = Ticket.fromJson(a.getSharedPreferences("aiprint", 0).getString("ticket", ""));
            assertEquals(2, t.blocks.size());
            assertEquals("Un chat qui lit un journal", t.blocks.get(1).text);
            tap(byText(root, "Nouveau ticket"));
            settle();
            assertEquals("[]", a.getSharedPreferences("aiprint", 0).getString("ticket", ""));
            tap(byVisibleText(root, "Rétablir"));
            ctl.pause();
            assertEquals(2, Ticket.fromJson(a.getSharedPreferences("aiprint", 0).getString("ticket", "")).blocks.size());
        } finally {
            server.stop(0);
        }
    }

    /** Liste partagée depuis Google Keep : titre, cases, lignes déjà cochées. */
    @Test public void sharedChecklist() throws Exception {
        String keep = "[ ] Lait\n[x] Pain\n[ ] Pommes [bio]\n[ ] ";
        MainActivity a = launch(Robolectric.buildActivity(MainActivity.class, new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Courses").putExtra(Intent.EXTRA_TEXT, keep)));
        View root = a.getWindow().getDecorView();
        shot("16-keep", a, null);
        java.util.List<Block> l = org.bizen.aiprint.doc.SharedText.blocks("Courses", keep);
        assertEquals(2, l.size());
        assertEquals("Courses", l.get(0).text);
        assertEquals("Lait\n[x] Pain\nPommes [bio]", l.get(1).text);
        tap((View) byDescription(root, "Liste à cocher " + l.get(1).text));
        settle();
        Dialog d = ShadowDialog.getLatestDialog();
        tap(byText(d.getWindow().getDecorView(), "Cacher les lignes cochées"));
        shot("17-keep", a, d);
        BlockRenderer r = new BlockRenderer(a, new ImageStore(a));
        assertEquals("lignes cochées masquées dès le partage", Block.HIDE_CHECKED, l.get(1).style);
        int left = r.render(l.get(1), 576).height;
        l.get(1).style = 0;
        assertTrue(left < r.render(l.get(1), 576).height);
        tap(byText(d.getWindow().getDecorView(), "Terminé"));
        settle();
        Ticket t = Ticket.fromJson(a.getSharedPreferences("aiprint", 0).getString("ticket", ""));
        assertEquals("le bouton les réaffiche", 0, t.blocks.get(1).style);
        // Autres écritures des cases, titre dans le texte, et texte ordinaire laissé tel quel.
        l = org.bizen.aiprint.doc.SharedText.blocks(null, "Valise\n☐ Pull\n☑ Carte\n- [X] Billets\n✔️ Clés");
        assertEquals("Valise", l.get(0).text);
        assertEquals("Pull\n[x] Carte\n[x] Billets\n[x] Clés", l.get(1).text);
        l = org.bizen.aiprint.doc.SharedText.blocks("Objet", "Lait\n- Pain [1]\nPommes");
        assertEquals(1, l.size());
        assertEquals(Block.Type.TEXT, l.get(0).type);
        assertEquals("Lait\nPain [1]\nPommes", org.bizen.aiprint.doc.SharedText.toList(l.get(0)).text);
    }

    private static View byDescription(View v, String s) {
        CharSequence d = v.getContentDescription();
        if (d != null && d.toString().endsWith(s.substring(s.indexOf("Lait")))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = byDescription(((ViewGroup) v).getChildAt(i), s);
            if (r != null) return r;
        }
        return null;
    }

    /** Un texte ordinaire devient une liste d'un bouton. */
    @Test public void textBecomesList() throws Exception {
        MainActivity a = launch(Robolectric.buildActivity(MainActivity.class,
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Lait\nPain")));
        tap(byDescription(a.getWindow().getDecorView(), "Lait\nPain"));
        settle();
        shot("18-texte", a, ShadowDialog.getLatestDialog());
        tap(byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Transformer en liste à cocher"));
        settle();
        tap(byText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), "Terminé"));
        Ticket t = Ticket.fromJson(a.getSharedPreferences("aiprint", 0).getString("ticket", ""));
        assertEquals(1, t.blocks.size());
        assertEquals(Block.Type.LIST, t.blocks.get(0).type);
    }

    @Test public void serverScreen() throws Exception { server("s-tel"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void serverSmallScreen() throws Exception { server("s-petit"); }

    /** Connexion, panne, code refusé, déconnexion. */
    private void server(String prefix) throws Exception {
        final int[] answer = {200};
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws IOException {
                x.sendResponseHeaders(answer[0], -1);
                x.close();
            }
        });
        server.start();
        try {
            org.bizen.aiprint.ui.ServerActivity a = Robolectric.buildActivity(org.bizen.aiprint.ui.ServerActivity.class).setup().get();
            View root = a.getWindow().getDecorView();
            assertNotNull(byText(root, "Aucun serveur connecté"));
            assertNull(KidsTest.described(root, "Déconnecter"));
            shot(prefix + "-1", a, null);
            field(root).setText("http://exemple.fr");
            tap(byText(root, "Se connecter"));
            assertTrue(Lang.of("Adresse incorrecte. Elle doit être en https.").contains(String.valueOf(field(root).getError())));
            android.content.SharedPreferences p = a.getSharedPreferences("service", 0);
            p.edit().putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").putString("pending", "a1").commit();
            a = Robolectric.buildActivity(org.bizen.aiprint.ui.ServerActivity.class).setup().get();
            root = a.getWindow().getDecorView();
            settle();
            assertNotNull(byText(root, "Connecté"));
            assertNull(field(root));
            shot(prefix + "-2", a, null);
            answer[0] = 503;
            a = Robolectric.buildActivity(org.bizen.aiprint.ui.ServerActivity.class).setup().get();
            root = a.getWindow().getDecorView();
            settle();
            assertNotNull(byText(root, "Le serveur ne répond pas"));
            assertFalse(new org.bizen.aiprint.ia.Server(a).isReady());
            shot(prefix + "-3", a, null);
            answer[0] = 401;
            tap(byText(root, "Réessayer"));
            settle();
            assertNotNull(byText(root, "Code d'accès refusé"));
            tap(KidsTest.described(root, "Déconnecter"));
            settle();
            shot(prefix + "-4", a, null);
            assertNotNull(byText(root, "Déconnecté"));
            assertFalse(new org.bizen.aiprint.ia.Server(a).isReady());
            assertEquals("code gardé", "abcd", p.getString("code", null));
            assertEquals("a1", p.getString("pending", null));
            assertNull("plus de demande", new org.bizen.aiprint.ia.Pending(a, "").id());
            // Rouvert, l'écran reste déconnecté ; une touche suffit à reprendre.
            answer[0] = 200;
            a = Robolectric.buildActivity(org.bizen.aiprint.ui.ServerActivity.class).setup().get();
            root = a.getWindow().getDecorView();
            settle();
            assertNotNull(byText(root, "Déconnecté"));
            tap(byText(root, "Se reconnecter"));
            settle();
            assertNotNull(byText(root, "Connecté"));
            assertEquals("a1", new org.bizen.aiprint.ia.Pending(a, "").id());
            tap(byText(root, "Changer l'adresse ou le code"));
            assertTrue(field(root).getText().toString().contains("127.0.0.1"));
            shot(prefix + "-5", a, null);
        } finally {
            server.stop(0);
        }
    }

    @Test public void serverActivity() throws Exception { activity("s-activite"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void serverActivitySmallScreen() throws Exception { activity("s-activite-petit"); }

    /** Dessins en cours et en attente, appareils, derniers dessins ; rien du tout avec un serveur plus ancien. */
    private void activity(String shot) throws Exception {
        final String[] answer = {"{\"running\":{\"kind\":\"fresque\",\"device\":\"SM-X210\",\"remaining\":12,\"progress\":0.4},"
                + "\"waiting\":[{\"kind\":\"photo\",\"device\":\"Pixel 8\",\"remaining\":30}],\"reason\":null,"
                + "\"finished\":[{\"kind\":\"vignette\",\"device\":\"Pixel 8\",\"state\":\"done\",\"seconds\":20,\"ago\":250}],"
                + "\"devices\":[{\"name\":\"SM-X210\",\"ago\":2},{\"name\":\"Pixel 8\",\"ago\":240}]}"};
        final java.util.List<String> names = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new com.sun.net.httpserver.HttpHandler() {
            @Override public void handle(com.sun.net.httpserver.HttpExchange x) throws IOException {
                names.add(String.valueOf(x.getRequestHeaders().getFirst("X-AiPrint-Device")));
                if (!"AiPrint".equals(x.getRequestHeaders().getFirst("User-Agent"))) names.add("null");
                boolean known = !x.getRequestURI().getPath().equals("/api/activity") || answer[0] != null;
                byte[] body = (known && answer[0] != null ? answer[0] : "{}").getBytes("UTF-8");
                x.sendResponseHeaders(known ? 200 : 404, body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        try {
            RuntimeEnvironment.getApplication().getSharedPreferences("service", 0).edit()
                    .putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").commit();
            org.bizen.aiprint.ui.ServerActivity a = Robolectric.buildActivity(org.bizen.aiprint.ui.ServerActivity.class).setup().get();
            View root = a.getWindow().getDecorView();
            settle();
            settle();
            assertNotNull(byText(root, "En ce moment"));
            assertNotNull(byText(root, "En attente"));
            assertNotNull(byText(root, "Appareils actifs"));
            assertFalse(names.contains("null"));
            shot(shot, a, null);
            answer[0] = "{\"running\":null,\"waiting\":[{\"kind\":\"vignette\",\"device\":\"\"}],\"reason\":\"gpu\",\"finished\":[],\"devices\":[]}";
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
            settle();
            assertNull(byText(root, "Appareils actifs"));
            assertNotNull(byText(root, "Un autre programme utilise la carte graphique. Le dessin commencera dès qu'elle sera libre."));
            answer[0] = null;
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
            settle();
            assertNull(byText(root, "En ce moment"));
            assertNotNull(byText(root, "Connecté"));
        } finally {
            server.stop(0);
        }
    }

    static View byVisibleText(View v, String s) {
        View r = byText(v, s);
        for (View p = r; p != null; p = p.getParent() instanceof View ? (View) p.getParent() : null)
            if (p.getVisibility() != View.VISIBLE) return null;
        return r;
    }

    static void announce(BluetoothAdapter adapter, BluetoothDevice device) {
        android.bluetooth.le.ScanResult r = new android.bluetooth.le.ScanResult(device, 0, 0, 0, 0, 0, -50, 0, null, 0);
        for (android.bluetooth.le.ScanCallback c : Shadows.shadowOf(adapter.getBluetoothLeScanner()).getScanCallbacks()) c.onScanResult(1, r);
    }
}
