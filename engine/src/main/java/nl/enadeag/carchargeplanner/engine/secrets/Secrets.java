package nl.enadeag.carchargeplanner.engine.secrets;

import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The providers' secret settings, such as API keys. Empty values are left out.
 *
 * @param byProvider per provider, setting name to value
 */
public record Secrets(Map<ProviderId, Map<String, String>> byProvider) {

    /** No secret settings at all. */
    public static final Secrets NONE = new Secrets(Map.of());

    /** What a setting name looks like, so an entry's name in the keychain can be split up again and written safely. */
    private static final Pattern NAME = Pattern.compile("[a-z0-9][a-z0-9_-]*");

    /** Leaves out empty values and providers without any, and copies the rest. */
    public Secrets {
        var kept = new LinkedHashMap<ProviderId, Map<String, String>>();
        byProvider.forEach((id, values) -> {
            var filled = new LinkedHashMap<>(values);
            filled.values().removeIf(String::isEmpty);
            if (!filled.isEmpty()) {
                kept.put(id, Map.copyOf(filled));
            }
        });
        byProvider = Map.copyOf(kept);
    }

    /**
     * One provider's secret settings.
     *
     * @param providerId the provider whose settings are wanted; it need not have any
     * @return its settings, empty when it has none
     */
    public Map<String, String> of(ProviderId providerId) {
        return byProvider.getOrDefault(providerId, Map.of());
    }

    /**
     * Every secret value of every provider, to keep out of what is shown or logged.
     *
     * @return the values, in no particular order; none is empty
     */
    public List<String> values() {
        return byProvider.values().stream().flatMap(values -> values.values().stream()).toList();
    }

    static boolean isSettingName(String name) {
        return NAME.matcher(name).matches();
    }

    /**
     * Refuses setting names that could not be split up again from an entry's name or written safely; provider ids
     * always can.
     *
     * @throws SecretsProblem when a setting name has characters that are not allowed
     */
    void checkNames() throws SecretsProblem {
        for (var values : byProvider.values()) {
            if (!values.keySet().stream().allMatch(Secrets::isSettingName)) {
                throw new SecretsProblem("A setting name has characters that are not allowed");
            }
        }
    }
}
