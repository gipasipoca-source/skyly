package it.stagioni.wallpaper;
import android.app.Activity; import android.graphics.*; import android.view.View; import org.junit.*; import org.junit.runner.RunWith; import org.json.*;
import org.robolectric.*; import org.robolectric.annotation.*; import java.io.*; import java.util.*; import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "it-w360dp-h780dp-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Checks {
  static long utc(int y,int m,int d,int h,int mi){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("UTC"));c.clear();c.set(y,m-1,d,h,mi);return c.getTimeInMillis();}
  /** Le prove non chiamano GitHub: il controllo automatico risulta appena fatto. */
  @Before public void fermo() { UpdateNotifier.visible = false; Updates.prefs(RuntimeEnvironment.getApplication()).edit().clear().putLong("attempt", System.currentTimeMillis()).commit(); }
  @Test public void sole() {
    assertEquals(71.5, Astro.at(utc(2026,6,21,11,12),41.9,12.5).sunElev, .5); // Roma, mezzogiorno solare: 90-41.9+23.44
    assertEquals(24.7, Astro.at(utc(2026,12,21,11,8),41.9,12.5).sunElev, .5);
    assertTrue(Astro.at(utc(2026,6,21,3,0),41.9,12.5).sunX < .3); assertTrue(Astro.at(utc(2026,6,21,18,0),41.9,12.5).sunX > .7);
    double p = Astro.at(utc(2000,1,6,18,14),0,0).moonPhase; assertTrue(""+p, p<.02||p>.98); // luna nuova nota
    assertEquals(.5, Astro.at(utc(2000,1,21,4,40),0,0).moonPhase, .02); // piena, eclissi del 21/1/2000
  }
  @Test public void faro() { // tutta la base del faro deve poggiare sulla roccia, su ogni schermo
    for (int[] z : new int[][]{{720,1457},{720,1560},{540,1200},{720,1280},{900,1200},{1200,900},{1560,720}}) { Land l = new Land(Land.MARE, z[0], z[1], 15, 0); float half = Math.min(z[0], z[1] * .6f) * .23f * .15f, x = Land.FARO * l.lw;
      assertTrue("cima tagliata", l.beaconY - Math.min(z[0], z[1] * .6f) * .23f * .16f > l.top[2]); Bitmap b = l.layer[2]; int y = (int) (.538f * z[1] - l.top[2] + z[1] * .012f); for (float q = -half; q <= half; q += 1) assertTrue(z[0] + "x" + z[1] + " a " + q, Color.alpha(b.getPixel((int) (x + q), y)) > 250); } }
  @Test public void intervallo() {
    android.content.Context c = RuntimeEnvironment.getApplication(); long t = System.currentTimeMillis(); Weather.prefs(c).edit().clear().putLong("wxAt", t).commit(); assertEquals(30, Weather.minutes(c));
    for (int m : Weather.STEPS) { if (m == Weather.LIVE) continue; Weather.setMinutes(c, m); assertFalse(Weather.due(c, t + (m - 1) * 60000L)); assertTrue(Weather.due(c, t + m * 60000L)); assertTrue(m * 60000L < Weather.STALE); }
    Weather.setMinutes(c, 7); assertEquals(30, Weather.minutes(c)); }
  @Test public void rete() throws Exception { // dal vero: città dal fuso orario, poi meteo
    org.robolectric.shadows.ShadowLog.stream = System.out; android.content.Context c = RuntimeEnvironment.getApplication(); TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome")); java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
    Weather.prefs(c).edit().clear().commit(); Weather.refreshIfNeeded(c, l::countDown); assertTrue(l.await(40, java.util.concurrent.TimeUnit.SECONDS)); Sky s = Weather.current(c, System.currentTimeMillis());
    System.out.println("RETE " + Weather.place(c).name + " " + s.temp + " codice " + s.code); assertTrue(Weather.place(c).name.startsWith("Roma")); Assume.assumeTrue("servizio oltre il limite giornaliero", s.code >= 0);
  }
  @Test public void meteo() throws Exception {
    Sky s = Sky.fromJson(new JSONObject("{\"time\":\"2026-12-29T05:45\",\"interval\":900,\"weather_code\":73,\"precipitation\":0.3,\"cloud_cover\":100,\"temperature_2m\":-1.2,\"wind_speed_10m\":9.0,\"snow_depth\":0.12}"));
    assertEquals(.7f, s.snow, 0); assertEquals(1f, s.ground, .1f); assertEquals(0f, s.rain, 0);
    s = Sky.fromJson(new JSONObject("{\"weather_code\":0,\"cloud_cover\":4,\"temperature_2m\":21,\"wind_speed_10m\":5,\"snow_depth\":null}")); assertEquals(0f, s.ground, 0);
    for (int c = 0; c < 100; c++) Sky.fromCode(c);
    s = Sky.fromJson(new JSONObject("{\"latitude\":46.540836,\"longitude\":10.132775,\"current_units\":{\"time\":\"iso8601\"},\"current\":{\"time\":\"2026-12-29T05:00\",\"interval\":900,\"weather_code\":0,\"cloud_cover\":0,\"temperature_2m\":-6.4,\"wind_speed_10m\":4.8,\"snow_depth\":0.49}}").getJSONObject("current")); // risposta vera di Open-Meteo, Livigno
    assertEquals(-6.4f, s.temp, .01); assertEquals(1f, s.ground, 0); assertEquals(0f, s.cloud, 0);
    assertEquals("Roma, Lazio, Italia", Weather.parsePlaces("{\"results\":[{\"name\":\"Roma\",\"latitude\":41.89,\"longitude\":12.51,\"country\":\"Italia\",\"admin1\":\"Lazio\"}]}").get(0).name);
    assertTrue(Weather.parsePlaces("{\"generationtime_ms\":0.5}").isEmpty());
    Locale.setDefault(Locale.ITALY); assertTrue(Weather.forecastUrl(new Weather.Place("x",41.891,12.5)).contains("latitude=41.9&longitude=12.5&"));
  }
  @Test public void stagioni() { for (double lat : new double[]{45,-34}) { int d = World.seasonDay(utc(2026,7,15,12,0), lat); assertTrue(lat > 0 ? d > 180 && d < 210 : d < 30); } assertEquals(365, World.seasonDay(utc(2028,12,31,12,0), 45)); }
  @Test public void bordi() { for (int[] z : new int[][]{{1600,720},{320,480},{1200,1000}}) for (int day : new int[]{1,130,328}) for (int kd = 0; kd < Land.NAMES.length; kd++) { Scene s = new Scene(true); s.kind = kd; s.resize(z[0]/2, z[1]/2); s.day = day; s.offset = 1; s.draw(new Canvas(Bitmap.createBitmap(z[0]/2, z[1]/2, Bitmap.Config.ARGB_8888)), .03f); } }
  /** Temi: chi aveva Giornale passa ad Automatico; Dinamico è leggibile con ogni tinta e prima di Android 12 ripiega. */
  @Test public void temi() {
    android.content.Context c = RuntimeEnvironment.getApplication(); assertFalse(Arrays.asList(Look.IDS).contains("newspaper")); assertEquals(Look.IDS.length, Look.NAMES.length);
    Weather.prefs(c).edit().putString("theme", "auto").commit(); int auto = Look.of(c).signature(); Weather.prefs(c).edit().putString("theme", "newspaper").commit(); assertEquals("auto", Look.id(c)); assertEquals(auto, Look.of(c).signature());
    Weather.prefs(c).edit().putString("theme", "dynamic").commit(); assertNotEquals(auto, Look.of(c).signature());
    float[] tone = {1, .99f, .95f, .90f, .80f, .70f, .60f, .50f, .40f, .30f, .20f, .10f, 0};
    for (int kd = 0; kd < Land.NAMES.length; kd++) for (int day : new int[]{20, 110, 200, 300}) { float[] hsv = new float[3]; Color.colorToHSV(World.palette(kd, day)[0], hsv);
      DynamicColors.Source src = (g, t) -> { float[] sat = {.7f, .3f, .05f, .1f}; return hsl(hsv[0], sat[g], tone[t]); };
      assertNull(DynamicColors.forDevice(30, src, false)); for (boolean n : new boolean[]{false, true}) assertNotNull(Land.NAMES[kd] + day + n, DynamicColors.forDevice(34, src, n)); }
    assertNull(DynamicColors.forDevice(34, (g, t) -> { throw new Exception(); }, true));
  }
  /** Tinta h con la luminosità percepita (L* 0..1) dei toni di Android, non quella HSL. */
  private static int hsl(float h, float s, float tone) { double L = tone * 100, y = L > 8 ? Math.pow((L + 16) / 116, 3) : L / 903.3; float lo = 0, hi = 1; for (int i = 0; i < 24; i++) { float m = (lo + hi) / 2; if (DynamicColors.lum(raw(h, s, m)) < y) lo = m; else hi = m; } return raw(h, s, hi); }
  private static int raw(float h, float s, float l) { float c = (1 - Math.abs(2 * l - 1)) * s; int v = Color.HSVToColor(new float[]{h, 1, 1}); float m = l - c / 2; int r = Math.round(255 * (Color.red(v) / 255f * c + m)), g = Math.round(255 * (Color.green(v) / 255f * c + m)), b = Math.round(255 * (Color.blue(v) / 255f * c + m)); return Color.rgb(r, g, b); }
  /** Sfondo e anteprima disegnano la Terra insieme, a misure diverse: non devono pestarsi i piedi. */
  @Test public void insieme() throws Exception {
    Space.res = RuntimeEnvironment.getApplication().getResources(); java.util.concurrent.ExecutorService x = java.util.concurrent.Executors.newFixedThreadPool(3); List<java.util.concurrent.Future<?>> all = new ArrayList<>();
    for (int[] z : new int[][]{{240, 486}, {360, 400}, {180, 700}}) all.add(x.submit(() -> { for (int i = 0; i < 5; i++) { Space.View v = new Space.View(); v.day = 100 + i; new Space(v, z[0], z[1]); } }));
    try { for (java.util.concurrent.Future<?> q : all) q.get(); } finally { x.shutdownNow(); }
  }
  /** Segnalazione vera: codice 61 (pioggia) con 0 mm e nebbia fitta. Niente pioggia sullo sfondo se non cade acqua. */
  @Test public void pioggiaVera() throws Exception {
    Sky s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":61,\"precipitation\":0.0,\"cloud_cover\":100,\"visibility\":580.0,\"temperature_2m\":2.8}")); assertEquals(0f, s.rain, 0); assertTrue(s.fog > 0);
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":51,\"precipitation\":0.0,\"cloud_cover\":100,\"visibility\":null}")); assertEquals(0f, s.rain + s.fog, 0); assertEquals(1f, s.cloud, 0);
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":95,\"precipitation\":0.0}")); assertFalse(s.storm);
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":61,\"precipitation\":0.1}")); assertTrue(s.rain > .2f && s.rain < .4f);
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":65,\"precipitation\":2.0}")); assertEquals(1f, s.rain, 0);
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":73,\"precipitation\":0.2,\"temperature_2m\":-1}")); assertEquals(.7f, s.snow, 0);
    long t = 1798607700L; JSONObject all = new JSONObject("{\"current\":{\"time\":" + t + ",\"interval\":900,\"weather_code\":63,\"precipitation\":0.8},\"hourly\":{\"time\":[1798606800,1798610400,1798614000],\"weather_code\":[63,61,3],\"precipitation\":[2.0,0.6,0.0],\"visibility\":[null,9000,9000]}}");
    assertTrue(Sky.fromJson(Weather.pick(all, t * 1000, true)).rain > .5f); // appena scaricato
    Sky f = Sky.fromJson(Weather.pick(all, 1798610300000L, false)); assertEquals(0f, f.rain, 0); assertEquals(1f, f.cloud, 0); assertNull(Weather.pick(all, 1798620000000L, false)); // la pioggia prevista non si disegna, poi cielo neutro
    s = Sky.fromJson(new JSONObject("{\"interval\":900,\"weather_code\":63,\"precipitation\":null}")); assertEquals(0f, s.rain, 0);
    assertTrue(Weather.fresh(19 * 60000L, 15)); assertFalse(Weather.fresh(20 * 60000L, 15)); assertTrue(Weather.fresh(59 * 60000L, 180)); assertFalse(Weather.fresh(60 * 60000L, 180)); assertFalse(Weather.fresh(-1, 15));
    // Tutto il giro come sul telefono: pioggia misurata, poi il telefono resta fermo due ore e si riaccende.
    android.content.Context c = RuntimeEnvironment.getApplication(); long now = System.currentTimeMillis(), h = now / 3600000 * 3600;
    String wx = "{\"skyly144\":1,\"current\":{\"time\":" + now / 1000 + ",\"interval\":900,\"weather_code\":63,\"precipitation\":0.8},\"hourly\":{\"time\":[" + h + "," + (h + 3600) + "," + (h + 7200) + "," + (h + 10800) + "],\"weather_code\":[63,63,63,63],\"precipitation\":[2,2,2,2]}}";
    Weather.prefs(c).edit().putInt("every", 15).putString("wx", wx).putLong("wxAt", now).commit(); assertTrue(Weather.current(c, now).rain > .5f); assertFalse(Weather.due(c, now));
    assertEquals(0f, Weather.current(c, now + 7000000).rain, 0); assertTrue(Weather.due(c, now + 7000000));
    Weather.prefs(c).edit().putString("wx", wx.replace("skyly144", "x")).commit(); assertTrue(Weather.due(c, now)); Weather.prefs(c).edit().clear().commit();
  }
  private static JSONObject metar(String id, double lat, double lon, Object wx, long at, String raw) throws Exception { return new JSONObject().put("icaoId", id).put("lat", lat).put("lon", lon).put("wxString", wx == null ? JSONObject.NULL : wx).put("obsTime", at / 1000).put("rawOb", raw); }
  private static Sky with(String cur, JSONObject seen) throws Exception { JSONObject o = new JSONObject(cur); Weather.confirm(o, seen); return Sky.fromJson(o); }
  /** Come Fuelly 1.8.2: la pioggia stimata va confermata dalla stazione vicina. I dati delle stazioni sono quelli veri del 30 dicembre 2026, 13:20 UTC. */
  @Test public void stazione() throws Exception {
    Object[][] wx = {{"-RA BR", 61}, {"RA", 63}, {"+RA", 65}, {"TSRA", 95}, {"SHSN", 73}, {"+RASN", 75}, {"-DZ BR", 61}, {"FZDZ", 63}, {"VCSH", 0}, {"VCTSRA", 0}, {"RERA", 0}, {"BR", 0}, {"TS", 0}, {"", 0}}; for (Object[] x : wx) assertEquals((String) x[0], x[1], (Object) Weather.falling((String) x[0]));
    long n = 1798638568000L, t = 1798636800000L; JSONArray l = new JSONArray().put(metar("LIME", 45.674, 9.704, "-DZ BR", t, "")).put(metar("LIPO", 45.429, 10.331, "-RA", t, "")).put(metar("LIPX", 45.387, 10.872, "BR", t, "")).put(metar("LIPL", 45.432, 10.268, "-DZ BR", 1798636080000L, "")).put(metar("LIMS", 44.913, 9.723, "BR", 1798635300000L, "")).put(metar("LIMP", 44.825, 10.296, "BR", 1798635000000L, ""));
    String rain = "{\"interval\":900,\"weather_code\":61,\"precipitation\":0.2,\"visibility\":9000,\"cloud_cover\":100}", clear = "{\"interval\":900,\"weather_code\":0,\"precipitation\":0,\"cloud_cover\":0}", snow = "{\"interval\":900,\"weather_code\":73,\"precipitation\":0.3}";
    JSONObject dry = Weather.nearest(l, 44.9, 10.6, n); assertEquals("LIMP", dry.getString("id")); assertEquals(25.4, dry.getDouble("km"), 1);
    Sky s = with(rain, dry); assertEquals(0f, s.rain, 0); assertEquals(1f, s.cloud, 0); assertEquals(0f, with(snow, dry).snow, 0); assertFalse(with("{\"interval\":900,\"weather_code\":95,\"precipitation\":2}", dry).storm);
    JSONObject wet = Weather.nearest(l, 45.2, 10.33, n); assertEquals("LIPO", wet.getString("id")); assertTrue(with(rain, wet).rain > 0); assertEquals(0f, with(clear, wet).rain, 0); // lontana: non basta lei
    s = with(clear, Weather.nearest(l, 45.42, 10.36, n)); assertTrue(s.rain > 0 && s.rain < .4f && s.cloud >= .7f); // vicinissima: basta
    s = with(rain, new JSONObject().put("km", 30).put("wx", "SN")); assertTrue(s.snow > .5f && s.rain == 0); assertTrue(with(rain, null).rain > 0);
    assertNull(Weather.nearest(l, 44.9, 10.6, n + 7200000)); assertNull(Weather.nearest(l, 41.9, 12.5, n)); assertNull(Weather.nearest(new JSONArray().put(metar("X", 45, 10.2, null, t, "X 301320Z AUTO 9999 // OVC020")), 44.9, 10.6, n)); // vecchie, lontane, senza sensore
    assertEquals("https://aviationweather.gov/api/data/metar?bbox=44.3,9.8,45.5,11.4&format=json", Weather.stationUrl(new Weather.Place("x", 44.9, 10.6)));
  }
  private static final String GH = "https://github.com/gipasipoca-source/skyly/releases/";
  @Test public void regoleAggiornamenti() {
    assertTrue(UpdateRules.isNewer("v1.5.10", "1.5.9")); assertFalse(UpdateRules.isNewer("v1.5", "1.5.0")); assertFalse(UpdateRules.isNewer("prova", "1.5.0"));
    assertTrue(UpdateRules.isApkDownload(GH + "download/v1.4.4/Skyly-1.4.4.apk"));
    for (String u : new String[]{"http://github.com/gipasipoca-source/skyly/releases/download/v1/a.apk", "https://github.com/altri/skyly/releases/download/v1/a.apk", "https://github.com.example.org/gipasipoca-source/skyly/releases/download/v1/a.apk", GH + "download/../../../../altri/x/a.apk", GH + "download/v1/a.zip", "https://github.com/gipasipoca-source/skyly-falso/releases/download/v1/a.apk"}) assertFalse(u, UpdateRules.isApkDownload(u));
    assertTrue(UpdateRules.isDownloadRedirect("https://release-assets.githubusercontent.com/x")); assertFalse(UpdateRules.isDownloadRedirect("https://githubusercontent.com.example.org/x"));
    long h = Updates.HOUR, n = 1000 * h; assertTrue(Updates.due(n, 0, false, false)); assertFalse(Updates.due(n, n - h + 1, false, false)); assertTrue(Updates.due(n, n - h, false, false)); assertTrue(Updates.due(n, n - 56 * 60000, false, true)); assertTrue(Updates.due(n, n - Updates.RETRY, true, false)); assertTrue(Updates.due(n, n + 5, false, false));
    assertTrue(Updates.noticeDue("1.6.0", "", 0, n)); assertFalse(Updates.noticeDue("1.6.0", "1.6.0", n - 23 * h, n)); assertTrue(Updates.noticeDue("1.6.0", "1.6.0", n - 24 * h, n)); assertTrue(Updates.noticeDue("1.6.1", "1.6.0", n, n));
    assertTrue(Updates.notifyDue("1.6.0", "1.5.0", "", 0, "", n)); assertFalse(Updates.notifyDue("1.6.0", "1.5.0", "", 0, "1.6.0", n)); assertFalse(Updates.notifyDue("1.6.0", "1.6.0", "", 0, "", n)); assertFalse(Updates.notifyDue("1.6.0", "1.5.0", "1.6.0", n - h, "", n));
  }
  /** Scaricamento vero da un server locale: file intero, tagliato, mancante, indirizzo non ammesso. */
  @Test public void scaricamento() throws Exception {
    byte[] data = new byte[300000]; new java.util.Random(1).nextBytes(data); com.sun.net.httpserver.HttpServer srv = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/a", x -> { x.getResponseHeaders().add("Location", "/b"); x.sendResponseHeaders(302, -1); x.close(); }); srv.createContext("/b", x -> { x.sendResponseHeaders(200, data.length); x.getResponseBody().write(data); x.close(); });
    srv.createContext("/no", x -> { x.sendResponseHeaders(404, -1); x.close(); }); srv.start(); String u = "http://127.0.0.1:" + srv.getAddress().getPort(); File f = File.createTempFile("skyly", ".apk"); int[] steps = {0};
    try {
      assertEquals(data.length, new ApkDownloader().download(u + "/a", f, data.length, Long.MAX_VALUE, 5000, "x", (s, first) -> true, (d, t) -> steps[0]++)); assertArrayEquals(data, java.nio.file.Files.readAllBytes(f.toPath())); assertTrue(steps[0] > 3);
      Object[][] bad = {{"/b", 5L, Long.MAX_VALUE, "corrupt"}, {"/no", 0L, Long.MAX_VALUE, "missing"}, {"/b", 0L, 1000L, "space"}};
      for (Object[] b : bad) try { new ApkDownloader().download(u + b[0], f, (Long) b[1], (Long) b[2], 5000, "x", (s, first) -> true, null); fail(); } catch (ApkDownloader.Failure e) { assertEquals(b[3], e.kind); }
      try { new ApkDownloader().download(u + "/a", f, 0, Long.MAX_VALUE, 5000, "x", (s, first) -> first, null); fail(); } catch (ApkDownloader.Failure e) { assertEquals("other", e.kind); }
    } finally { srv.stop(0); f.delete(); }
  }
  private static void draw(View v, int w, int h, String name) throws Exception {
    v.measure(View.MeasureSpec.makeMeasureSpec(w, 1 << 30), View.MeasureSpec.makeMeasureSpec(h, h == 0 ? 0 : 1 << 30)); v.layout(0, 0, w, v.getMeasuredHeight()); Bitmap b = Bitmap.createBitmap(w, v.getMeasuredHeight(), Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
    new File("shots").mkdirs(); try (OutputStream f = new FileOutputStream("shots/" + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 90, f); }
  }
  /** Nuova versione trovata: finestra da sola una volta, poi promemoria; notifica una volta sola e soltanto ad app chiusa. */
  @Test public void nuovaVersione() throws Exception {
    android.content.Context c = RuntimeEnvironment.getApplication(); long now = System.currentTimeMillis(); String v = "99.0.0"; Updates.newsShown(c);
    Updates.finish(c, new ReleaseInfo(v, GH + "download/v99.0.0/Skyly-99.0.0.apk", GH + "tag/v99.0.0", "", "## Novità\n- **Prima** cosa\n- Seconda cosa", 1000), false, now, null); assertTrue(Updates.available(c)); assertTrue(Updates.noticeDue(c, now)); assertFalse(Updates.reminder(c));
    android.app.NotificationManager nm = c.getSystemService(android.app.NotificationManager.class);
    assertTrue(UpdateNotifier.maybe(c)); assertFalse(UpdateNotifier.maybe(c)); assertEquals(1, org.robolectric.Shadows.shadowOf(nm).size());
    android.os.Bundle b = new android.os.Bundle(); b.putInt("tab", 2); org.robolectric.android.controller.ActivityController<MainActivity> k = Robolectric.buildActivity(MainActivity.class).setup(b); Activity act = k.get();
    assertEquals(0, org.robolectric.Shadows.shadowOf(nm).size()); assertNotNull(c.getSystemService(android.app.job.JobScheduler.class).getPendingJob(UpdateNotifier.ID));
    android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); assertNotNull(d); assertTrue(d.isShowing()); draw(d.findViewById(android.R.id.content), 640, 0, "agg_finestra"); draw(act.getWindow().getDecorView(), 720, 5200, "agg_scheda");
    tap(d.findViewById(android.R.id.content), "Più tardi"); assertFalse(d.isShowing()); assertTrue(Updates.reminder(c)); assertFalse(Updates.noticeDue(c, System.currentTimeMillis())); draw(act.getWindow().getDecorView(), 720, 1560, "agg_promemoria");
    k.pause().stop(); k.destroy(); Updates.setAuto(c, false); UpdateNotifier.sync(c); assertNull(c.getSystemService(android.app.job.JobScheduler.class).getPendingJob(UpdateNotifier.ID));
  }
  private static void tap(View in, String text) { java.util.ArrayList<View> f = new java.util.ArrayList<>(); in.findViewsWithText(f, text, View.FIND_VIEWS_WITH_TEXT); f.removeIf(q -> !q.isClickable()); assertEquals(1, f.size()); f.get(0).performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); }
  /** La scelta 30/60/120 in Dettagli si salva; un valore strano vale 30. */
  @Test public void fotogrammi() {
    android.content.Context c = RuntimeEnvironment.getApplication(); assertEquals(30, World.fps(c)); android.os.Bundle b = new android.os.Bundle(); b.putInt("tab", 2); Activity act = Robolectric.buildActivity(MainActivity.class).setup(b).get();
    tap(act.getWindow().getDecorView(), "60"); assertEquals(60, World.fps(c)); tap(act.getWindow().getDecorView(), "120"); assertEquals(120, World.fps(c)); assertEquals(120, act.getWindow().getAttributes().preferredRefreshRate, 0); World.setFps(c, 144); assertEquals(30, World.fps(c));
    assertFalse(World.keepFps(c)); tap(act.getWindow().getDecorView(), "Ignora il risparmio energetico"); assertTrue(World.keepFps(c));
    assertEquals(10, World.target(60, true, false)); assertEquals(60, World.target(60, true, true)); assertEquals(30, World.target(30, true, true)); assertEquals(60, World.target(60, false, false)); assertEquals(120, World.target(120, false, false)); assertEquals(10, World.target(120, true, false)); act.finish();
  }
  /** Ad Android si dichiarano colori scuri della stessa tinta, così l'orologio della schermata di blocco è chiaro. */
  @Test public void orologio() {
    for (int kd = 0; kd < Land.NAMES.length; kd++) for (int day : new int[]{20, 110, 200, 300}) { int[] p = World.palette(kd, day), c = World.colors(kd, day); String q = Land.NAMES[kd] + day;
      assertEquals(q, android.app.WallpaperColors.HINT_SUPPORTS_DARK_THEME, World.wallpaperColors(kd, day).getColorHints());
      for (int i = 0; i < 3; i++) { float[] x = new float[3], y = new float[3]; Color.colorToHSV(p[i], x); Color.colorToHSV(c[i], y); assertTrue(q, Math.abs(x[0] - y[0]) < 6); assertTrue(q, Color.luminance(c[i]) < .08); }
      int d = c[0]; assertTrue(q + " tinta persa", Math.max(Color.red(d), Math.max(Color.green(d), Color.blue(d))) - Math.min(Color.red(d), Math.min(Color.green(d), Color.blue(d))) >= 24); }
    assertEquals(0, Scene.veilAlpha(0xff101c45), 0); assertTrue(Scene.veilAlpha(0xff86bdea) > .2f);
    assertEquals("Imposta come sfondo", MainActivity.applyText(false, false)); assertEquals("Attivo nella schermata di blocco", MainActivity.applyText(false, true)); assertEquals("Sfondo attivo", MainActivity.applyText(true, true));
    String bad = ""; // velo solo a schermo bloccato, e contrasto del bianco sul cielo dove sta l'orologio
    for (int code : new int[]{0, 2, 3, 45, 61, 71}) for (int el : new int[]{-30, 0, 20, 50}) { Bitmap[] b = new Bitmap[2];
      for (int m = 0; m < 2; m++) { Scene s = new Scene(true); s.kind = Land.LAGO; s.day = 365; Astro a = new Astro(); a.sunElev = el; a.sunX = .5; a.moonElev = -20; s.astro = a; s.sky = Sky.fromCode(code); s.resize(360, 740); s.calmSky(m == 1); b[m] = Bitmap.createBitmap(360, 740, Bitmap.Config.ARGB_8888); s.draw(new Canvas(b[m]), .03f); s.draw(new Canvas(b[m]), .03f); s.close(); }
      double[] l = new double[2]; for (int m = 0; m < 2; m++) { int n = 0; for (int y = 40; y < 190; y += 3) for (int x = 10; x < 350; x += 5) { l[m] += Color.luminance(b[m].getPixel(x, y)); n++; } l[m] /= n; }
      double c0 = .82 / (l[0] + .05), c1 = .82 / (l[1] + .05); /* orologio #c1e8ff */ System.out.printf("VELO codice %d sole %d: contrasto %.1f -> %.1f%n", code, el, c0, c1); if (c1 < 3) bad += code + "/" + el + " "; }
    assertEquals("", bad);
  }
  /** Prima di Android 14 il pulsante si fida anche dello sfondo in funzione: su Xiaomi il telefono non lo dice. */
  @Test public void sfondoInFunzione() throws Exception {
    org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.VERSION.class, "SDK_INT", 33);
    try { sfondoInFunzione33(); } finally { org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.VERSION.class, "SDK_INT", 34); }
  }
  private void sfondoInFunzione33() throws Exception {
    java.lang.reflect.Method n = StagioniService.class.getDeclaredMethod("count", int.class); n.setAccessible(true); assertEquals(0, StagioniService.active());
    android.os.Bundle b = new android.os.Bundle(); b.putInt("tab", 0); Activity act = Robolectric.buildActivity(MainActivity.class).setup(b).get(); ArrayList<View> f = new ArrayList<>();
    act.getWindow().getDecorView().findViewsWithText(f, "Imposta come sfondo", View.FIND_VIEWS_WITH_TEXT); assertEquals(1, f.size()); f.get(0).performClick();
    assertEquals(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER, org.robolectric.Shadows.shadowOf(act).peekNextStartedActivityForResult().intent.getAction());
    n.invoke(null, 1); assertEquals(1, StagioniService.active());
    java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("onActivityResult", int.class, int.class, android.content.Intent.class); m.setAccessible(true); m.invoke(act, 71, -1, null);
    org.robolectric.shadows.ShadowLooper.idleMainLooper(5, java.util.concurrent.TimeUnit.SECONDS); assertEquals("Sfondo attivo", ((android.widget.TextView) f.get(0)).getText().toString());
    n.invoke(null, -1); assertEquals(0, StagioniService.active()); act.finish();
  }
  @Test public void riquadriVisibili() throws Exception { // ogni sfondo ha un riquadro intero, anche quando sono dispari
    Activity act = Robolectric.buildActivity(MainActivity.class).setup(new android.os.Bundle()).get(); View v = act.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(720, 1<<30), View.MeasureSpec.makeMeasureSpec(1560, 1<<30)); v.layout(0, 0, 720, 1560);
    java.lang.reflect.Field f = MainActivity.class.getDeclaredField("pick"); f.setAccessible(true); View[] k = (View[]) f.get(act); assertEquals(Land.NAMES.length, k.length); for (int i = 0; i < k.length; i++) { assertTrue(Land.NAMES[i] + " " + k[i].getHeight(), k[i].getHeight() > 100); assertEquals(k[0].getWidth(), k[i].getWidth(), 1); } act.finish();
  }
  /** Il pescatore a volte c'è e a volte no: cambia solo allo scoccare dell'ora, e non insieme in tutti gli sfondi. */
  @Test public void pescatoreAVolte() {
    long h = 3600000L, t0 = 1798761600000L / h * h; int same = 0; for (int kd : new int[]{Land.LAGO, Land.CASCATA}) { int n = 0, run = 0, max = 0; Boolean last = null; for (int i = 0; i < 24 * 60; i++) { boolean b = Scene.around(kd, t0 + i * h); assertEquals(b, Scene.around(kd, t0 + i * h + h - 1)); if (b) n++; run = last != null && last == b ? run + 1 : 1; last = b; max = Math.max(max, run); if (kd == Land.LAGO && b == Scene.around(Land.CASCATA, t0 + i * h)) same++; } assertTrue("presenze " + n, n > 24 * 60 * .45 && n < 24 * 60 * .65); assertTrue("di fila " + max, max < 24); } assertTrue("" + same, same < 24 * 60 * .65);
    for (int kd : new int[]{Land.LAGO, Land.CASCATA}) { long in = t0, out = t0; while (!Scene.around(kd, in)) in += h; while (Scene.around(kd, out)) out += h; Bitmap[] b = new Bitmap[3]; for (int m = 0; m < 3; m++) { Scene s = new Scene(true); s.kind = kd; s.day = 195; s.clock = m == 1 ? out : in; Astro a = new Astro(); a.sunElev = 40; a.sunX = .5; a.moonElev = -20; s.astro = a; s.sky = Sky.fromCode(1); s.resize(360, 740); b[m] = Bitmap.createBitmap(360, 740, Bitmap.Config.ARGB_8888); s.draw(new Canvas(b[m]), .03f); s.close(); } assertTrue(b[0].sameAs(b[2])); assertFalse(Land.NAMES[kd], b[0].sameAs(b[1])); }
  }
  static String CASES = System.getProperty("ui", "");
  @Test public void schermate() throws Exception {
    android.content.Context c = RuntimeEnvironment.getApplication();
    TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome")); Weather.setPlace(c, new Weather.Place("Roma, Lazio, Italia", 41.89, 12.51));
    Weather.prefs(c).edit().putString("wx", "{\"skyly144\":1,\"current\":{\"time\":" + System.currentTimeMillis() / 1000 + ",\"interval\":900,\"weather_code\":2,\"precipitation\":0,\"cloud_cover\":40,\"temperature_2m\":9.4,\"wind_speed_10m\":8,\"snow_depth\":0},\"hourly\":{\"time\":[]}}").putLong("wxAt", System.currentTimeMillis()).commit();
    for (String q : CASES.split(",")) { if (q.isEmpty()) continue; String[] a = q.split(":"); RuntimeEnvironment.setQualifiers(a[0].endsWith("N") ? "+night" : "+notnight"); int tab = Integer.parseInt(a[1]);
      Weather.prefs(c).edit().putString("theme", a[0].replace("N", "")).putInt("scene", Integer.parseInt(a[2])).commit(); android.os.Bundle b0 = new android.os.Bundle(); b0.putInt("tab", tab);
      Activity act = Robolectric.buildActivity(MainActivity.class).setup(b0).get(); View v = act.getWindow().getDecorView(); int h = a.length > 3 ? Integer.parseInt(a[3]) : 1560;
      Bitmap b = Bitmap.createBitmap(720, h, Bitmap.Config.ARGB_8888); v.measure(View.MeasureSpec.makeMeasureSpec(720, 1<<30), View.MeasureSpec.makeMeasureSpec(h, 1<<30)); v.layout(0,0,720,h);
      v.draw(new Canvas(b)); if (tab < 2) Thread.sleep(3500); v.draw(new Canvas(b)); v.draw(new Canvas(b));
      try (OutputStream f = new FileOutputStream("shots/ui_" + a[0] + tab + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 90, f); } act.finish(); }
  }
  /** I due pulsanti di sostegno aprono proprio gli indirizzi di Voltly. */
  @Test public void sostegno() {
    android.os.Bundle b = new android.os.Bundle(); b.putInt("tab", 2); Activity act = Robolectric.buildActivity(MainActivity.class).setup(b).get();
    String[][] want = {{"PayPal", "https://www.paypal.me/SimonePola92"}, {"Ko-fi", "https://ko-fi.com/simonepola"}};
    for (String[] w : want) { java.util.ArrayList<View> f = new java.util.ArrayList<>(); act.getWindow().getDecorView().findViewsWithText(f, w[0], View.FIND_VIEWS_WITH_TEXT); assertEquals(1, f.size()); f.get(0).performClick();
      android.content.Intent i = org.robolectric.Shadows.shadowOf(act).getNextStartedActivity(); assertEquals(android.content.Intent.ACTION_VIEW, i.getAction()); assertEquals(w[1], i.getDataString()); }
    act.finish();
  }
  /** Lo spazio usa il sole vero: dal luogo scelto, giorno e notte devono combaciare con l'altezza del sole. */
  @Test public void spazio() {
    Space.res = RuntimeEnvironment.getApplication().getResources();
    for (double[] p : new double[][]{{42, 12.5}, {-34, 151}, {64, -22}, {1, 103}}) for (int d = 0; d < 365; d += 47) for (int o = 0; o < 24; o += 5) {
      Astro a = Astro.at(1767225600000L + (d * 24L + o) * 3600000L, p[0], p[1]); Space.View v = new Space.View(); v.lat = p[0]; v.lon = p[1]; v.subLat = a.subLat; v.subLon = a.subLon;
      double[] u = v.sun(); double e = Math.toRadians(p[0] - v.centerLat()), elev = Math.toDegrees(Math.asin(u[1] * Math.sin(e) + u[2] * Math.cos(e))); assertEquals(a.sunElev, elev, 1.5); }
    Space.View v = new Space.View(); v.day = 200; v.subLat = 20; v.subLon = v.lon; Space g = new Space(v, 360, 728); int x = (int) (g.locX / g.q), y = (int) ((g.locY - g.top) / g.q);
    long sereno = alfa(g.clouds, x, y); v.sky.cloud = 1; v.sky.rain = 1; long coperto = alfa(new Space(v, 360, 728).clouds, x, y); assertTrue(sereno + " " + coperto, coperto > sereno + 60);
    v.sky = new Sky(); v.subLon = v.lon + 180; long buio = luce(new Space(v, 360, 728).earth, x, y), chiaro = luce(g.earth, x, y); assertTrue(buio + " " + chiaro, chiaro > 2 * buio);
  }
  private static long luce(Bitmap b, int x, int y) { long s = 0; for (int i = -20; i <= 20; i++) for (int j = -20; j <= 20; j++) { int c = b.getPixel(x + i, y + j); s += Color.blue(c) + Color.green(c); } return s / 1681; }
  private static long alfa(Bitmap b, int x, int y) { long s = 0; for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++) s += Color.alpha(b.getPixel(x + i, y + j)); return s / 169; }
    /** Il drago non lascia scie: disegnato dopo altre pose e misure è uguale a uno appena creato, e si vede. */
    @Test public void dragoSenzaScie() {
        Drake a = new Drake(); for (int i = 0; i < 9; i++) a.draw(60 + 5 * i, (float) Math.cos(i), (float) Math.sin(i), (float) Math.sin(i), i % 2, i, -1, 0, 0, 1);
        a.draw(80, .6f, .8f, .3f, 0, 4, -1, 0, 0, 1); Drake b = new Drake(); b.draw(80, .6f, .8f, .3f, 0, 4, -1, 0, 0, 1); int seen = 0; float[] hsv = new float[3];
        for (int y = 0; y < a.bmp.getHeight(); y += 2) for (int x = 0; x < a.bmp.getWidth(); x += 2) { int p = a.bmp.getPixel(x, y), q = x < b.bmp.getWidth() && y < b.bmp.getHeight() ? b.bmp.getPixel(x, y) : 0; Assert.assertEquals(x + "," + y, q, p); if (Color.alpha(p) > 200) { Color.colorToHSV(p, hsv); if (hsv[0] > 250 && hsv[0] < 300) seen++; } }
        Assert.assertTrue("viola " + seen, seen > 300);
    }
  /** Un giro intero del drago (volo, gemme, sfera e ladro) si disegna senza errori, e senza sfera quando non esce. */
  @Test public void giroDelDrago() {
    Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); for (int r = 0; r < 2; r++) { Scene.rare = r; Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); for (int i = 0; i < 600; i++) s.draw(c, .2f); s.close(); } Scene.rare = .15;
  }
  /** A ogni atterraggio lo scrigno riceve due gemme, e il conto resta salvato. Col temporale il drago non c'è e non cresce. */
  @Test public void scrigno() {
    android.content.Context x = RuntimeEnvironment.getApplication(); Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); new World().apply(x, new Scene(true)); int was = Scene.hoard;
    for (int r = 0; r < 2; r++) { Scene.rare = r; Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); for (int i = 0; i < 445; i++) s.draw(c, .2f); assertEquals(was + 2 + 2 * r, Scene.hoard); s.close(); } Scene.rare = .15; new World().apply(x, new Scene(true)); assertEquals(was + 4, Weather.prefs(x).getInt("hoard", 0));
  }
  /** Il drago si sposta sempre senza salti: volo, atterraggio, corsa, inseguimento e decollo. */
  @Test public void dragoSenzaSalti() {
    Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
    for (int r = 0; r < 3; r++) { Scene.rare = r == 1 ? 1 : 0; Scene.herd = r == 2 ? 1 : 0; Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); s.astro.sunElev = 40; float x = 0, y = 0, worst = 0; int at = 0; for (int i = 0; i < 1000; i++) { s.draw(c, .1f); float d = (float) Math.hypot(s.dgX - x, s.dgY - y); if (i > 2 && d > worst) { worst = d; at = i; } x = s.dgX; y = s.dgY; } s.close(); System.out.println("passo massimo " + worst / 180 + " a " + at * .1f); assertTrue("salto di " + worst + " a " + at * .1f, worst < 180 * .065f); } Scene.rare = .15; Scene.herd = .5;
  }
  /** Le pecore saltellano senza uscire dal prato, scappano dal drago e di notte stanno quasi ferme. */
  @Test public void pecore() {
    Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); int[] n = new int[2];
    for (int night = 0; night < 2; night++) { Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); s.astro.sunElev = night == 0 ? 40 : -30; float[] x = new float[3]; for (int i = 0; i < 480; i++) { s.draw(c, .1f); for (int k = 0; k < 3; k++) { Scene.Sheep q = s.sheep[k]; assertTrue("fuori dal prato " + q.x, q.x >= -.17f && q.x <= .25f); assertTrue("salto " + q.z, q.z >= 0 && q.z < .04f); if (i > 0) assertTrue("scatto", Math.abs(q.x - x[k]) < .02f); x[k] = q.x; } } for (Scene.Sheep q : s.sheep) n[night] += q.jumps; s.close(); }
    System.out.println("salti di giorno " + n[0] + ", di notte " + n[1]); assertTrue(n[0] > 30); assertTrue(n[1] * 2 < n[0]);
    Scene s = new Scene(true); Scene.Sheep q = s.sheep[0]; float from = q.x; for (int i = 0; i < 40; i++) q.step(.05f, from - .05f, false); assertTrue("non scappa", q.x > from + .05f); s.close();
    Drake d = new Drake(); for (int i = 0; i < 300; i++) d.sheep(75, .9f, -.3f, i % 3, 0, .5f, 0, false, i * .1, -1, -1, 0); long t0 = System.nanoTime(); for (int i = 0; i < 300; i++) d.sheep(75, .9f, -.3f, i % 3, 0, .5f, 0, false, i * .1, -1, -1, 0); System.out.println("una pecora " + (System.nanoTime() - t0) / 300000 + " us");
  }
  /** Tempo reale: un dato nuovo a ogni quarto d'ora, la stazione ogni 5 minuti, e la pioggia che comincia o finisce fra una stima e l'altra. */
  @Test public void tempoReale() throws Exception {
    android.content.Context c = RuntimeEnvironment.getApplication(); long q = 1798639200000L, M = 60000L; assertEquals(0, q % (15 * M));
    assertFalse(Weather.newQuarter(q + M, q + 14 * M)); assertFalse(Weather.newQuarter(q + M, q + 15 * M + 20000)); assertTrue(Weather.newQuarter(q + M, q + 15 * M + 31000)); assertTrue(Weather.newQuarter(q + 14 * M, q + 16 * M)); assertTrue(Weather.newQuarter(q, q - M));
    String cur = "{\"interval\":900,\"weather_code\":61,\"precipitation\":0.2,\"visibility\":9000,\"cloud_cover\":100}"; JSONObject all = new JSONObject("{\"skyly144\":1,\"hourly\":{},\"current\":" + cur + ",\"est\":" + cur + "}");
    Weather.prefs(c).edit().clear().putInt("every", Weather.LIVE).putString("wx", all.toString()).putLong("wxAt", q + M).commit(); assertEquals(Weather.LIVE, Weather.minutes(c));
    assertFalse(Weather.due(c, q + 10 * M)); assertTrue(Weather.due(c, q + 16 * M)); assertFalse(Weather.lookDue(c, q + 5 * M)); assertTrue(Weather.lookDue(c, q + 6 * M)); assertTrue(Weather.fresh(19 * M, Weather.LIVE)); assertFalse(Weather.fresh(20 * M, Weather.LIVE));
    Weather.prefs(c).edit().putLong("stAt", q + 6 * M).commit(); assertFalse(Weather.lookDue(c, q + 10 * M)); assertFalse(Weather.due(c, q + 10 * M)); assertEquals(q + 6 * M, Weather.checkedAt(c)); Weather.setMinutes(c, 15); assertFalse(Weather.lookDue(c, q + 14 * M));
    JSONObject dry = new JSONObject().put("km", 20).put("wx", ""), wet = new JSONObject().put("km", 20).put("wx", "-RA"); assertEquals(0f, Sky.fromJson(Weather.again(all, dry).getJSONObject("current")).rain, 0);
    JSONObject back = new JSONObject(all.toString()); assertTrue(Sky.fromJson(Weather.again(back, wet).getJSONObject("current")).rain > 0); assertEquals(.2, back.getJSONObject("est").getDouble("precipitation"), 1e-9); assertTrue(Sky.fromJson(Weather.again(back, null).getJSONObject("current")).rain > 0); // dopo "asciutto" la pioggia può tornare
    Weather.prefs(c).edit().clear().commit();
  }
  /** Giro vero con la rete: in tempo reale, a stima già presa, si chiede solo la stazione. */
  @Test public void soloStazione() throws Exception {
    android.content.Context c = RuntimeEnvironment.getApplication(); long now = System.currentTimeMillis(); String cur = "{\"interval\":900,\"weather_code\":0,\"precipitation\":0,\"cloud_cover\":0}"; Weather.setPlace(c, new Weather.Place("Milano", 45.46, 9.19)); long at = now - 20000;
    Weather.prefs(c).edit().putInt("every", Weather.LIVE).putString("wx", "{\"skyly144\":1,\"hourly\":{},\"current\":" + cur + ",\"est\":" + cur + "}").putLong("wxAt", at - 6 * 60000).commit(); Assume.assumeFalse("appena cambiato quarto d'ora", Weather.due(c, now));
    java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1); Weather.refreshIfNeeded(c, l::countDown); assertTrue(l.await(30, java.util.concurrent.TimeUnit.SECONDS)); String j = Weather.prefs(c).getString("wx", ""); System.out.println("STAZIONE " + j); Assume.assumeTrue("rete", Weather.prefs(c).getLong("stAt", 0) > 0); assertTrue(j.contains("station")); assertEquals(at - 6 * 60000, Weather.updatedAt(c)); assertFalse(Weather.lookDue(c, System.currentTimeMillis())); Weather.prefs(c).edit().clear().commit();
  }
  /** La libellula resta sempre al fianco del drago: in volo, in corsa e durante la sfida. */
  @Test public void libellula() {
    Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Scene.herd = 1; Scene.rare = 0; Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); s.astro.sunElev = 40; float worst = 0; for (int i = 0; i < 900; i++) { s.draw(c, .1f); if (i > 3) worst = Math.max(worst, (float) Math.hypot(s.bugX - s.dgX, s.bugY - s.dgY)); } s.close(); Scene.herd = .5; Scene.rare = .15; System.out.println("libellula lontana al massimo " + worst / 180); assertTrue("" + worst, worst < 180 * .17f);
  }
  /** La sfida: il drago scende entro pochi secondi, e gli stendardi cambiano solo alla fine, col volto di chi vince. */
  @Test public void sfida() {
    Bitmap b = Bitmap.createBitmap(180, 390, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); int had = Scene.hoard;
    for (int win = 0; win < 2; win++) { Scene s = new Scene(true); s.kind = Land.DRAGHI; s.resize(180, 390); s.flagDrake = win == 0; for (int i = 0; i < 120; i++) s.draw(c, .1f); s.duelWin = win == 1; s.duelDay = 50 + win; Scene.fought = -1; s.wanted = true; int start = -1, told = -1; float x = s.dgX, y = s.dgY;
      for (int i = 0; i < 700 && told < 0; i++) { s.draw(c, .1f); assertTrue("salto a " + i, Math.hypot(s.dgX - x, s.dgY - y) < 180 * .065f); x = s.dgX; y = s.dgY; if (s.duel && start < 0) start = i; if (Scene.fought < 0) assertEquals(win == 0 ? 1f : 0f, s.flag, .0001f); else if (Math.abs(s.flag - win) < .001f) told = i; }
      assertTrue("parte " + start, start >= 0 && start < 220); assertTrue("finisce " + told, told > start + 300 && told < start + 420); assertEquals(50 + win, Scene.fought); s.close(); }
    assertEquals(had, Scene.hoard); Scene.fought = -1;
  }
  /** Le 14:00 del telefono: una sfida al giorno, a caso, e 24 ore di stendardo; chi riaccende dopo le 15 trova il risultato. */
  @Test public void alleDue() {
    android.content.Context c = RuntimeEnvironment.getApplication(); TimeZone z = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome")); Scene.fought = -1; Scene s = new Scene(true); long h = World.HOUR, two = 1798808400000L; // 1 gennaio 2027, 14:00 a Roma
    Weather.prefs(c).edit().clear().putLong("duelSalt", 7).putLong("duelSince", World.duelDay(two) - 1).commit(); World.duel(c, s, two - 60000); assertFalse(s.wanted); assertFalse(s.flagDrake); World.duel(c, s, two); assertTrue(s.wanted); assertFalse(s.flagDrake); long d = s.duelDay; boolean w = s.duelWin; assertEquals(World.drakeWins(d, 7), w);
    World.duel(c, s, two + h - 1); assertTrue(s.wanted); World.duel(c, s, two + h); assertFalse(s.wanted); assertEquals(w, s.flagDrake); // dopo le 15 solo il risultato
    Scene.fought = d; World.duel(c, s, two + 60000); assertFalse(s.wanted); assertEquals(w, s.flagDrake); World.duel(c, s, two + 24 * h - 1); assertEquals(w, s.flagDrake); assertFalse(s.wanted); World.duel(c, s, two + 24 * h); assertTrue(s.wanted); assertEquals(w, s.flagDrake); assertEquals(d + 1, s.duelDay);
    int n = 0; for (int i = 0; i < 2000; i++) if (World.drakeWins(d + i, 123456789L)) n++; System.out.println("vittorie del drago " + n + " su 2000"); assertTrue(n > 900 && n < 1100);
    Weather.prefs(c).edit().clear().commit(); Scene.fought = -1; World.duel(c, s, two + 6 * h); assertFalse(s.flagDrake); assertFalse(s.wanted); Weather.prefs(c).edit().clear().commit(); TimeZone.setDefault(z); s.close();
  }
  /** La gemma del portale: di notte si accende ogni tanto, piano e a intervalli diversi; di giorno molto meno. */
  @Test public void gemmaDelPortale() {
    for (int n = 0; n < 2; n++) { boolean night = n == 0; float was = 0; double lit = 0, from = -1, peak = -1; int times = 0; java.util.TreeSet<Long> gaps = new java.util.TreeSet<>(); for (int i = 0; i < 72000; i++) { double t = i * .05; float v = Scene.shine(t, night); assertTrue(v >= 0 && v <= 1); assertTrue("scatto a " + t, Math.abs(v - was) < (night ? .07f : .2f)); if (v > 0) lit += .05; if (v > .97f) { if (peak < 0 && t > 20) peak = t; } if (v > 0 && was == 0) { times++; if (from >= 0) gaps.add(Math.round(t - from)); from = t; } was = v; }
      System.out.println((night ? "notte" : "giorno") + ": " + times + " volte in un'ora, accesa " + Math.round(lit) + " s, intervalli " + gaps + ", al massimo a " + peak); assertTrue(night ? times > 110 && times < 200 : times > 60 && times < 120); assertTrue(gaps.size() > 8); assertTrue(night ? lit < 1600 : lit < 130); }
  }
  /** L'Always on di Skyly: spento di base, mai a telefono non ancora bloccato, si ferma con poca batteria. */
  @Test public void alwaysOn() {
    android.content.Context c = RuntimeEnvironment.getApplication(); assertEquals(Aod.OFF, Aod.mode(c)); Aod.setMode(c, Aod.ALWAYS); assertEquals(Aod.ALWAYS, Aod.mode(c)); Aod.setMode(c, Aod.OFF);
    assertFalse(Aod.may(Aod.OFF, true, 100, false)); assertTrue(Aod.may(Aod.CHARGING, true, 5, true)); assertFalse(Aod.may(Aod.CHARGING, false, 100, false)); assertTrue(Aod.may(Aod.ALWAYS, false, 16, false)); assertFalse(Aod.may(Aod.ALWAYS, false, 15, false)); assertFalse(Aod.may(Aod.ALWAYS, false, 80, true));
    assertFalse(Aod.safe(true, false)); assertTrue(Aod.safe(true, true)); assertTrue(Aod.safe(false, false)); float was = 0; for (float lux : new float[]{0, 1, 10, 100, 1000, 40000}) { float g = Aod.glow(lux); assertTrue(g >= was && g > 0 && g <= .4f); was = g; } assertTrue(Aod.glow(0) < .03f);
  }
  /** Tutti gli sfondi si disegnano nell'Always on, e restano più scuri di metà. */
  @Test public void alwaysOnTutti() throws Exception {
    android.content.Context c = RuntimeEnvironment.getApplication(); Aod a = Robolectric.buildActivity(Aod.class, new android.content.Intent().putExtra("prova", true)).setup().get(); Aod.Board v = a.new Board(a); v.layout(0, 0, 360, 780); Bitmap sheet = Bitmap.createBitmap(360 * 6, 780 * 2, Bitmap.Config.ARGB_8888); Canvas all = new Canvas(sheet);
    for (int k = 0; k < Land.NAMES.length; k++) { Weather.prefs(c).edit().putInt("scene", k).commit(); World w = new World(); w.tryElev = k % 2 == 0 ? 35. : -30.; w.tryDay = 190; w.tryCode = 1; Bitmap b = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888); Canvas q = new Canvas(b); w.apply(c, v.scene); v.paint(q, .03f, 1798808400000L, 80, 1); for (int i = 0; i < 150 && !v.scene.ready(); i++) { Thread.sleep(100); v.paint(q, .2f, 1798808400000L, 80, 1); } assertTrue(v.scene.ready()); v.paint(q, 3, 1798808400000L, 80, 1);
      long sum = 0; int lit = 0; for (int y = 400; y < 780; y += 4) for (int x = 0; x < 360; x += 4) { int g = b.getPixel(x, y) >> 8 & 255; sum += g; if (g > 12) lit++; } assertTrue(Land.NAMES[k] + " troppo chiaro", sum / (95f * 90) < 130); assertTrue(Land.NAMES[k] + " nero", lit > 300); all.drawBitmap(b, k % 6 * 360, k / 6 * 780, null); }
    try (OutputStream f = new FileOutputStream("shots/aod.png")) { sheet.compress(Bitmap.CompressFormat.PNG, 90, f); } a.finish(); Weather.prefs(c).edit().clear().commit();
  }
}
