package net.ucucraft.items.shimmer;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

/**
 * Asks the Countries plugin about eras, claims and leaders by name, so Items builds without it. Without
 * Countries every era counts as reached and no land as claimed.
 */
public final class Eras {

    private Eras() {
    }

    private static Object api() {
        for (Class<?> service : Bukkit.getServicesManager().getKnownServices()) {
            if (service.getName().equals("com.ucucraft.countries.api.CountriesAPI")) {
                return Bukkit.getServicesManager().load(service);
            }
        }
        return null;
    }

    private static Object call(Object api, String name, Class<?> type, Object argument) throws ReflectiveOperationException {
        Method method = Class.forName("com.ucucraft.countries.api.CountriesAPI", false, api.getClass().getClassLoader())
                .getMethod(name, type);
        return method.invoke(api, argument);
    }

    /** Whether the player's country has reached the era. Nobody's citizen counts as the first era. */
    static boolean reached(Player player, String era) {
        Object api = api();
        if (api == null || era == null || era.isBlank()) return true;
        try {
            int needed = (int) call(api, "eraIndexOf", String.class, era);
            if (needed <= 0) return true;
            Optional<?> country = (Optional<?>) call(api, "getCountryOf", UUID.class, player.getUniqueId());
            if (country.isEmpty()) return false;
            Object view = country.get();
            Method index = Class.forName("com.ucucraft.countries.api.CountryView", false, api.getClass().getClassLoader())
                    .getMethod("eraIndex");
            return (int) index.invoke(view) >= needed;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** The era's display name as MiniMessage, else its id. */
    static String display(String era) {
        Object api = api();
        try {
            Object text = api == null ? null : call(api, "eraDisplayOf", String.class, era);
            return text == null ? era : text.toString();
        } catch (ReflectiveOperationException e) {
            return era;
        }
    }

    /** Whether the player leads a country. Without Countries there is nobody to ask, so everyone may. */
    public static boolean leads(Player player) {
        Object api = api();
        if (api == null) return true;
        try {
            Optional<?> country = (Optional<?>) call(api, "getCountryOf", UUID.class, player.getUniqueId());
            if (country.isEmpty()) return false;
            Method leader = Class.forName("com.ucucraft.countries.api.CountryView", false, api.getClass().getClassLoader())
                    .getMethod("leader");
            return player.getUniqueId().equals(leader.invoke(country.get()));
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    static boolean claimed(Location location) {
        Object api = api();
        try {
            return api != null && ((Optional<?>) call(api, "getCountryAt", Location.class, location)).isPresent();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
