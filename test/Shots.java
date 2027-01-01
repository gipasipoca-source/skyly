package it.stagioni.wallpaper;
import android.graphics.*;
import org.junit.*; import org.junit.runner.RunWith;
import org.robolectric.*; import org.robolectric.annotation.*;
import java.io.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Shots {
  static Object[][] ALL = { // nome, giorno, sole, luna, fase, codice, neve al suolo, temp, secondi
    {"primavera", 105, 32., -20., .3, 1, 0f, 16f, 8.}, {"estate", 195, 55., -20., .3, 1, 0f, 28f, 8.}, {"autunno", 297, 20., -20., .3, 2, 0f, 12f, 8.}, {"inverno", 15, 18., -20., .3, 2, 0f, 4f, 8.},
    {"neve", 15, 15., -20., .3, 73, .75f, -2f, 8.}, {"pioggia", 300, 20., -20., .3, 63, 0f, 11f, 8.}, {"temporale", 195, 30., -20., .3, 95, 0f, 22f, 5.1}, {"nebbia", 320, 15., -20., .3, 45, 0f, 7f, 8.},
    {"tramonto", 200, 1.5, -20., .3, 2, 0f, 24f, 8.}, {"notteEstate", 185, -30., 35., .42, 0, 0f, 20f, 8.}, {"notteNeve", 10, -30., 40., .5, 71, 1f, -4f, 8.}, {"nottePioggia", 300, -30., 35., .42, 63, 0f, 11f, 8.}, {"notteTemporale", 200, -30., 35., .42, 95, 0f, 20f, 5.1}, {"notteNuvole", 300, -30., 35., .42, 3, 0f, 11f, 8.}, {"notteFalce", 295, -20., 12., .12, 0, 0f, 9f, 8.}};
  @Test public void shots() throws Exception {
    Scene.rare = Integer.getInteger("rare", 0); Scene.herd = Integer.getInteger("herd", 0); Scene.hoard = Integer.getInteger("hoard", 0); int K = Integer.getInteger("kind", 0); String only = System.getProperty("only", ""); int w = Integer.getInteger("w", 720), h = Integer.getInteger("h", 1560);
    for (Object[] o : ALL) { if (!only.isEmpty() && !(","+only+",").contains(","+o[0]+",")) continue;
      long t0 = System.nanoTime(); Scene s = new Scene(true); s.resize(w, h); if (Boolean.getBoolean("duel")) { s.wanted = true; s.duelWin = Boolean.getBoolean("win"); s.flagDrake = Boolean.getBoolean("was"); } s.kind = K; s.clock = 1798761600000L; while (Scene.around(K, s.clock) == Boolean.getBoolean("solo")) s.clock += 3600000L; s.day = Integer.getInteger("day", (Integer) o[1]);
      Astro a = new Astro(); a.sunElev = (Double) o[2]; a.moonElev = (Double) o[3]; a.moonPhase = (Double) o[4]; a.sunX = a.sunElev < 5 ? .2 : .3; a.moonX = .3; s.astro = a; Space.res = RuntimeEnvironment.getApplication().getResources(); Space.View v = new Space.View(); v.day = s.day; v.subLat = 23.44 * Math.sin((s.day - 80) / 365.0 * 6.2832); v.subLon = v.lon + (a.sunElev < -10 ? -150 : a.sunElev < 5 ? -84 : -28);
      Sky k = Sky.fromCode((Integer) o[5]); k.ground = (Float) o[6]; k.temp = (Float) o[7]; s.sky = k; if (Boolean.getBoolean("lock")) s.calmSky(true); v.sky = k; s.space = v;
      Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
      s.t = Double.parseDouble(System.getProperty("t", o[8].toString())); s.windRun = s.t * .4; s.draw(c, .05f); long tm = System.nanoTime(); s.draw(c, .08f);
      for (int i = Integer.getInteger("pre", 0); i > 0; i--) s.draw(c, .2f); int seq = Integer.getInteger("seq", 0), every = Integer.getInteger("every", 2); for (int i = 1; i <= seq * every; i++) { s.draw(c, Float.parseFloat(System.getProperty("dt", ".05"))); if (i % every == 0) try (OutputStream f = new FileOutputStream("shots/" + System.getProperty("tag", "") + "s" + String.format("%02d", i / every) + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 90, f); } } // fotogrammi di fila
      System.out.println(o[0] + " avvio " + (tm - t0) / 1000000 + "ms, fotogramma sw " + (System.nanoTime() - tm) / 1000000 + "ms");
      try (OutputStream f = new FileOutputStream("shots/" + System.getProperty("tag", "") + K + o[0] + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 90, f); } }
  }
}
