package it.stagioni.wallpaper;

import org.json.JSONException;
import org.json.JSONObject;

/** Condizioni meteo tradotte in quantità da disegnare. */
final class Sky {
    float cloud = .25f, rain, snow, fog, wind = .2f, ground; // ground = neve al suolo 0..1
    boolean storm;
    float temp = 15;
    int code = -1;

    static Sky fromJson(JSONObject cur) throws JSONException {
        // Il codice del servizio può dire "pioggia" con 0 mm caduti (succede con la nebbia fitta): conta quanta acqua cade davvero.
        int code = cur.getInt("weather_code"); double mmh = cur.optDouble("precipitation", 0) * 3600 / Math.max(60, cur.optDouble("interval", 3600)); if (Double.isNaN(mmh)) mmh = 0; // dato mancante: non piove
        boolean white = code >= 71 && code <= 77 || code == 85 || code == 86;
        if (code >= 51 && mmh < (white ? .05 : .15)) code = cur.optDouble("visibility", 1e5) < 1000 ? 45 : 3;
        Sky s = fromCode(code);
        if (mmh < 1) s.rain = Math.min(s.rain, .35f); else if (mmh < 2.5) s.rain = Math.min(s.rain, .6f);
        double cc = cur.optDouble("cloud_cover", Double.NaN);
        if (!Double.isNaN(cc)) s.cloud = Math.max(s.rain + s.snow > 0 ? .7f : 0, (float) cc / 100f);
        double w = cur.optDouble("wind_speed_10m", 8);
        s.wind = Double.isNaN(w) ? .2f : (float) Math.min(1.3, w / 45);
        double t = cur.optDouble("temperature_2m", 15);
        s.temp = Double.isNaN(t) ? 15 : (float) t;
        double depth = cur.optDouble("snow_depth", 0);
        float real = Double.isNaN(depth) || depth < .005 ? 0 : (float) Math.min(1, .35 + depth * 6);
        s.ground = Math.max(real, s.snow > 0 && s.temp < 1.5f ? .35f : 0);
        return s;
    }

    static Sky fromCode(int c) {
        Sky s = new Sky();
        s.code = c;
        if (c == 0) s.cloud = 0;
        else if (c == 1) s.cloud = .2f;
        else if (c == 2) s.cloud = .5f;
        else if (c == 3) s.cloud = 1;
        else if (c == 45 || c == 48) { s.cloud = .6f; s.fog = 1; }
        else if (c >= 51 && c <= 57) { s.cloud = .9f; s.rain = c == 51 || c == 56 ? .2f : c == 53 ? .3f : .4f; }
        else if (c >= 61 && c <= 67) { s.cloud = 1; s.rain = c == 61 || c == 66 ? .45f : c == 63 ? .7f : 1; }
        else if (c >= 71 && c <= 77) { s.cloud = .95f; s.snow = c == 71 || c == 77 ? .4f : c == 73 ? .7f : 1; }
        else if (c >= 80 && c <= 82) { s.cloud = .8f; s.rain = c == 80 ? .45f : c == 81 ? .7f : 1; }
        else if (c == 85 || c == 86) { s.cloud = .85f; s.snow = c == 85 ? .5f : 1; }
        else if (c >= 95) { s.cloud = 1; s.rain = .95f; s.storm = true; }
        return s;
    }
}
