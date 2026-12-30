package it.stagioni.wallpaper;

/** Posizione approssimata di sole e luna (precisione ben sotto il grado, più che sufficiente qui). */
final class Astro {
    double sunElev, sunX, moonElev, moonX, moonPhase, subLat, subLon; // sub: punto della Terra con il sole allo zenit. X: 0 = levante, 1 = ponente; phase 0..1

    static Astro at(long ms, double lat, double lon) {
        Astro a = new Astro();
        double d = ms / 86400000.0 + 2440587.5 - 2451545.0;
        double g = Math.toRadians(357.529 + 0.98560028 * d);
        double sunLon = 280.459 + 0.98564736 * d + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g);
        double mm = Math.toRadians(134.963 + 13.064993 * d);
        double mf = Math.toRadians(93.272 + 13.229350 * d);
        double moonLon = 218.316 + 13.176396 * d + 6.289 * Math.sin(mm);
        double moonLat = 5.128 * Math.sin(mf);
        double[] s = place(sunLon, 0, d, lat, lon), m = place(moonLon, moonLat, d, lat, lon);
        a.sunElev = s[0]; a.sunX = s[1]; a.moonElev = m[0]; a.moonX = m[1];
        a.moonPhase = (((moonLon - sunLon) % 360) + 360) % 360 / 360;
        double l = Math.toRadians(sunLon), e = Math.toRadians(23.439); a.subLat = Math.toDegrees(Math.asin(Math.sin(l) * Math.sin(e)));
        a.subLon = Math.IEEEremainder(Math.toDegrees(Math.atan2(Math.sin(l) * Math.cos(e), Math.cos(l))) - (280.46062 + 360.98564737 * d), 360);
        return a;
    }

    private static double[] place(double eclLon, double eclLat, double d, double lat, double lon) {
        double l = Math.toRadians(eclLon), b = Math.toRadians(eclLat), e = Math.toRadians(23.439);
        double ra = Math.atan2(Math.sin(l) * Math.cos(e) - Math.tan(b) * Math.sin(e), Math.cos(l));
        double dec = Math.asin(Math.sin(b) * Math.cos(e) + Math.cos(b) * Math.sin(e) * Math.sin(l));
        double lst = Math.toRadians(280.46062 + 360.98564737 * d + lon), ph = Math.toRadians(lat);
        double ha = Math.IEEEremainder(lst - ra, 2 * Math.PI);
        double el = Math.asin(Math.sin(ph) * Math.sin(dec) + Math.cos(ph) * Math.cos(dec) * Math.cos(ha));
        double c = -Math.tan(ph) * Math.tan(dec);
        double half = c <= -1 ? Math.PI : c >= 1 ? 0.6 : Math.max(0.6, Math.acos(c));
        double x = 0.5 + 0.42 * Math.max(-1.25, Math.min(1.25, ha / half));
        return new double[]{Math.toDegrees(el), lat < 0 ? 1 - x : x};
    }
}
