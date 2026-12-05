package com.example.maze_maze;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.CancellationSignal;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * [beta] 현재 위치로 근처 매장 찾기 → '어디서 샀나요?' 시트의 매장 종류 · 지점명 자동 채우기
 *
 * 1. 위치 권한 확인 (없으면 요청하고, 허용한 뒤 다시 누르게 안내)
 * 2. 휴대폰의 현재 위치 한 번 받기 (LocationManager.getCurrentLocation)
 * 3. OpenStreetMap 무료 검색 서버(Overpass API)에 "이 위치 반경 RADIUS m 안의 편의점 · 슈퍼 · 백화점 · 잡화점" 질문
 *    - API 키 · 결제가 필요 없음. 대신 공개 서버라 가끔 바쁘거나 응답이 없음 → 서버 여러 곳을 차례로 시도
 *    - Overpass 서버가 모두 안 되면 OpenStreetMap 공식 장소 검색(Nominatim)으로 매장 종류별 검색 (예비)
 * 4. 결과를 가까운 순으로 목록에 보여 주고, 누르면 매장 종류 · 지점명을 채움
 *
 * 시연 팁: 에뮬레이터 ⋯(Extended controls) > Location 에서 시부야 좌표(35.6595, 139.7005)를 넣고 Set location
 */
public final class NearbyStores {

    private NearbyStores() {
    }

    /** 찾는 반경 (m) */
    private static final int RADIUS = 600;
    /** 목록에 보여 줄 최대 개수 */
    private static final int MAX_RESULTS = 20;
    /**
     * 같은 OpenStreetMap 데이터를 주는 공개 서버 여러 곳
     * - 무료 공개 서버라 바쁠 때 502 · 503 · 504 · 429 오류를 내거나 응답이 늦을 수 있음
     * - 앞 서버가 실패하면 다음 서버로 자동으로 넘어감
     */
    private static final String[] OVERPASS_URLS = {
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter"
    };
    private static final String TAG = "MazeNearby";

    /** 인터넷 요청은 화면(메인) 스레드에서 할 수 없어서 따로 돌리는 일꾼 */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    /** 찾은 매장 하나 */
    public static class Store {
        public final String storeType;   // 앱의 매장 종류 (한국어 저장 값: 편의점 · 돈키호테 · 슈퍼마켓 · 백화점 · 기타)
        public final String original;    // OpenStreetMap 의 매장 이름 (보통 일본어)
        public String name;              // 화면에 보이고 지점명 칸에 채울 이름 (한국어 화면이면 번역한 이름)
        public final int distance;       // 현재 위치에서 거리 (m)

        Store(String storeType, String name, int distance) {
            this.storeType = storeType;
            this.original = name;
            this.name = name;
            this.distance = distance;
        }
    }

    /** 매장을 골랐을 때 */
    public interface OnPicked {
        void picked(Store store);
    }

