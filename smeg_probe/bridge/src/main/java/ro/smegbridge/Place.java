package ro.smegbridge;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Reverse geocoding (Nominatim/OSM) pentru adresa afisata pe unitate. */
final class Place {

    private static volatile String lastText = "";
    private static volatile double lastLat = 0, lastLon = 0;
    private static volatile long lastTs = 0;

    static String reverse(String lat, String lon) {
        try {
            double la = Double.parseDouble(lat);
            double lo = Double.parseDouble(lon);
            long now = System.currentTimeMillis();
            if (lastText.length() > 0 && now - lastTs < 120000
                    && Math.abs(la - lastLat) < 0.0003 && Math.abs(lo - lastLon) < 0.0003) {
                return "{\"ok\":true,\"text\":\"" + esc(lastText) + "\",\"cached\":true}";
            }
            String url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1"
                    + "&accept-language=ro&lat=" + URLEncoder.encode(lat, "UTF-8")
                    + "&lon=" + URLEncoder.encode(lon, "UTF-8");
            String body = get(url);
            if (body == null) return "{\"ok\":false}";

            String road = field(body, "road");
            if (road.isEmpty()) road = field(body, "pedestrian");
            if (road.isEmpty()) road = field(body, "suburb");
            String city = field(body, "city");
            if (city.isEmpty()) city = field(body, "town");
            if (city.isEmpty()) city = field(body, "village");
            if (city.isEmpty()) city = field(body, "municipality");
            String num = field(body, "house_number");

            String text;
            if (!road.isEmpty() && !num.isEmpty()) text = road + " " + num + ", " + city;
            else if (!road.isEmpty()) text = road + ", " + city;
            else text = city;
            if (text.trim().isEmpty() || text.trim().equals(",")) return "{\"ok\":false}";

            lastText = text;
            lastLat = la;
            lastLon = lo;
            lastTs = now;
            return "{\"ok\":true,\"text\":\"" + esc(text) + "\"}";
        } catch (Exception e) {
            return "{\"ok\":false}";
        }
    }

    private static String get(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setRequestProperty("User-Agent", "smeg-bridge/1.0 (Peugeot SMEG+ companion)");
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    /** scoate valoarea unui camp simplu din JSON-ul de la Nominatim */
    private static String field(String json, String key) {
        String pat = "\"" + key + "\":";
        int i = json.indexOf(pat);
        if (i < 0) return "";
        i += pat.length();
        while (i < json.length() && (json.charAt(i) == ' ' || json.charAt(i) == '"')) i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length() && json.charAt(i) != '"' && json.charAt(i) != ',') {
            char ch = json.charAt(i);
            if (ch == '\\' && i + 1 < json.length()) {
                i++;
                char e = json.charAt(i);
                if (e == 'u' && i + 4 < json.length()) {
                    try {
                        sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                        i += 4;
                    } catch (Exception ignored) { }
                } else sb.append(e);
            } else sb.append(ch);
            i++;
        }
        return sb.toString().trim();
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
