package org.bizen.aiprint;

import static org.junit.Assert.*;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.graphics.Bitmap;
import android.view.View;
import android.widget.GridView;
import com.sun.net.httpserver.*;
import java.io.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bizen.aiprint.doc.Ticket;
import org.bizen.aiprint.ia.*;
import org.bizen.aiprint.kids.Gallery;
import org.bizen.aiprint.ui.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Une image terminée ne se perd jamais : écran ouvert, application fermée ou réseau coupé. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w800dp-h1280dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ImagesTest {
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private volatile String state = "running";
    private volatile int failing;
    private Application app;
    private HttpServer server;

    static byte[] picture() {
        File sample = new File(System.getProperty("vignette", "/absent"));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        (sample.exists() ? android.graphics.BitmapFactory.decodeFile(sample.getPath()) : ScreenTest.scene()).compress(Bitmap.CompressFormat.PNG, 100, png);
        return png.toByteArray();
    }

    @Before public void start() throws Exception {
        FetchService.setWatched(Pending.NORMAL, false); // un autre test a pu laisser un écran ouvert
        FetchService.setWatched(Pending.KIDS, false);
        Lang.choose();
        app = RuntimeEnvironment.getApplication();
        final byte[] image = picture();
        server = HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new HttpHandler() {
            @Override public void handle(HttpExchange x) throws IOException {
                x.getRequestBody().readAllBytes();
                String path = x.getRequestURI().getPath();
                calls.add(x.getRequestMethod() + " " + path);
                byte[] body = x.getRequestMethod().equals("DELETE") ? new byte[0] : path.endsWith("/image") ? image
                        : ("{\"id\":\"a1\",\"state\":\"" + state + "\",\"remaining\":130}").getBytes();
                x.sendResponseHeaders(failing != 0 ? failing : 200, body.length == 0 ? -1 : body.length);
                x.getResponseBody().write(body);
                x.close();
            }
        });
        server.start();
        app.getSharedPreferences("service", 0).edit().putString("address", "http://127.0.0.1:" + server.getAddress().getPort()).putString("code", "abcd").commit();
    }

    @After public void stop() { server.stop(0); }

    private JobInfo job(int id) { return app.getSystemService(JobScheduler.class).getPendingJob(id); }

    private void pending(String slot) {
        app.getSharedPreferences("service", 0).edit().putString(slot + "pending", "a1").putString(slot + "description", "Un chat pirate")
                .putInt(slot + "style", 2).putInt(slot + "remaining", 130).commit();
        FetchService.schedule(app, slot);
    }

    /** Ce que fait Android quand le moment est venu. */
    private void runJob(int id) throws Exception {
        JobParameters p = org.robolectric.shadow.api.Shadow.newInstanceOf(JobParameters.class);
        org.robolectric.util.ReflectionHelpers.setField(p, "extras", job(id).getExtras());
        org.robolectric.util.ReflectionHelpers.setField(p, "jobId", id);
        app.getSystemService(JobScheduler.class).cancel(id);
        assertTrue(Robolectric.buildService(FetchService.class).create().get().onStartJob(p));
        ScreenTest.settle();
        ScreenTest.settle();
    }

    private Notification notification(int id) {
        return Shadows.shadowOf(app.getSystemService(NotificationManager.class)).getNotification(id);
    }

    @Test public void arrivesWhileClosed() throws Exception {
        pending(Pending.NORMAL);
        assertEquals(130000, job(1).getMinLatencyMillis());
        runJob(1);
        assertNull(notification(1));
        assertNotNull("encore en cours : une autre visite est prévue", job(1));
        state = "done";
        runJob(1);
        assertNull(job(1));
        Gallery g = new Gallery(app, Gallery.NORMAL);
        assertEquals(1, g.count());
        String file = g.files().get(0);
        assertEquals("Un chat pirate", g.description(file));
        assertEquals(2, g.style(file));
        assertTrue(calls.indexOf("DELETE /api/images/a1") > calls.indexOf("GET /api/images/a1/image"));
        Notification n = notification(1);
        assertTrue(Lang.of("Votre image est prête").contains(n.extras.getString(Notification.EXTRA_TITLE)));
        Intent[] open = Shadows.shadowOf(n.contentIntent).getSavedIntents();
        assertEquals(ImagesActivity.class.getName(), open[1].getComponent().getClassName());
        assertEquals(file, open[1].getStringExtra(ImagesActivity.IMAGE));
        // L'annonce ouvre l'image ; au retour sur le ticket, elle y est ajoutée.
        ImagesActivity a = Robolectric.buildActivity(ImagesActivity.class, open[1]).setup().get();
        ScreenTest.settle();
        assertNull("annonce retirée", notification(1));
        assertNotNull(ScreenTest.byText(a.getWindow().getDecorView(), "Ajouter au ticket"));
        MainActivity m = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        ScreenTest.settle();
        assertNotNull(ScreenTest.byVisibleText(m.getWindow().getDecorView(), "Vignette ajoutée au ticket"));
        Ticket t = Ticket.fromJson(app.getSharedPreferences("aiprint", 0).getString("ticket", ""));
        assertEquals(1, t.blocks.size());
        assertEquals("Un chat pirate", t.blocks.get(0).text);
        assertEquals("gardée après l'ajout", 1, g.count());
    }

    /** Le cas qui perdait l'image : l'écran se ferme pendant la réception. */
    @Test public void survivesClosingDuringReception() throws Exception {
        state = "done";
        pending(Pending.NORMAL);
        ActivityController<MainActivity> ctl = Robolectric.buildActivity(MainActivity.class).setup();
        ctl.pause().stop().destroy();
        ScreenTest.settle();
        assertEquals(1, new Gallery(app, Gallery.NORMAL).count());
        MainActivity m = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        ScreenTest.settle();
        assertNotNull(ScreenTest.byVisibleText(m.getWindow().getDecorView(), "Vignette ajoutée au ticket"));
    }

    @Test public void kidDrawingIsAnnounced() throws Exception {
        state = "done";
        pending(Pending.KIDS);
        runJob(2);
        Notification n = notification(2);
        assertTrue(Lang.of("Ton dessin est prêt !").contains(n.extras.getString(Notification.EXTRA_TITLE)));
        KidsActivity a = Robolectric.buildActivity(KidsActivity.class, Shadows.shadowOf(n.contentIntent).getSavedIntents()[1]).setup().get();
        View root = a.getWindow().getDecorView();
        ScreenTest.shot("i-enfant", a, null);
        ScreenTest.tap(KidsTest.described(root, "Supprimer"));
        ScreenTest.settle();
        ScreenTest.tap(((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE));
        ScreenTest.settle();
        assertEquals(0, new Gallery(app, Gallery.KIDS).count());
        assertNotNull(ScreenTest.byVisibleText(root, "Mode normal"));
    }

    @Test public void failures() throws Exception {
        failing = 503; // serveur arrêté : la demande reste en cours
        pending(Pending.NORMAL);
        runJob(1);
        assertNull(notification(1));
        assertNotNull(new Pending(app, Pending.NORMAL).id());
        failing = 0;
        state = "failed";
        FetchService.schedule(app, Pending.NORMAL);
        runJob(1);
        assertNotNull(notification(1));
        assertNull(new Pending(app, Pending.NORMAL).id());
        MainActivity m = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class));
        assertNotNull(ScreenTest.byVisibleText(m.getWindow().getDecorView(), "Le serveur n'a pas réussi à créer la vignette. Réessayez."));
    }

    @Test public void gallery() throws Exception { browse("i-tablette"); }

    @Test @Config(qualifiers = "fr-w360dp-h640dp-night-xhdpi", fontScale = 1.3f) public void smallScreen() throws Exception { browse("i-petit"); }

    private void browse(String prefix) throws Exception {
        ImagesActivity none = Robolectric.buildActivity(ImagesActivity.class).setup().get();
        ScreenTest.shot(prefix + "-0", none, null);
        Gallery g = new Gallery(app, Gallery.NORMAL), k = new Gallery(app, Gallery.KIDS);
        byte[] png = picture();
        for (int i = 0; i < 6; i++) g.add(png, "Un chat qui lit un journal " + i, 1);
        Thread.sleep(20);
        String kid = k.add(png, "a dragon", 4);
        ImagesActivity a = Robolectric.buildActivity(ImagesActivity.class).setup().get();
        View root = a.getWindow().getDecorView();
        ScreenTest.shot(prefix + "-1", a, null);
        GridView grid = CreationTest.find(root, GridView.class);
        assertEquals(7, grid.getAdapter().getCount());
        grid.performItemClick(grid.getChildAt(1), 1, 1);
        ScreenTest.shot(prefix + "-2", a, null);
        assertNotNull(ScreenTest.byText(root, "Un chat qui lit un journal 5"));
        ScreenTest.tap(ScreenTest.byText(root, "Imprimer"));
        assertNotNull(Shadows.shadowOf(a).getLastRequestedPermission());
        ScreenTest.tap(KidsTest.described(root, "Supprimer"));
        ScreenTest.settle();
        ScreenTest.tap(((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE));
        ScreenTest.settle();
        assertEquals(5, g.count());
        // Un dessin de l'enfant rejoint le ticket, sans quitter sa galerie.
        CreationTest.find(root, GridView.class).performItemClick(null, 0, 0);
        ScreenTest.settle();
        Shadows.shadowOf(a).clearNextStartedActivities();
        ScreenTest.tap(ScreenTest.byText(root, "Ajouter au ticket"));
        Intent add = Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(kid, add.getStringExtra(ImagesActivity.IMAGE));
        MainActivity m = ScreenTest.launch(Robolectric.buildActivity(MainActivity.class, add));
        ScreenTest.shot(prefix + "-3", m, null);
        assertNotNull(ScreenTest.byVisibleText(m.getWindow().getDecorView(), "Vignette ajoutée au ticket"));
        assertEquals(1, k.count());
    }

    @Test public void refusesOtherFiles() throws Exception {
        try {
            new Gallery(app, Gallery.NORMAL).read("../../shared_prefs/service.xml");
            fail();
        } catch (IOException expected) {
            // nom refusé
        }
    }
}