    /**
     * '현재 위치로 매장 찾기' 버튼을 눌렀을 때
     * @param status 상태 글자 (찾는 중 · 결과 없음 · 오류)
     * @param scroll 목록 칸 (결과가 있을 때만 보임)
     * @param list   목록이 들어갈 곳 (item_branch_row 를 개수만큼)
     * @param isOpen 시트가 아직 열려 있는지 (닫혔으면 결과를 버림)
     */
    public static void find(Activity activity, TextView status, View scroll, ViewGroup list,
                            java.util.function.BooleanSupplier isOpen, OnPicked onPicked) {
        status.setVisibility(View.VISIBLE);
        scroll.setVisibility(View.GONE);

        // 1. 위치 권한
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 7001);
            status.setText(activity.getString(R.string.j_nearby_permission));
            return;
        }

        // 2. 현재 위치
        status.setText(activity.getString(R.string.j_nearby_locating));
        LocationManager lm = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);
        String provider = pickProvider(lm);
        if (provider == null) {
            status.setText(activity.getString(R.string.j_nearby_no_location));
            return;
        }
        try {
            java.util.function.Consumer<android.location.Location> onLocation = location -> {
                if (!isOpen.getAsBoolean()) {
                    return;
                }
                if (location == null) {
                    location = lastKnown(lm);   // 바로 못 받으면 마지막으로 알던 위치라도
                }
                if (location == null) {
                    status.setText(activity.getString(R.string.j_nearby_no_location));
                    return;
                }
                search(activity, location.getLatitude(), location.getLongitude(), status, scroll, list, isOpen, onPicked);
            };
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                // 안드로이드 11 이상: 현재 위치 한 번 받기
                lm.getCurrentLocation(provider, new CancellationSignal(), activity.getMainExecutor(), onLocation::accept);
            } else {
                // 안드로이드 8 ~ 10: 예전 방식 (위치 한 번만 받고 끝)
                lm.requestSingleUpdate(provider, onLocation::accept, android.os.Looper.getMainLooper());
            }
        } catch (SecurityException e) {
            status.setText(activity.getString(R.string.j_nearby_permission));
        }
    }

    /** 시연용 위치: 시부야역 (한국에서 발표하거나 에뮬레이터 위치가 안 바뀔 때) */
    public static final double DEMO_LAT = 35.6595;
    public static final double DEMO_LON = 139.7005;

    /**
     * [시연용] 실제 위치 대신 시부야역 주변에서 찾기 → '현재 위치로 매장 찾기' 버튼을 길게 누르면
     * - 위치 권한 · GPS 없이 바로 검색 (한국에서 시연해도 일본 매장이 나옴)
     */
    public static void findAtDemo(Activity activity, TextView status, View scroll, ViewGroup list,
                                  java.util.function.BooleanSupplier isOpen, OnPicked onPicked) {
        status.setVisibility(View.VISIBLE);
        scroll.setVisibility(View.GONE);
        Log.i(TAG, "시연용 위치(시부야역)로 찾기");
        search(activity, DEMO_LAT, DEMO_LON, status, scroll, list, isOpen, onPicked);
    }

    /** 켜져 있는 위치 제공자: fused(여러 신호를 합친 것) → gps → network 순 */
    private static String pickProvider(LocationManager lm) {
        List<String> all = lm.getAllProviders();
        for (String p : new String[]{LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            if (all.contains(p) && lm.isProviderEnabled(p)) {
                return p;
            }
        }
        return null;
    }

    @SuppressWarnings("MissingPermission")
    private static Location lastKnown(LocationManager lm) {
        try {
            for (String p : lm.getAllProviders()) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null) {
                    return l;
                }
            }
        } catch (SecurityException ignored) {
            // 권한 없음
        }
        return null;
    }

    /** 3 · 4. OpenStreetMap 에서 근처 매장을 찾아 목록으로 */
    private static void search(Activity activity, double lat, double lon, TextView status, View scroll, ViewGroup list,
                               java.util.function.BooleanSupplier isOpen, OnPicked onPicked) {
        status.setText(activity.getString(R.string.j_nearby_searching));
        WORKER.execute(() -> {
            List<Store> stores;
            try {
                stores = query(lat, lon);
            } catch (Exception e) {
                Log.w(TAG, "근처 매장 찾기 실패", e);
                stores = null;
            }
            List<Store> result = stores;
            activity.runOnUiThread(() -> {
                if (!isOpen.getAsBoolean() || activity.isFinishing()) {
                    return;
                }
                if (result == null) {
                    status.setText(activity.getString(R.string.j_nearby_error));
                    return;
                }
                if (result.isEmpty()) {
                    status.setText(activity.getString(R.string.j_nearby_none, RADIUS));
                    return;
                }
                status.setText(activity.getString(R.string.j_nearby_found, result.size())
                        + "\n" + activity.getString(R.string.j_nearby_credit));
                list.removeAllViews();
                // 한국어 화면이면 지점명을 한국어로: 체인 이름은 표로 바로, 나머지는 ML Kit 번역이 끝나는 대로 바꿈
                boolean korean = !"ja".equals(activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                for (Store store : result) {
                    View row = activity.getLayoutInflater().inflate(R.layout.item_branch_row, list, false);
                    TextView nameView = row.findViewById(R.id.tv_branch_name);
                    if (korean) {
                        store.name = StoreNameTranslator.byRule(store.original);
                        TextView sub = row.findViewById(R.id.tv_branch_sub);
                        sub.setText(store.original);   // 원문은 아래에 작게 (간판과 대조용)
                        sub.setVisibility(View.VISIBLE);
                        StoreNameTranslator.translate(store.original, ko -> {
                            store.name = ko;
                            nameView.setText(ko);
                        });
                    }
                    nameView.setText(store.name);
                    ((TextView) row.findViewById(R.id.tv_branch_meta)).setText(
                            activity.getString(R.string.j_nearby_meta, Labels.of(activity, store.storeType), store.distance));
                    row.setOnClickListener(v -> {
                        onPicked.picked(store);
                        scroll.setVisibility(View.GONE);
                        status.setText(activity.getString(R.string.j_nearby_filled, store.name));
                    });
                    list.addView(row);
                }
                scroll.setVisibility(View.VISIBLE);
            });
        });
    }

    /**
     * Overpass API 질문 → 가까운 순 매장 목록 (일꾼 스레드에서 실행)
     * - shop=convenience(편의점) · supermarket(슈퍼) · department_store(백화점) · variety_store/discount(잡화 · 할인점)
     * - 이름이나 브랜드에 '도키호테 / ドン・キホーテ / Don Quijote' 가 들어가면 돈키호테
     */
    private static List<Store> query(double lat, double lon) throws Exception {
        Log.i(TAG, String.format(Locale.US, "현재 위치: %.6f, %.6f", lat, lon));
        Exception last = null;
        // 1. OpenStreetMap 공식 장소 검색(Nominatim)을 먼저 (공개 Overpass 서버들이 자주 고장 · 혼잡)
        try {
            List<Store> found = nominatim(lat, lon);
            if (!found.isEmpty()) {
                return found;
            }
            Log.i(TAG, "Nominatim 결과 0곳 → Overpass 서버로");
        } catch (Exception e) {
            Log.w(TAG, "Nominatim 실패 → Overpass 서버로 (" + e.getMessage() + ")");
            last = e;
        }
        // 2. 그래도 없으면 Overpass 서버들을 차례로 (반경 안 매장을 한 번에 물어볼 수 있음)
        for (String url : OVERPASS_URLS) {
            try {
                List<Store> found = query(url, lat, lon);
                Log.i(TAG, url + " 에서 찾은 매장: " + found.size() + "곳");
                return found;
            } catch (Exception e) {
                Log.w(TAG, "서버 실패, 다음 서버로: " + url + " (" + e.getMessage() + ")");
                last = e;
            }
        }
        if (last == null) {
            return new ArrayList<>();   // Nominatim 이 0곳이라고 답했고 Overpass 는 모두 실패 → 결과 없음
        }
        throw last;
    }

    /**
     * 예비 검색: OpenStreetMap 공식 장소 검색 서버(Nominatim)
     * - Overpass 처럼 '반경 안 전부'는 못 물어봐서, 현재 위치 주변 네모 칸 안에서 매장 종류별로 따로 검색
     *   (편의점 · 슈퍼 · 백화점 · 돈키호테 → 4번 질문, 서버 규칙에 따라 1초 간격)
     * - 결과에서 반경 RADIUS m 안에 있는 것만 남김
     */
    private static List<Store> nominatim(double lat, double lon) throws Exception {
        double dLat = RADIUS / 111000.0;                                   // 위도 1도 ≈ 111km
        double dLon = RADIUS / (111000.0 * Math.cos(Math.toRadians(lat)));
        String viewbox = String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f", lon - dLon, lat + dLat, lon + dLon, lat - dLat);
        // 분류 이름(convenience store)으로만 찾으면 결과가 비는 경우가 있어서, 일본 주요 체인 이름으로도 찾음
        String[][] searches = {
                {"convenience store", "편의점"},
                {"セブン-イレブン", "편의점"},
                {"ローソン", "편의점"},
                {"ファミリーマート", "편의점"},
                {"supermarket", "슈퍼마켓"},
                {"ドン・キホーテ", "돈키호테"}
        };
        List<Store> stores = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean anyOk = false;
        for (int i = 0; i < searches.length; i++) {
            if (i > 0) {
                Thread.sleep(1100);   // Nominatim 이용 규칙: 1초에 1번까지
            }
            // extratags: 지점명(branch) 등 추가 정보, addressdetails: 동네 이름 (지점명이 없을 때 구분용)
            String url = "https://nominatim.openstreetmap.org/search?format=jsonv2&bounded=1&limit=20&extratags=1&addressdetails=1"
                    + "&accept-language=ja&viewbox=" + viewbox + "&q=" + URLEncoder.encode(searches[i][0], "UTF-8");
            String body;
            try {
                body = get(url);
                anyOk = true;
            } catch (Exception e) {
                Log.w(TAG, "Nominatim 실패: " + searches[i][0] + " (" + e.getMessage() + ")");
                continue;
            }
            JSONArray results = new JSONArray(body);
            Log.i(TAG, "Nominatim '" + searches[i][0] + "' 결과 " + results.length() + "개"
                    + (results.length() > 0 ? " (첫 결과: " + results.getJSONObject(0).optString("display_name") + ")" : ""));
            for (int j = 0; j < results.length(); j++) {
                JSONObject r = results.getJSONObject(j);
                String name = r.optString("name");
                if (name.isEmpty()) {
                    // 이름 칸이 비면 전체 주소의 첫 부분 (예: "セブン-イレブン 渋谷店, 道玄坂, ...")
                    String display = r.optString("display_name");
                    name = display.contains(",") ? display.substring(0, display.indexOf(',')).trim() : display;
                }
                JSONObject extra = r.optJSONObject("extratags");
                JSONObject address = r.optJSONObject("address");
                name = withBranch(name, extra == null ? "" : extra.optString("branch"),
                        address == null ? "" : firstNonEmpty(address.optString("quarter"),
                                address.optString("neighbourhood"), address.optString("suburb")));
                double sLat = Double.parseDouble(r.optString("lat", "0"));
                double sLon = Double.parseDouble(r.optString("lon", "0"));
                if (name.isEmpty() || !seen.add(dedupeKey(name, sLat, sLon))) {
                    continue;
                }
                float[] meters = new float[1];
                Location.distanceBetween(lat, lon, sLat, sLon, meters);
                if (meters[0] > RADIUS) {
                    Log.i(TAG, "  반경 밖이라 뺌: " + name + " (" + Math.round(meters[0]) + "m)");
                }
                if (meters[0] <= RADIUS) {
                    String type = searches[i][1];
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (lower.contains("ドン・キホーテ") || lower.contains("don quijote")) {
                        type = "돈키호테";
                    }
                    stores.add(new Store(type, name, Math.round(meters[0])));
                }
            }
        }
        if (!anyOk) {
            throw new IllegalStateException("Nominatim 응답 없음");
        }
        Log.i(TAG, "Nominatim 으로 찾은 매장: " + stores.size() + "곳");
        stores.sort((a, b) -> Integer.compare(a.distance, b.distance));
        return stores.size() > MAX_RESULTS ? new ArrayList<>(stores.subList(0, MAX_RESULTS)) : stores;
    }

    /** 주소에 GET 요청을 보내고 응답 글자를 돌려줌 (200 이 아니면 서버 오류 내용과 함께 예외) */
    private static String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(12000);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "MazeMaze/1.0 (Android student project; https://github.com/wt-Myauu/Maze_Maze)");
        conn.setRequestProperty("Accept", "*/*");
        try {
            int code = conn.getResponseCode();
            InputStream in = code == 200 ? conn.getInputStream() : conn.getErrorStream();
            String text = "";
            if (in != null) {
                try (InputStream stream = in; ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = stream.read(chunk)) > 0) {
                        buf.write(chunk, 0, n);
                    }
                    text = buf.toString("UTF-8");
                }
            }
            if (code != 200) {
                String head = text.length() > 300 ? text.substring(0, 300) : text;
                throw new IllegalStateException("HTTP " + code + " " + head.replaceAll("\\s+", " "));
            }
            return text;
        } finally {
            conn.disconnect();
        }
    }

    /** 서버 한 곳에 질문 */
    private static List<Store> query(String serverUrl, double lat, double lon) throws Exception {
        String ql = String.format(Locale.US,
                "[out:json][timeout:15];"
                        + "nwr[\"shop\"~\"^(convenience|supermarket|department_store|variety_store|discount)$\"](around:%d,%.6f,%.6f);"
                        + "out center 80;",
                RADIUS, lat, lon);
        // 질문을 주소 뒤 ?data= 에 붙여 GET 으로 보냄 (POST 본문은 일부 환경에서 빈 값으로 전달돼
        // 서버가 "Your input contains only whitespace" 오류를 냈음)
        String url = serverUrl + "?data=" + URLEncoder.encode(ql, "UTF-8");
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(8000);   // 한 서버에서 오래 기다리지 않고 다음 서버로
        conn.setRequestMethod("GET");
        // 406(Not Acceptable) 방지:
        // - Accept 를 좁게(application/json) 적으면 서버가 '그 형식으로는 못 준다'며 406 을 낼 수 있어서 아무 형식(*/*)
        // - OpenStreetMap 공개 서버는 누가 보내는지 알 수 있는 User-Agent(앱 이름 + 연락처)를 요구함
        conn.setRequestProperty("User-Agent", "MazeMaze/1.0 (Android student project; https://github.com/wt-Myauu/Maze_Maze)");
        conn.setRequestProperty("Accept", "*/*");
        if (conn.getResponseCode() != 200) {
            int code = conn.getResponseCode();
            String detail = "";
            try (InputStream err = conn.getErrorStream()) {   // 서버가 알려 준 오류 내용 앞부분 (Logcat 확인용)
                if (err != null) {
                    byte[] head = new byte[300];
                    int n = err.read(head);
                    detail = n > 0 ? new String(head, 0, n, StandardCharsets.UTF_8).replaceAll("\\s+", " ") : "";
                }
            } catch (Exception ignored) {
                // 오류 내용은 못 읽어도 괜찮음
            }
            conn.disconnect();
            throw new IllegalStateException("Overpass HTTP " + code + " " + detail);
        }
        String body;
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[8192];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buf.write(chunk, 0, n);
            }
            body = buf.toString("UTF-8");
        } finally {
            conn.disconnect();
        }

        if (body.trim().startsWith("<")) {
            // 200 인데 JSON 이 아니라 오류 안내 페이지(XML/HTML)를 준 경우: 서버 고장 · 바쁨. 안내 글 앞부분을 기록
            String text = body.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
            throw new IllegalStateException("서버 오류 페이지: " + (text.length() > 200 ? text.substring(0, 200) : text));
        }
        JSONArray elements = new JSONObject(body).optJSONArray("elements");
        List<Store> stores = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (elements == null) {
            return stores;
        }
        for (int i = 0; i < elements.length(); i++) {
            JSONObject el = elements.getJSONObject(i);
            JSONObject tags = el.optJSONObject("tags");
            if (tags == null) {
                continue;
            }
            String name = firstNonEmpty(tags.optString("name:ko"), tags.optString("name:ja"), tags.optString("name"));
            name = withBranch(name, firstNonEmpty(tags.optString("branch:ja"), tags.optString("branch")),
                    firstNonEmpty(tags.optString("addr:quarter"), tags.optString("addr:neighbourhood")));
            double sLat = el.has("lat") ? el.getDouble("lat") : el.optJSONObject("center") == null ? lat : el.getJSONObject("center").getDouble("lat");
            double sLon = el.has("lon") ? el.getDouble("lon") : el.optJSONObject("center") == null ? lon : el.getJSONObject("center").getDouble("lon");
            if (name.isEmpty() || !seen.add(dedupeKey(name, sLat, sLon))) {
                continue;   // 이름 없는 매장 · 같은 매장이 점과 건물로 두 번 등록된 경우 빼기
            }
            float[] meters = new float[1];
            Location.distanceBetween(lat, lon, sLat, sLon, meters);
            stores.add(new Store(storeTypeOf(tags, name), name, Math.round(meters[0])));
        }
        stores.sort((a, b) -> Integer.compare(a.distance, b.distance));
        return stores.size() > MAX_RESULTS ? new ArrayList<>(stores.subList(0, MAX_RESULTS)) : stores;
    }

    /** OpenStreetMap 매장 분류 → 앱의 매장 종류 (한국어 저장 값) */
    private static String storeTypeOf(JSONObject tags, String name) {
        String brand = (tags.optString("brand") + " " + tags.optString("brand:en") + " " + name).toLowerCase(Locale.ROOT);
        if (brand.contains("ドン・キホーテ") || brand.contains("ドンキ") || brand.contains("don quijote")
                || brand.contains("donki") || brand.contains("돈키호테")) {
            return "돈키호테";
        }
        switch (tags.optString("shop")) {
            case "convenience":
                return "편의점";
            case "supermarket":
                return "슈퍼마켓";
            case "department_store":
                return "백화점";
            default:
                return "기타";
        }
    }

    /**
     * 매장 이름 + 지점명
     * - OpenStreetMap 은 일본 매장을 name=セブン-イレブン, branch=渋谷道玄坂店 처럼 나눠 저장하는 경우가 많음
     *   → "セブン-イレブン 渋谷道玄坂店"
     * - 지점명이 없으면 동네 이름을 괄호로 붙여 같은 체인끼리 구분 → "セブン-イレブン (道玄坂)"
     */
    private static String withBranch(String name, String branch, String area) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        if (branch != null && !branch.isEmpty() && !name.contains(branch)) {
            return name + " " + branch;
        }
        if ((branch == null || branch.isEmpty()) && area != null && !area.isEmpty() && !name.contains(area)) {
            return name + " (" + area + ")";
        }
        return name;
    }

    /** 중복 판단: 같은 이름이고 100m 안쪽(좌표 소수 셋째 자리)이면 같은 매장으로 봄 */
    private static String dedupeKey(String name, double lat, double lon) {
        return name + "@" + Math.round(lat * 1000) + "," + Math.round(lon * 1000);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }
}
