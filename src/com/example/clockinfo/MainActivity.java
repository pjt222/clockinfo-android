package com.example.clockinfo;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.DayOfWeek;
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
    private static final int REQ_LOCATION = 1;

    // Palette (matches the app icon)
    private static final int BG = Color.rgb(16, 18, 28);
    private static final int CARD = Color.rgb(27, 31, 50);
    // Card titles: viridis (colour-blind friendly, perceptually uniform), five evenly spaced
    // colours from t = 0.55 to 1.0 - the darker half is below 4.5:1 contrast on the dark cards.
    // Computed once with viridisLite::viridis(5, begin = 0.55) - see tools/viridis-colors.R.
    private static final int VIRIDIS_1 = 0xFF1E9C89;  // Calendar week  4.8:1
    private static final int VIRIDIS_2 = 0xFF34B679;  // Time zone      6.3:1
    private static final int VIRIDIS_3 = 0xFF6BCD5A;  // Moon           8.2:1
    private static final int VIRIDIS_4 = 0xFFB3DD2C;  // Sun           10.3:1
    private static final int VIRIDIS_5 = 0xFFFDE725;  // Location      12.9:1
    private static final int VALUE = Color.rgb(240, 242, 250);
    private static final int SUB = Color.rgb(170, 178, 205);

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView time, date;
    private TextView weekValue, weekSub, zoneValue, zoneSub;
    private TextView moonValue, moonSub, sunValue, sunSub;
    private TextView placeValue, placeSub;
    private MoonView moonView;
    private Typeface mono;   // JetBrains Mono (variable font, SIL OFL 1.1)

    // Display modes, cycled by tapping the clock:
    //   NORMAL -> CLOCK (screen stays on) -> NIGHT (screen stays on, dimmed) -> NORMAL
    // CLOCK and NIGHT also shift the layout a little every minute (OLED burn-in protection).
    private static final int MODE_NORMAL = 0, MODE_CLOCK = 1, MODE_NIGHT = 2;
    private static final String PREF_DISPLAY_MODE = "display_mode";
    private static final float NIGHT_BRIGHTNESS = 0.01f;
    private int displayMode = MODE_NORMAL;
    private View rootView;
    private long lastShiftMinute = -1;
    private final java.util.Random random = new java.util.Random();
    private View locationCard;

    private LocationManager lm;
    private Location lastLocation;
    private Location lastGeocoded;
    private String placeName = "";
    private String streetLine = "";
    private String geoStatus = "";
    private boolean permissionDenied;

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

    // ------------------------------------------------------------------ layout

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        mono = getResources().getFont(R.font.jetbrains_mono);
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(BG);
        root.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        final int pad = dp(14);
        root.setPadding(pad, pad, pad, pad);
        // Keep content clear of the camera cutout and (transient) system bars
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int l = 0, t = 0, r = 0, btm = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
                l = cut.left; t = cut.top; r = cut.right; btm = cut.bottom;
            } else if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                l = insets.getDisplayCutout().getSafeInsetLeft();
                t = insets.getDisplayCutout().getSafeInsetTop();
                r = insets.getDisplayCutout().getSafeInsetRight();
                btm = insets.getDisplayCutout().getSafeInsetBottom();
            }
            v.setPadding(pad + l, pad + t, pad + r, pad + btm);
            return insets;
        });

        // Hero: time + date
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        time = autoText(hero, 3f, VALUE, 1, 120);
        font(time, 250);   // thin/light clock
        time.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);   // hug the date below
        date = autoText(hero, 0.9f, SUB, 1, 26);
        date.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        date.setPadding(0, dp(6), 0, 0);

        // Cards
        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row1 = row(cards);
        geoStatus = getString(R.string.geo_waiting);
        LinearLayout weekCard = card(row1, getString(R.string.label_week), VIRIDIS_1);
        weekValue = cardValue(weekCard, 1);
        weekSub = cardSub(weekCard, 2);
        LinearLayout zoneCard = card(row1, getString(R.string.label_zone), VIRIDIS_2);
        zoneValue = cardValue(zoneCard, 1);
        zoneSub = cardSub(zoneCard, 2);

        LinearLayout row2 = row(cards);
        LinearLayout moonCard = card(row2, getString(R.string.label_moon), VIRIDIS_3);
        LinearLayout moonRow = new LinearLayout(this);
        moonRow.setOrientation(LinearLayout.HORIZONTAL);
        moonRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mrp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.9f);
        mrp.topMargin = dp(4);
        mrp.bottomMargin = dp(4);
        moonCard.addView(moonRow, mrp);
        moonView = new MoonView(this);
        moonRow.addView(moonView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        moonValue = new TextView(this);
        moonValue.setTextColor(VALUE);
        moonValue.setMaxLines(1);
        moonValue.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        moonValue.setIncludeFontPadding(false);
        font(moonValue, 500);
        moonValue.setPadding(dp(10), 0, 0, 0);
        moonValue.setAutoSizeTextTypeUniformWithConfiguration(8, 40, 1, TypedValue.COMPLEX_UNIT_SP);
        moonRow.addView(moonValue, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        moonSub = cardSub(moonCard, 2);
        LinearLayout sunCard = card(row2, getString(R.string.label_sun), VIRIDIS_4);
        sunValue = cardValue(sunCard, 1);
        sunSub = cardSub(sunCard, 3);

        LinearLayout row3 = row(cards);
        LinearLayout placeCard = card(row3, getString(R.string.label_location), VIRIDIS_5);
        placeValue = cardValue(placeCard, 1);
        placeSub = cardSub(placeCard, 3);
        locationCard = placeCard;
        placeCard.setOnClickListener(v -> onLocationCardTapped());

        if (landscape) {
            // Clock + date as a compact block, vertically centred in the left half.
            // The clock box height follows the width: 8 monospaced chars à 0.6 em, ~1.25 em line.
            hero.setGravity(Gravity.CENTER);
            time.setGravity(Gravity.CENTER);
            time.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100)));
            date.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            hero.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) -> {
                int h = Math.round((right - left) / (8 * 0.6f) * 1.25f);
                if (h > 0 && time.getLayoutParams().height != h) {
                    time.getLayoutParams().height = h;
                    time.post(time::requestLayout);
                }
            });
            root.addView(hero, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f);
            lp.leftMargin = pad;
            root.addView(cards, lp);
        } else {
            root.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.75f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3f);
            lp.topMargin = dp(6);
            root.addView(cards, lp);
        }
        setContentView(root);
        rootView = root;

        // Tap the clock (or date) to toggle clock mode
        hero.setOnClickListener(v -> setDisplayMode((displayMode + 1) % 3, true));
        hero.setContentDescription(getString(R.string.clock_mode_hint));
        android.content.SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        prefs.edit().remove("clock_mode").apply();   // boolean setting of the v1.6 test build
        setDisplayMode(prefs.getInt(PREF_DISPLAY_MODE, MODE_NORMAL), false);

        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (!hasLocationPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }
    }

    /** Hides status and navigation bars; a swipe from the edge shows them temporarily. */
    private void enterFullscreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterFullscreen();
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        if (parent.getChildCount() > 0) lp.topMargin = dp(10);
        parent.addView(r, lp);
        return r;
    }

    private LinearLayout card(LinearLayout row, String title, int accent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(18));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (row.getChildCount() > 0) lp.leftMargin = dp(10);
        row.addView(c, lp);

        TextView label = new TextView(this);
        label.setText(title.toUpperCase(Locale.getDefault()));
        label.setTextColor(accent);
        label.setTextSize(11);
        label.setLetterSpacing(0.12f);
        font(label, 700);
        label.setSingleLine(true);
        c.addView(label);
        return c;
    }

    private TextView cardValue(LinearLayout card, int lines) {
        TextView tv = autoText(card, 1.2f, VALUE, lines, 44);
        font(tv, 500);
        return tv;
    }

    private TextView cardSub(LinearLayout card, int lines) {
        return autoText(card, 1f, SUB, lines, 18);
    }

    /** A TextView that fills its weighted share and shrinks/grows its font to fit. */
    private TextView autoText(LinearLayout parent, float weight, int color, int maxLines, int maxSp) {
        TextView tv = new TextView(this);
        tv.setTextColor(color);
        tv.setMaxLines(maxLines);
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setIncludeFontPadding(false);
        font(tv, 400);  // monospaced: digits never jitter as seconds change
        tv.setAutoSizeTextTypeUniformWithConfiguration(8, maxSp, 1, TypedValue.COMPLEX_UNIT_SP);
        parent.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, weight));
        return tv;
    }

    // -------------------------------------------------------------- clock mode

    private void setDisplayMode(int mode, boolean announce) {
        if (mode < MODE_NORMAL || mode > MODE_NIGHT) mode = MODE_NORMAL;
        displayMode = mode;
        getSharedPreferences("settings", MODE_PRIVATE).edit().putInt(PREF_DISPLAY_MODE, mode).apply();

        if (mode != MODE_NORMAL) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = mode == MODE_NIGHT ? NIGHT_BRIGHTNESS
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);

        if (mode == MODE_NORMAL) {
            rootView.setTranslationX(0);
            rootView.setTranslationY(0);
            lastShiftMinute = -1;
        }
        updateClockMode(System.currentTimeMillis());

        if (announce) {
            int msg = mode == MODE_CLOCK ? R.string.clock_mode_on
                    : mode == MODE_NIGHT ? R.string.night_mode_on : R.string.clock_mode_off;
            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Called every second: the once-a-minute burn-in shift in clock and night mode. */
    private void updateClockMode(long now) {
        if (displayMode != MODE_NORMAL) {
            long minute = now / 60000;
            if (minute != lastShiftMinute) {   // shift the whole layout by up to ±3 dp
                lastShiftMinute = minute;
                rootView.setTranslationX(dp(random.nextInt(7) - 3));
                rootView.setTranslationY(dp(random.nextInt(7) - 3));
            }
        }
    }

    /** Applies the monospaced font at the given weight (100–800) via its 'wght' axis. */
    private void font(TextView tv, int weight) {
        tv.setTypeface(mono);
        tv.setFontVariationSettings("'wght' " + weight);
    }

    private static void set(TextView tv, CharSequence s) {
        if (!s.toString().contentEquals(tv.getText())) tv.setText(s);
    }

    // --------------------------------------------------------------- lifecycle

    @Override protected void onResume() { super.onResume(); enterFullscreen(); handler.post(tick); startLocation(); }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        lm.removeUpdates(listener);
    }

    // ------------------------------------------------------------------ update

    private void update() {
        Locale loc = Locale.getDefault();
        ZoneId zid = ZoneId.systemDefault();
        ZonedDateTime now = ZonedDateTime.now(zid);

        set(time, now.format(DateTimeFormatter.ofPattern("HH:mm:ss", loc)));
        set(date, now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(loc)));

        // Calendar week (ISO 8601) with its Monday–Sunday range
        int kw = now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int kwYear = now.get(IsoFields.WEEK_BASED_YEAR);
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("d MMM", loc);
        LocalDate mon = now.toLocalDate().with(DayOfWeek.MONDAY);
        set(weekValue, String.valueOf(kw));
        set(weekSub, kwYear + "\n" + mon.format(dm) + " – " + mon.plusDays(6).format(dm));

        // Time zone
        boolean dst = zid.getRules().isDaylightSavings(now.toInstant());
        String offset = now.getOffset().getId().equals("Z") ? "+00:00" : now.getOffset().getId();
        set(zoneValue, "UTC" + offset);
        set(zoneSub, zid.getId() + "\n" + zid.getDisplayName(TextStyle.SHORT, loc)
                + (dst ? " · " + getString(R.string.dst) : ""));

        // Moon
        double age = moonAge(now.toInstant());
        double illum = (1 - Math.cos(2 * Math.PI * age / SYNODIC_MONTH)) / 2 * 100;
        int idx = (int) Math.floor((age / SYNODIC_MONTH) * 8 + 0.5) % 8;
        String[] names = getResources().getStringArray(R.array.moon_phases);
        boolean southern = lastLocation != null && lastLocation.getLatitude() < 0;
        moonView.setPhase(age, SYNODIC_MONTH, southern);
        moonView.setContentDescription(getString(R.string.moon_description, names[idx], (int) Math.round(illum)));
        set(moonValue, String.format(loc, "%.0f%%", illum));
        set(moonSub, names[idx] + "\n" + getString(R.string.moon_day,
                String.format(loc, "%.1f", age), String.format(loc, "%.1f", SYNODIC_MONTH)));

        updateLocationAndSun(loc);
        updateClockMode(System.currentTimeMillis());
    }

    private void updateLocationAndSun(Locale loc) {
        Location l = lastLocation;
        if (l == null) {
            set(placeValue, permissionDenied ? getString(R.string.geo_off) : "—");
            set(placeSub, geoStatus);
            set(sunValue, "—");
            set(sunSub, getString(R.string.sun_needs_location));
            return;
        }
        set(placeValue, placeName.isEmpty() ? coordText(l) : placeName);

        StringBuilder sb = new StringBuilder();
        if (!streetLine.isEmpty()) sb.append(streetLine).append('\n');
        if (!placeName.isEmpty()) sb.append(coordText(l)).append('\n');
        StringBuilder meta = new StringBuilder();
        if (l.hasAccuracy()) meta.append(String.format(loc, "±%.0f m", l.getAccuracy()));
        if (l.hasAltitude()) meta.append(meta.length() > 0 ? " · " : "").append(getString(R.string.geo_altitude, String.format(loc, "%.0f", l.getAltitude())));
        long ageS = (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000_000L;
        meta.append(meta.length() > 0 ? " · " : "").append(l.getProvider()).append(", ").append(formatAge(ageS));
        sb.append(meta);
        set(placeSub, sb.toString());

        updateSun(l);
    }

    private static String coordText(Location l) {
        double lat = l.getLatitude(), lon = l.getLongitude();
        return String.format(Locale.ROOT, "%.5f°%s  %.5f°%s",
                Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lon), lon >= 0 ? "E" : "W");
    }

    private String formatAge(long s) {
        if (s < 5) return getString(R.string.age_now);
        if (s < 60) return getString(R.string.age_seconds, (int) s);
        if (s < 3600) return getString(R.string.age_minutes, (int) (s / 60));
        return getString(R.string.age_hours, (int) (s / 3600));
    }

    // ---------------------------------------------------------------- location

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code != REQ_LOCATION) return;
        if (hasLocationPermission()) { permissionDenied = false; startLocation(); }
        else {
            permissionDenied = true;
            geoStatus = getString(R.string.geo_tap_to_allow);
        }
        update();
    }

    private void onLocationCardTapped() {
        if (hasLocationPermission()) return;
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) || !permissionDenied) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        } else {
            // "Don't ask again" state: only the system settings can grant it now
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
        }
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
        if (lastLocation == null) geoStatus = getString(any ? R.string.geo_searching : R.string.geo_disabled);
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
        if (!Geocoder.isPresent()) return;
        final Geocoder gc = new Geocoder(this, Locale.getDefault());
        final double lat = l.getLatitude(), lon = l.getLongitude();
        if (Build.VERSION.SDK_INT >= 33) {
            gc.getFromLocation(lat, lon, 1, new Geocoder.GeocodeListener() {
                @Override public void onGeocode(List<Address> list) { postAddress(list); }
                @Override public void onError(String msg) { /* keep coordinates only */ }
            });
        } else {
            new Thread(() -> {
                try {
                    @SuppressWarnings("deprecation")
                    List<Address> list = gc.getFromLocation(lat, lon, 1);
                    postAddress(list);
                } catch (Exception ignored) { /* offline: coordinates only */ }
            }).start();
        }
    }

    private void postAddress(List<Address> list) {
        if (list == null || list.isEmpty()) return;
        Address a = list.get(0);
        String city = firstNonEmpty(a.getLocality(), a.getSubAdminArea(), a.getAdminArea());
        String place = city;
        if (a.getCountryName() != null) place = place.isEmpty() ? a.getCountryName() : place + ", " + a.getCountryName();
        StringBuilder street = new StringBuilder();
        if (a.getThoroughfare() != null) {
            street.append(a.getThoroughfare());
            if (a.getSubThoroughfare() != null) street.append(' ').append(a.getSubThoroughfare());
        }
        if (a.getPostalCode() != null) street.append(street.length() > 0 ? " · " : "").append(a.getPostalCode());
        final String p = place, s = street.toString();
        handler.post(() -> { placeName = p; streetLine = s; update(); });
    }

    private static String firstNonEmpty(String... v) {
        for (String s : v) if (s != null && !s.isEmpty()) return s;
        return "";
    }

    // -------------------------------------------------------------------- moon

    private static double moonAge(Instant t) {
        double days = (t.toEpochMilli() - REF_NEW_MOON_MS) / 86400000.0;
        double age = days % SYNODIC_MONTH;
        return age < 0 ? age + SYNODIC_MONTH : age;
    }

    // --------------------------------------------- sun (NOAA sunrise equation)

    private static final double DEG = Math.PI / 180;

    /** Returns {transit, rise, set, cosH} as epoch ms; rise/set NaN if sun never crosses altitude. */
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

    private static String fmtTime(double ms, ZoneId z) {
        if (Double.isNaN(ms)) return "–";
        return Instant.ofEpochMilli((long) ms).atZone(z).format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private void updateSun(Location l) {
        ZoneId z = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(z);
        double[] s = sunTimes(today, l.getLatitude(), l.getLongitude(), -0.833);  // sunrise/sunset
        double[] c = sunTimes(today, l.getLatitude(), l.getLongitude(), -6);      // civil twilight
        if (Double.isNaN(s[1])) {
            set(sunValue, getString(s[3] > 1 ? R.string.sun_polar_night : R.string.sun_midnight_sun));
            set(sunSub, getString(R.string.sun_noon, fmtTime(s[0], z)));
            return;
        }
        set(sunValue, "↑" + fmtTime(s[1], z) + "  ↓" + fmtTime(s[2], z));
        long len = (long) ((s[2] - s[1]) / 60000);
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.sun_daylight, (int) (len / 60), (int) (len % 60)));
        if (!Double.isNaN(c[1]))
            sb.append('\n').append(getString(R.string.sun_twilight, fmtTime(c[1], z), fmtTime(c[2], z)));
        long now = System.currentTimeMillis();
        sb.append('\n');
        if (now < s[1]) sb.append(getString(R.string.sun_rise_in, fmtDur((long) s[1] - now)));
        else if (now < s[2]) sb.append(getString(R.string.sun_set_in, fmtDur((long) s[2] - now)));
        else {
            double[] t = sunTimes(today.plusDays(1), l.getLatitude(), l.getLongitude(), -0.833);
            sb.append(getString(R.string.sun_tomorrow, fmtTime(t[1], z)));
        }
        set(sunSub, sb.toString());
    }

    private String fmtDur(long ms) {
        long m = ms / 60000;
        if (m < 60) return getString(R.string.duration_min, (int) m);
        return getString(R.string.duration, (int) (m / 60), (int) (m % 60));
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
