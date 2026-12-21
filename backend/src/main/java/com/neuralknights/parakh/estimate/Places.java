package com.neuralknights.parakh.estimate;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Cities we know: coordinates and city tier (1 metro, 2 large city, 3 town). Our data covers
 * Bhopal (tier 2), Vidisha and Sehore (tier 3); tier 1 estimates are extrapolated and say so.
 */
public final class Places {

    public record Place(String name, double lat, double lng, int tier) {}

    private static final Map<String, Place> BY_NAME = new HashMap<>();

    private static void add(String name, double lat, double lng, int tier, String... aliases) {
        Place p = new Place(name, lat, lng, tier);
        BY_NAME.put(key(name), p);
        for (String a : aliases) BY_NAME.put(key(a), p);
    }

    static {
        add("Bhopal", 23.2599, 77.4126, 2, "भोपाल");
        add("Vidisha", 23.5251, 77.8081, 3, "विदिशा");
        add("Sehore", 23.2032, 77.0844, 3, "सीहोर");
        add("Raisen", 23.3327, 77.7824, 3, "रायसेन");
        add("Narmadapuram", 22.7440, 77.7370, 3, "Hoshangabad", "नर्मदापुरम", "होशंगाबाद");
        add("Sagar", 23.8388, 78.7378, 3, "सागर");
        add("Guna", 24.6476, 77.3113, 3, "गुना");
        add("Rajgarh", 24.0073, 76.7290, 3, "राजगढ़");
        add("Ashoknagar", 24.5767, 77.7300, 3, "अशोकनगर");
        add("Betul", 21.9050, 77.8960, 3, "बैतूल");
        add("Shajapur", 23.4273, 76.2730, 3, "शाजापुर");
        add("Dewas", 22.9676, 76.0534, 3, "देवास");
        add("Harda", 22.3442, 77.0954, 3, "हरदा");
        add("Indore", 22.7196, 75.8577, 2, "इंदौर");
        add("Jabalpur", 23.1815, 79.9864, 2, "जबलपुर");
        add("Gwalior", 26.2183, 78.1828, 2, "ग्वालियर");
        add("Ujjain", 23.1765, 75.7885, 2, "उज्जैन");
        add("Delhi", 28.6139, 77.2090, 1, "New Delhi", "दिल्ली");
        add("Mumbai", 19.0760, 72.8777, 1, "मुंबई");
        add("Bengaluru", 12.9716, 77.5946, 1, "Bangalore", "बेंगलुरु");
        add("Chennai", 13.0827, 80.2707, 1, "चेन्नई");
        add("Kolkata", 22.5726, 88.3639, 1, "कोलकाता");
        add("Hyderabad", 17.3850, 78.4867, 1, "हैदराबाद");
        add("Pune", 18.5204, 73.8567, 1, "पुणे");
        add("Ahmedabad", 23.0225, 72.5714, 1, "अहमदाबाद");
    }

    private Places() {}

    private static String key(String v) {
        return v.trim().toLowerCase(Locale.ROOT).replace(" ", "");
    }

    public static Optional<Place> find(String city) {
        if (city == null || city.isBlank()) return Optional.empty();
        return Optional.ofNullable(BY_NAME.get(key(city)));
    }

    /** Unknown towns are treated as tier 3, the most common case for our users. */
    public static int tier(String city) {
        return find(city).map(Place::tier).orElse(3);
    }

    /** Road distance is roughly 1.3 times the straight-line distance. */
    public static int roadKm(double lat1, double lng1, double lat2, double lng2) {
        double straight = com.neuralknights.parakh.common.GeoUtils.distanceKm(lat1, lng1, lat2, lng2);
        return (int) Math.round(straight * 1.3);
    }
}
