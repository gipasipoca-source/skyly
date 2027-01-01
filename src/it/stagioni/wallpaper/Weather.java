package it.stagioni.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Luogo e meteo correnti, salvati nelle preferenze. Stima di Open-Meteo; pioggia e neve vanno confermate dalla stazione aeroportuale più vicina (METAR, aviationweather.gov), come in Fuelly. Nessuna chiave. */
final class Weather {
    static final String PREFS = "stagioni";
    static final long PAUSE = 30 * 60_000L, RETRY = 5 * 60_000L, STALE = 6 * 3600_000L;
    static final class Place { final String name; final double lat, lon; Place(String n, double a, double o) { name = n; lat = a; lon = o; } }

    private static final ExecutorService NET = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "meteo"); t.setDaemon(true); return t; });
    private static volatile long lastTry, lastLook; private static volatile boolean busy;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    /** Ogni quanti minuti chiedere il meteo: lo sceglie l'utente. */
    static final int LIVE = 0; static final int[] STEPS = {LIVE, 15, 30, 60, 180};
    static int minutes(Context c) { int m = prefs(c).getInt("every", 30); for (int s : STEPS) if (s == m) return m; return 30; }
    static void setMinutes(Context c, int m) { prefs(c).edit().putInt("every", m).apply(); }
    private static final String MARK = "skyly144";
    static boolean due(Context c, long now) { String j = prefs(c).getString("wx", null); if (j != null && !j.contains("\"" + MARK + "\"")) return true; /* salvato da una versione vecchia */ if (minutes(c) == LIVE) return newQuarter(updatedAt(c), now); return Math.abs(now - updatedAt(c)) >= minutes(c) * 60_000L; }

    /** Tempo reale: Open-Meteo dà un valore nuovo a ogni quarto d'ora d'orologio, quindi si chiede appena comincia (con mezzo minuto di margine). Le stazioni pubblicano ogni 30 o 60 minuti, a orari diversi: si guardano ogni 5. */
    static final long QUARTER = 15 * 60_000L, LOOK = 5 * 60_000L;
    static boolean newQuarter(long at, long now) { return now < at || (now - 30_000L) / QUARTER > (at - 30_000L) / QUARTER; }
    static boolean lookDue(Context c, long now) { return minutes(c) == LIVE && Math.abs(now - checkedAt(c)) >= LOOK && prefs(c).getString("wx", "").contains("\"est\""); }
    /** L'ultima volta che una fonte ha risposto. */
    static long checkedAt(Context c) { return Math.max(updatedAt(c), prefs(c).getLong("stAt", 0)); }

    static void async(Runnable r) { NET.execute(r); }

    /** Il luogo scelto, o null finché non ce n'è uno. */
    static Place place(Context c) {
        SharedPreferences p = prefs(c);
        return p.contains("lat") ? new Place(p.getString("name", ""), Double.parseDouble(p.getString("lat", "0")), Double.parseDouble(p.getString("lon", "0"))) : null;
    }
    /** Senza luogo: longitudine dal fuso orario, giusto per avere un'alba credibile. */
    static Place placeOrGuess(Context c) {
        Place p = place(c);
        return p != null ? p : new Place("", 42, TimeZone.getDefault().getRawOffset() / 240000.0);
    }
    static void setPlace(Context c, Place p) { // coordinate arrotondate a circa 1 km
        prefs(c).edit().putString("name", p.name).putString("lat", String.format(Locale.ROOT, "%.2f", p.lat)).putString("lon", String.format(Locale.ROOT, "%.2f", p.lon)).remove("wx").remove("wxAt").remove("stAt").apply();
        lastTry = 0; lastLook = 0;
    }
    static long updatedAt(Context c) { return prefs(c).getLong("wxAt", 0); }

    static Sky current(Context c, long now) {
        String j = prefs(c).getString("wx", null);
        if (j == null || now - updatedAt(c) > STALE) return new Sky(); // dati vecchi: meglio un cielo neutro
        try { JSONObject o = pick(new JSONObject(j), now, fresh(now - updatedAt(c), minutes(c))); return o == null ? new Sky() : Sky.fromJson(o); } catch (JSONException e) { return new Sky(); }
    }

    private static final String[] VARS = {"weather_code", "precipitation", "cloud_cover", "temperature_2m", "wind_speed_10m", "snow_depth", "visibility"};
    /** Come in Fuelly, il tempo di adesso vale poco: fino al prossimo aggiornamento (con 5 minuti per scaricarlo) e mai oltre un'ora. */
    static boolean fresh(long age, int minutes) { return age >= 0 && age < (minutes == LIVE ? 20 : Math.min(60, minutes + 5)) * 60_000L; }
    /** Il dato che vale adesso: la misura fresca; poi dalla previsione solo nuvole, nebbia, vento e temperatura. Pioggia e neve previste non si disegnano: spesso non cadono. */
    static JSONObject pick(JSONObject all, long now, boolean fresh) throws JSONException {
        JSONObject cur = all.optJSONObject("current"); if (cur == null) return all;
        if (fresh) return cur;
        JSONObject h = all.getJSONObject("hourly"); JSONArray t = h.getJSONArray("time");
        for (int i = 0; i < t.length(); i++) if (t.getLong(i) >= now / 1000) { // i millimetri di ogni riga sono quelli dell'ora che finisce lì
            JSONObject o = new JSONObject().put("interval", 3600); for (String v : VARS) { JSONArray a = h.optJSONArray(v); if (a != null && !a.isNull(i)) o.put(v, a.get(i)); }
            return o.has("weather_code") ? o.put("precipitation", 0) : null; }
        return null;
    }

    static void refreshIfNeeded(Context ctx, Runnable done) {
        long now = System.currentTimeMillis(); final Context c = ctx.getApplicationContext();
        if (busy) return;
        if (!due(c, now) || now - lastTry < RETRY && lastTry - now < PAUSE) { if (lookDue(c, now) && Math.abs(now - lastLook) >= LOOK) look(c, now, done); return; }
        busy = true; lastTry = now;
        NET.execute(() -> {
            try {
                Place p = place(c);
                if (p == null) { p = fromTimeZone(); if (p == null) return; setPlace(c, p); lastTry = now; }
                JSONObject cur = fetch(p);
                Place still = place(c); // il luogo può essere cambiato nel frattempo
                if (still != null && still.name.equals(p.name)) prefs(c).edit().putString("wx", cur.toString()).putLong("wxAt", System.currentTimeMillis()).remove("stAt").apply();
                else lastTry = 0;
            } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Stagioni", "meteo non disponibile: " + e);
            } finally { busy = false; if (done != null) done.run(); }
        });
    }

    /** Solo la stazione: se ha visto cominciare o finire la pioggia, lo sfondo cambia senza aspettare la prossima stima. */
    private static void look(Context c, long now, Runnable done) {
        busy = true; lastLook = now;
        NET.execute(() -> {
            try {
                Place p = place(c); String j = prefs(c).getString("wx", null); if (p == null || j == null) return;
                String l = get(stationUrl(p)); JSONObject o = again(new JSONObject(j), l.trim().isEmpty() ? null : nearest(new JSONArray(l), p.lat, p.lon, System.currentTimeMillis()));
                if (j.equals(prefs(c).getString("wx", null))) prefs(c).edit().putString("wx", o.toString()).putLong("stAt", System.currentTimeMillis()).apply(); // se intanto è cambiato il luogo, non vale più
            } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Stagioni", "stazione non disponibile: " + e);
            } finally { busy = false; if (done != null) done.run(); }
        });
    }
    /** La stima com'era arrivata ("est"), confrontata con una nuova osservazione. */
    static JSONObject again(JSONObject all, JSONObject seen) throws JSONException { JSONObject cur = new JSONObject(all.getJSONObject("est").toString()); confirm(cur, seen); return all.put("current", cur); }

    /** Un decimo di grado, circa 10 km, come Fuelly: nello stesso posto le due app leggono lo stesso dato. */
    static String forecastUrl(Place p) {
        return String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&timeformat=unixtime&forecast_hours=9&current=%s&hourly=%s", p.lat, p.lon, String.join(",", VARS), String.join(",", VARS));
    }
    static JSONObject fetch(Place p) throws IOException, JSONException { JSONObject o = new JSONObject(get(forecastUrl(p))); Sky.fromJson(o.getJSONObject("current")); o.getJSONObject("hourly"); o.put("est", new JSONObject(o.getJSONObject("current").toString())); confirm(o.getJSONObject("current"), station(p)); return o.put(MARK, 1); } // una risposta incompleta non sostituisce quella buona

    static String stationUrl(Place p) { double a = Math.round(p.lat * 10) / 10.0, o = Math.round(p.lon * 10) / 10.0; return String.format(Locale.ROOT, "https://aviationweather.gov/api/data/metar?bbox=%.1f,%.1f,%.1f,%.1f&format=json", a - .6, o - .8, a + .6, o + .8); }
    /** Cosa osserva la stazione più vicina, o null: allora vale la stima. */
    private static JSONObject station(Place p) {
        try { String l = get(stationUrl(p)); return l.trim().isEmpty() ? null : nearest(new JSONArray(l), p.lat, p.lon, System.currentTimeMillis()); }
        catch (IOException | JSONException e) { android.util.Log.w("Stagioni", "stazione non disponibile: " + e); return null; }
    }
    /** La stazione più vicina, entro 60 km e 90 minuti, che sa dire se piove: {id, km, wx}. */
    static JSONObject nearest(JSONArray list, double lat, double lon, long now) throws JSONException {
        JSONObject best = null;
        for (int i = 0; i < list.length(); i++) {
            JSONObject m = list.optJSONObject(i); if (m == null || !m.has("lat") || !m.has("lon")) continue;
            long age = now - m.optLong("obsTime") * 1000; double km = km(lat, lon, m.getDouble("lat"), m.getDouble("lon"));
            boolean blind = (m.optInt("qcField") & 0x80) != 0 || (" " + m.optString("rawOb") + " ").contains(" // "); // senza sensore: non vuol dire che è asciutto
            if (age < -10 * 60_000L || age > 90 * 60_000L || km > 60 || blind || best != null && best.getDouble("km") <= km) continue;
            best = new JSONObject().put("id", m.optString("icaoId")).put("km", km).put("wx", m.isNull("wxString") ? "" : m.optString("wxString"));
        }
        return best;
    }
    private static double km(double a, double o, double b, double p) {
        double x = Math.sin(Math.toRadians(b - a) / 2), y = Math.sin(Math.toRadians(p - o) / 2); return 12742 * Math.asin(Math.sqrt(x * x + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(b)) * y * y));
    }
    /** Cosa cade secondo un METAR ("-RA BR", "TSRA", "SHSN"), come codice WMO; 0 se non cade niente. "VC" è nei dintorni, "RE" è già finito. */
    static int falling(String wx) {
        int code = 0;
        for (String w : wx.trim().toUpperCase(Locale.ROOT).split("\\s+")) {
            if (w.startsWith("VC") || w.startsWith("RE") || !w.matches(".*(DZ|RA|SN|SG|PL|GR|GS|UP).*")) continue;
            int k = w.startsWith("-") ? 0 : w.startsWith("+") ? 4 : 2;
            if (w.contains("TS")) return 95;
            if (w.contains("SN") || w.contains("SG")) code = 71 + k; else if (code == 0) code = 61 + k;
        }
        return code;
    }
    private static int family(int code) { return code >= 95 ? 3 : code >= 71 && code <= 77 || code == 85 || code == 86 ? 2 : 1; }
    /** Come in Fuelly: la stima decide nuvole e nebbia. Per pioggia, temporali e neve serve la conferma della stazione, se c'è; se è vicinissima (15 km) basta lei. */
    static void confirm(JSONObject cur, JSONObject seen) throws JSONException {
        if (seen == null) return;
        Sky s = Sky.fromJson(cur); boolean wet = s.rain > 0 || s.snow > 0 || s.storm; int f = falling(seen.getString("wx"));
        cur.put("station", seen);
        if (f == 0) { cur.put("precipitation", 0); return; }
        if (wet ? family(f) == family(s.code) : seen.getDouble("km") > 15) return;
        double mmh = f == 61 || f == 71 ? .6 : f == 65 || f == 75 ? 6 : 2; cur.put("weather_code", f).put("precipitation", mmh * Math.max(60, cur.optDouble("interval", 3600)) / 3600);
    }

    static List<Place> search(String q, int n) throws IOException, JSONException {
        return parsePlaces(get("https://geocoding-api.open-meteo.com/v1/search?count=" + n + "&language=it&format=json&name=" + URLEncoder.encode(q, "UTF-8")));
    }
    static List<Place> parsePlaces(String json) throws JSONException {
        List<Place> out = new ArrayList<>(); JSONArray a = new JSONObject(json).optJSONArray("results");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i); String n = o.getString("name"), r = o.optString("admin1", ""), k = o.optString("country", "");
            out.add(new Place(n + (r.isEmpty() || r.equals(n) ? "" : ", " + r) + (k.isEmpty() ? "" : ", " + k), o.getDouble("latitude"), o.getDouble("longitude")));
        }
        return out;
    }
    /** "Europe/Rome" → Roma: un primo luogo sensato senza chiedere permessi. */
    private static Place fromTimeZone() throws IOException, JSONException {
        String id = TimeZone.getDefault().getID(); int i = id.lastIndexOf('/');
        if (i < 0 || id.startsWith("Etc")) return null;
        List<Place> l = search(id.substring(i + 1).replace('_', ' '), 1); return l.isEmpty() ? null : l.get(0);
    }

    private static String get(String u) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(12000); h.setReadTimeout(12000); h.setRequestProperty("User-Agent", "Skyly"); // generico: niente modello del telefono
        try {
            if (h.getResponseCode() == 204) return ""; // nessuna stazione in zona
            if (h.getResponseCode() != 200) { if (h.getResponseCode() == 429 && u.contains("open-meteo")) lastTry = System.currentTimeMillis() + PAUSE - RETRY; throw new IOException("HTTP " + h.getResponseCode()); } // troppe richieste: si riprova fra mezz'ora
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
            try (InputStream in = h.getInputStream()) { for (int n; (n = in.read(buf)) > 0; ) { b.write(buf, 0, n); if (b.size() > 1 << 20) throw new IOException("risposta troppo lunga"); } }
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } finally { h.disconnect(); }
    }
}
