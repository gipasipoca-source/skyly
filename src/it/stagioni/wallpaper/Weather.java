package it.stagioni.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Luogo e meteo correnti, salvati nelle preferenze. Fonte: Open-Meteo, nessuna chiave. */
final class Weather {
    static final String PREFS = "stagioni";
    static final long PAUSE = 30 * 60_000L, RETRY = 5 * 60_000L, STALE = 6 * 3600_000L;
    static final class Place { final String name; final double lat, lon; Place(String n, double a, double o) { name = n; lat = a; lon = o; } }

    private static final ExecutorService NET = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "meteo"); t.setDaemon(true); return t; });
    private static volatile long lastTry; private static volatile boolean busy;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    /** Ogni quanti minuti chiedere il meteo: lo sceglie l'utente. */
    static final int[] STEPS = {15, 30, 60, 180};
    static int minutes(Context c) { int m = prefs(c).getInt("every", 30); for (int s : STEPS) if (s == m) return m; return 30; }
    static void setMinutes(Context c, int m) { prefs(c).edit().putInt("every", m).apply(); }
    static boolean due(Context c, long now) { String j = prefs(c).getString("wx", null); if (j != null && !j.contains("\"hourly\"")) return true; /* salvato da una versione vecchia, senza i millimetri */ return Math.abs(now - updatedAt(c)) >= minutes(c) * 60_000L; }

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
        prefs(c).edit().putString("name", p.name).putString("lat", String.format(Locale.ROOT, "%.2f", p.lat)).putString("lon", String.format(Locale.ROOT, "%.2f", p.lon)).remove("wx").remove("wxAt").apply();
        lastTry = 0;
    }
    static long updatedAt(Context c) { return prefs(c).getLong("wxAt", 0); }

    static Sky current(Context c, long now) {
        String j = prefs(c).getString("wx", null);
        if (j == null || now - updatedAt(c) > STALE) return new Sky(); // dati vecchi: meglio un cielo neutro
        try { JSONObject o = pick(new JSONObject(j), now); return o == null ? new Sky() : Sky.fromJson(o); } catch (JSONException e) { return new Sky(); }
    }

    private static final String[] VARS = {"weather_code", "precipitation", "cloud_cover", "temperature_2m", "wind_speed_10m", "snow_depth", "visibility"};
    /** Il dato che vale adesso: la misura appena scaricata, poi la previsione ora per ora, così la pioggia finisce anche tra un aggiornamento e l'altro. */
    static JSONObject pick(JSONObject all, long now) throws JSONException {
        JSONObject cur = all.optJSONObject("current"); if (cur == null) return all;
        if (now / 1000 - cur.getLong("time") < 40 * 60) return cur;
        JSONObject h = all.getJSONObject("hourly"); JSONArray t = h.getJSONArray("time");
        for (int i = 0; i < t.length(); i++) if (t.getLong(i) >= now / 1000) { // i millimetri di ogni riga sono quelli dell'ora che finisce lì
            JSONObject o = new JSONObject().put("interval", 3600); for (String v : VARS) { JSONArray a = h.optJSONArray(v); if (a != null && !a.isNull(i)) o.put(v, a.get(i)); }
            return o.has("weather_code") ? o : null; }
        return null;
    }

    static void refreshIfNeeded(Context ctx, Runnable done) {
        long now = System.currentTimeMillis(); final Context c = ctx.getApplicationContext();
        if (busy || !due(c, now) || now - lastTry < RETRY && lastTry - now < PAUSE) return;
        busy = true; lastTry = now;
        NET.execute(() -> {
            try {
                Place p = place(c);
                if (p == null) { p = fromTimeZone(); if (p == null) return; setPlace(c, p); lastTry = now; }
                JSONObject cur = fetch(p);
                Place still = place(c); // il luogo può essere cambiato nel frattempo
                if (still != null && still.name.equals(p.name)) prefs(c).edit().putString("wx", cur.toString()).putLong("wxAt", System.currentTimeMillis()).apply();
                else lastTry = 0;
            } catch (IOException | JSONException | RuntimeException e) { android.util.Log.w("Stagioni", "meteo non disponibile: " + e);
            } finally { busy = false; if (done != null) done.run(); }
        });
    }

    static String forecastUrl(Place p) {
        return String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&timeformat=unixtime&forecast_hours=9&current=%s&hourly=%s", p.lat, p.lon, String.join(",", VARS), String.join(",", VARS));
    }
    static JSONObject fetch(Place p) throws IOException, JSONException { JSONObject o = new JSONObject(get(forecastUrl(p))); Sky.fromJson(o.getJSONObject("current")); o.getJSONObject("hourly"); return o; } // una risposta incompleta non sostituisce quella buona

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
        h.setConnectTimeout(12000); h.setReadTimeout(12000);
        try {
            if (h.getResponseCode() != 200) { if (h.getResponseCode() == 429) lastTry = System.currentTimeMillis() + PAUSE - RETRY; throw new IOException("HTTP " + h.getResponseCode()); } // troppe richieste: si riprova fra mezz'ora
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192];
            try (InputStream in = h.getInputStream()) { for (int n; (n = in.read(buf)) > 0; ) { b.write(buf, 0, n); if (b.size() > 1 << 20) throw new IOException("risposta troppo lunga"); } }
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } finally { h.disconnect(); }
    }
}
