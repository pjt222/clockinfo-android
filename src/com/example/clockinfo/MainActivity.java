package com.example.clockinfo;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.os.Build;
import android.os.SystemClock;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final double SYNODIC_MONTH = 29.530588853;
    // Reference new moon: 2000-01-06 18:14 UTC
    private static final long REF_NEW_MOON_MS = 947182440000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final int REQ_LOCATION = 1;

    private TextView time, date, week, zone, moonIcon, moonText, geoCoords, geoAddr, sunText;
    private LocationManager lm;
    private Location lastLocation;
    private Location lastGeocoded;
    private String addressText = "";
    private String geoStatus = "Waiting for location permission…";

    private final LocationListener listener = new LocationListener() {
        @Override public void onLocationChanged(Location l) { onNewLocation(l); }
        @Override public void onStatusChanged(String p, int s, Bundle e) {}
        @Override public void onProviderEnabled(String p) {}
        @Override public void onProviderDisabled(String p) {}
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            update();
            handler.postDelayed(this, 1000 - (System.currentTimeMillis() % 1000));
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Color.rgb(16, 18, 28));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = dp(24);
        col.setPadding(p, dp(48), p, p);
        scroll.addView(col);

        time = text(col, 56, Color.WHITE, true);
        date = text(col, 20, Color.rgb(200, 205, 220), false);
        spacer(col);
        label(col, "Calendar week");
        week = text(col, 28, Color.WHITE, true);
        spacer(col);
        label(col, "Time zone");
        zone = text(col, 18, Color.WHITE, false);
        spacer(col);
        label(col, "Moon phase");
        moonIcon = text(col, 64, Color.WHITE, false);
        moonText = text(col, 18, Color.WHITE, false);
        spacer(col);
        label(col, "Location");
        geoCoords = text(col, 18, Color.WHITE, false);
        geoAddr = text(col, 16, Color.rgb(200, 205, 220), false);
        geoAddr.setPadding(0, dp(10), 0, 0);
        spacer(col);
        label(col, "Sun");
        sunText = text(col, 18, Color.WHITE, false);

        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (!hasLocationPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }

        setContentView(scroll);
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); startLocation(); }
    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        lm.removeUpdates(listener);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code != REQ_LOCATION) return;
        if (hasLocationPermission()) startLocation();
        else geoStatus = "Location permission denied.\nEnable it in Settings → Apps → ClockInfo.";
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("MissingPermission")
    private void startLocation() {
        if (!hasLocationPermission()) return;
        boolean any = false;
        // Android 12+: fused provider combines GPS, Wi-Fi and cell for fast, accurate fixes
        if (Build.VERSION.SDK_INT >= 31 && lm.getAllProviders().contains(LocationManager.FUSED_PROVIDER)) {
            try {
                Location last = lm.getLastKnownLocation(LocationManager.FUSED_PROVIDER);
                if (last != null) onNewLocation(last);
                LocationRequest req = new LocationRequest.Builder(3000)
                        .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                        .setMinUpdateIntervalMillis(1000)
                        .build();
                lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, req, getMainExecutor(), listener);
                any = true;
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        // Also listen to raw GPS/network as fallback; the best fix wins
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (!lm.isProviderEnabled(p)) continue;
                any = true;
                Location last = lm.getLastKnownLocation(p);
                if (last != null) onNewLocation(last);
                lm.requestLocationUpdates(p, 5000, 5, listener, Looper.getMainLooper());
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        if (lastLocation == null) geoStatus = any ? "Searching for location…" : "Location is turned off.";
    }

    private void onNewLocation(Location l) {
        if (l == null) return;
        // Keep the better fix: prefer newer unless much less accurate
        if (lastLocation != null) {
            long dt = l.getElapsedRealtimeNanos() - lastLocation.getElapsedRealtimeNanos();
            boolean newer = dt > 0;
            boolean muchNewer = dt > 60_000_000_000L;
            boolean moreAccurate = l.getAccuracy() <= lastLocation.getAccuracy();
            if (!muchNewer && !(newer && (moreAccurate || l.getAccuracy() < 200))) return;
        }
        lastLocation = l;
        if (lastGeocoded == null || lastGeocoded.distanceTo(l) > 100) {
            lastGeocoded = l;
            reverseGeocode(l);
        }
        update();
    }

    private void reverseGeocode(Location l) {
        if (!Geocoder.isPresent()) { addressText = "(Address lookup not available)"; return; }
        final Geocoder gc = new Geocoder(this, Locale.getDefault());
        final double lat = l.getLatitude(), lon = l.getLongitude();
        if (Build.VERSION.SDK_INT >= 33) {
            gc.getFromLocation(lat, lon, 1, new Geocoder.GeocodeListener() {
                @Override public void onGeocode(List<Address> list) { postAddress(list); }
                @Override public void onError(String msg) { postAddressText("(Address lookup failed)"); }
            });
        } else {
            new Thread(() -> {
                try {
                    @SuppressWarnings("deprecation")
                    List<Address> list = gc.getFromLocation(lat, lon, 1);
                    postAddress(list);
                } catch (Exception e) { postAddressText("(Address lookup failed – offline?)"); }
            }).start();
        }
    }

    private void postAddress(List<Address> list) {
        if (list == null || list.isEmpty()) { postAddressText("(No address found)"); return; }
        Address a = list.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= a.getMaxAddressLineIndex(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(a.getAddressLine(i));
        }
        if (sb.length() == 0) {
            appendIf(sb, a.getLocality());
            appendIf(sb, a.getAdminArea());
            appendIf(sb, a.getCountryName());
        }
        postAddressText(sb.toString().replace(", ", "\n"));
    }

    private static void appendIf(StringBuilder sb, String s) {
        if (s == null || s.isEmpty()) return;
        if (sb.length() > 0) sb.append('\n');
        sb.append(s);
    }

    private void postAddressText(String s) {
        handler.post(() -> { addressText = s; update(); });
    }

    private static String dms(double v, char pos, char neg) {
        char h = v >= 0 ? pos : neg;
        v = Math.abs(v);
        int d = (int) v;
        double mf = (v - d) * 60;
        int m = (int) mf;
        double s = (mf - m) * 60;
        return String.format(Locale.ROOT, "%d°%02d'%04.1f\"%c", d, m, s, h);
    }

    private void updateGeo(Locale loc) {
        Location l = lastLocation;
        if (l == null) {
            geoCoords.setText(geoStatus); geoAddr.setText("");
            sunText.setText("Needs location");
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "%.5f, %.5f", l.getLatitude(), l.getLongitude()));
        sb.append('\n').append(dms(l.getLatitude(), 'N', 'S')).append("  ")
          .append(dms(l.getLongitude(), 'E', 'W'));
        if (l.hasAltitude()) sb.append(String.format(loc, "\nAltitude: %.0f m", l.getAltitude()));
        if (l.hasAccuracy()) sb.append(String.format(loc, "\nAccuracy: ±%.0f m", l.getAccuracy()));
        long ageS = (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000_000L;
        sb.append("\nSource: ").append(l.getProvider()).append(" · ").append(formatAge(ageS));
        geoCoords.setText(sb.toString());
        geoAddr.setText(addressText);
        updateSun(l, loc);
    }

    // ---- Sun times (NOAA-style sunrise equation, accurate to ~1 min) ----

    private static final double DEG = Math.PI / 180;

    /** Returns {transit, rise, set} as epoch ms; rise/set NaN if sun never crosses altitude. */
    private static double[] sunTimes(LocalDate date, double lat, double lon, double altitudeDeg) {
        double n = date.toEpochDay() - 10957;            // days since J2000 (2000-01-01)
        double jStar = n - lon / 360.0;                  // mean solar noon
        double M = mod360(357.5291 + 0.98560028 * jStar);
        double C = 1.9148 * Math.sin(M * DEG) + 0.02 * Math.sin(2 * M * DEG) + 0.0003 * Math.sin(3 * M * DEG);
        double lambda = mod360(M + C + 180 + 102.9372);
        double jTransit = 2451545.0 + jStar + 0.0053 * Math.sin(M * DEG) - 0.0069 * Math.sin(2 * lambda * DEG);
        double sinDec = Math.sin(lambda * DEG) * Math.sin(23.4397 * DEG);
        double cosDec = Math.cos(Math.asin(sinDec));
        double cosH = (Math.sin(altitudeDeg * DEG) - Math.sin(lat * DEG) * sinDec) / (Math.cos(lat * DEG) * cosDec);
        double transit = jdToMs(jTransit);
        if (cosH < -1 || cosH > 1) return new double[]{transit, Double.NaN, Double.NaN, cosH};
        double h = Math.acos(cosH) / DEG / 360.0;
        return new double[]{transit, jdToMs(jTransit - h), jdToMs(jTransit + h), cosH};
    }

    private static double mod360(double x) { x %= 360; return x < 0 ? x + 360 : x; }
    private static double jdToMs(double jd) { return (jd - 2440587.5) * 86400000.0; }

    private String fmtTime(double ms, ZoneId z) {
        if (Double.isNaN(ms)) return "–";
        return Instant.ofEpochMilli((long) ms).atZone(z).format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private void updateSun(Location l, Locale loc) {
        ZoneId z = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(z);
        double lat = l.getLatitude(), lon = l.getLongitude();
        double[] s = sunTimes(today, lat, lon, -0.833);   // official sunrise/sunset
        double[] c = sunTimes(today, lat, lon, -6);       // civil twilight
        StringBuilder sb = new StringBuilder();
        if (Double.isNaN(s[1])) {
            sb.append(s[3] > 1 ? "Polar night – no sunrise today" : "Midnight sun – no sunset today");
        } else {
            long len = (long) ((s[2] - s[1]) / 60000);
            sb.append("☀︎↑ ").append(fmtTime(s[1], z)).append("     ☀︎↓ ").append(fmtTime(s[2], z));
            sb.append("\nDay length: ").append(len / 60).append(" h ").append(len % 60).append(" min");
        }
        sb.append("\nSolar noon: ").append(fmtTime(s[0], z));
        if (!Double.isNaN(c[1]))
            sb.append("\nCivil twilight: ").append(fmtTime(c[1], z)).append(" – ").append(fmtTime(c[2], z));
        long now = System.currentTimeMillis();
        if (!Double.isNaN(s[1])) {
            if (now < s[1]) sb.append("\nSunrise in ").append(fmtDur((long) s[1] - now));
            else if (now < s[2]) sb.append("\nSunset in ").append(fmtDur((long) s[2] - now));
            else sb.append("\nSun has set");
        }
        sunText.setText(sb.toString());
    }

    private static String fmtDur(long ms) {
        long m = ms / 60000;
        return (m / 60) + " h " + (m % 60) + " min";
    }

    private static String formatAge(long s) {
        if (s < 5) return "just now";
        if (s < 60) return s + " s ago";
        if (s < 3600) return (s / 60) + " min ago";
        return (s / 3600) + " h ago";
    }

    private void update() {
        Locale loc = Locale.getDefault();
        ZoneId zid = ZoneId.systemDefault();
        ZonedDateTime now = ZonedDateTime.now(zid);

        time.setText(now.format(DateTimeFormatter.ofPattern("HH:mm:ss", loc)));
        date.setText(now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc)));

        int kw = now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int kwYear = now.get(IsoFields.WEEK_BASED_YEAR);
        week.setText("KW " + kw + " / " + kwYear);

        boolean dst = zid.getRules().isDaylightSavings(now.toInstant());
        String name = zid.getDisplayName(TextStyle.FULL, loc);
        String offset = now.getOffset().getId().equals("Z") ? "+00:00" : now.getOffset().getId();
        zone.setText(zid.getId() + "\n" + name + "\nUTC" + offset + (dst ? "  (DST)" : ""));

        double age = moonAge(now.toInstant());
        double illum = (1 - Math.cos(2 * Math.PI * age / SYNODIC_MONTH)) / 2 * 100;
        int idx = (int) Math.floor((age / SYNODIC_MONTH) * 8 + 0.5) % 8;
        String[] icons = {"🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘"};
        String[] names = {"New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous",
                "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent"};
        moonIcon.setText(icons[idx]);
        moonText.setText(String.format(loc, "%s\n%.0f%% illuminated · day %.1f of %.1f",
                names[idx], illum, age, SYNODIC_MONTH));

        updateGeo(loc);
    }

    private static double moonAge(Instant t) {
        double days = (t.toEpochMilli() - REF_NEW_MOON_MS) / 86400000.0;
        double age = days % SYNODIC_MONTH;
        return age < 0 ? age + SYNODIC_MONTH : age;
    }

    private TextView text(LinearLayout parent, int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(tv);
        return tv;
    }

    private void label(LinearLayout parent, String s) {
        TextView tv = text(parent, 13, Color.rgb(130, 140, 170), false);
        tv.setText(s.toUpperCase());
        tv.setLetterSpacing(0.15f);
    }

    private void spacer(LinearLayout parent) {
        android.view.View v = new android.view.View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(28)));
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
