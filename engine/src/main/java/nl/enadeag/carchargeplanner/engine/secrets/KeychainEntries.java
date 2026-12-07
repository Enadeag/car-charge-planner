package nl.enadeag.carchargeplanner.engine.secrets;

import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.store.StoredJson;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import tools.jackson.core.JacksonException;

/**
 * The secrets as keychain entries: one per value, named {@code forecast/<provider>/<name>} after the setting, so other
 * integrations can add their own prefix. A keychain cannot list its entries, so one more entry, {@code index}, holds
 * the names as a JSON list. It is in the keychain, not the config, so that names and values cannot get out of step
 * when the config is copied or deleted; it holds no values.
 */
final class KeychainEntries {

    /** The index could be read, but is not a list of the engine's names. */
    static final class DamagedIndex extends KeychainException {

        private static final long serialVersionUID = 1L;

        DamagedIndex() {
            super(Kind.REFUSED, "the keychain's index of names is damaged");
        }
    }

    static final String INDEX = "index";
    private static final String PREFIX = "forecast/";

    private final Keychain keychain;

    KeychainEntries(Keychain keychain) {
        this.keychain = keychain;
    }

    /**
     * @return the names the index lists, such as "forecast/open-meteo/api_key"; none when there is no index
     * @throws DamagedIndex when the index is not a list of the engine's names
     * @throws KeychainException when the keychain fails
     */
    List<String> index() throws KeychainException {
        var text = keychain.read(INDEX);
        if (text.isEmpty()) {
            return List.of();
        }
        try {
            var stored = StoredJson.parse(text.get());
            if (!stored.isArray()) {
                throw new DamagedIndex();
            }
            var names = new TreeSet<String>();
            for (var name : stored.values()) {
                if (!name.isString() || !isEntryName(name.stringValue())) {
                    throw new DamagedIndex();
                }
                names.add(name.stringValue());
            }
            return List.copyOf(names);
        } catch (JacksonException ignored) {
            throw new DamagedIndex();
        }
    }

    /**
     * @param names the entries to read, as the index lists them
     * @return their values
     * @throws KeychainException when the keychain fails, also for one entry
     */
    Secrets read(List<String> names) throws KeychainException {
        var byProvider = new HashMap<ProviderId, Map<String, String>>();
        for (var name : names) {
            var parts = name.substring(PREFIX.length()).split("/", 2);
            var values = byProvider.computeIfAbsent(new ProviderId(parts[0]), ignored -> new HashMap<>());
            keychain.read(name).ifPresent(value -> values.put(parts[1], value));
        }
        return new Secrets(byProvider);
    }

    /**
     * Writes the entered values, each read back, then the index, then deletes the removed entries, so a write that
     * fails part of the way never removes an entry the index lists. Unless it writes exactly, an entry it neither
     * enters nor removes is not touched, also one the keychain cannot read.
     *
     * @param listed what the index listed before
     * @param exactly true to remove every listed entry that is not entered too, so the keychain holds exactly the
     *     entered values
     * @throws KeychainException when the keychain fails or does not keep a value
     */
    void write(List<String> listed, KeyChanges changes, boolean exactly) throws KeychainException {
        var names = new TreeSet<>(listed);
        var removed = new TreeSet<String>();
        changes.removed().forEach((id, settings) -> settings.forEach(name -> removed.add(entryName(id, name))));
        if (exactly) {
            removed.addAll(listed);
            changes.entered().byProvider().forEach((id, values) ->
                    values.keySet().forEach(name -> removed.remove(entryName(id, name))));
        }
        for (var provider : changes.entered().byProvider().entrySet()) {
            for (var value : provider.getValue().entrySet()) {
                var name = entryName(provider.getKey(), value.getKey());
                writeAndCheck(name, value.getValue());
                names.add(name);
            }
        }
        names.removeAll(removed);
        var index = StoredJson.array();
        names.forEach(index::add);
        writeAndCheck(INDEX, StoredJson.compact(index));
        for (var name : removed) {
            keychain.delete(name);
        }
    }

    private static String entryName(ProviderId id, String setting) {
        return PREFIX + id.value() + "/" + setting;
    }

    private void writeAndCheck(String name, String value) throws KeychainException {
        keychain.write(name, value);
        if (keychain.read(name).filter(value::equals).isEmpty()) {
            throw new KeychainException(KeychainException.Kind.REFUSED,
                    "the keychain did not keep a value that was written to it");
        }
    }

    private static boolean isEntryName(String name) {
        if (name == null || !name.startsWith(PREFIX)) {
            return false;
        }
        var end = name.indexOf('/', PREFIX.length());
        return end > 0 && ProviderId.isValid(name.substring(PREFIX.length(), end))
                && Secrets.isSettingName(name.substring(end + 1));
    }
}
