package nl.enadeag.carchargeplanner.engine.forecast;

import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether each provider gave a forecast the last time it was asked, so that a provider that starts failing, and one
 * that answers again, is logged once rather than at every planning round; and why it failed when it was last asked
 * with the saved settings, so a stale forecast can tell why. The reason logged is the one the owner sees, which
 * never holds a secret setting or the request's address. It lives in this process only. Safe for several threads,
 * as long as one provider is asked by one thread at a time, as the forecast service does.
 */
final class ProviderHealth {

    private static final Logger LOG = LoggerFactory.getLogger(ProviderHealth.class);

    private final Map<ProviderId, Boolean> answering = new ConcurrentHashMap<>();
    private final Map<ProviderId, String> failedBecause = new ConcurrentHashMap<>();

    ProviderHealth() {
    }

    /**
     * The provider gave a forecast; logged when it is the first one, or the first after a failure.
     *
     * @param info the provider that answered: its id is what is remembered, its name what is logged
     * @param saved true when it was asked with the saved settings, which forgets why it failed before
     */
    void recordAnswer(ProviderInfo info, boolean saved) {
        if (saved) {
            failedBecause.remove(info.id());
        }
        var before = answering.put(info.id(), true);
        if (before == null) {
            LOG.info(info.name() + " gives forecasts");
        } else if (!before) {
            LOG.info(info.name() + " gives forecasts again");
        }
    }

    /**
     * The provider gave no forecast; logged when it gave one before, or was not asked yet.
     *
     * @param info the provider that failed: its id is what is remembered, its name what is logged
     * @param reason why, in the words the owner is told after the provider's name
     * @param saved true when it was asked with the saved settings, so the reason is kept for {@link #failedBecause}
     */
    void recordFailure(ProviderInfo info, String reason, boolean saved) {
        if (saved) {
            failedBecause.put(info.id(), info.name() + ": " + reason);
        }
        var before = answering.put(info.id(), false);
        if (before == null || before) {
            LOG.warn(info.name() + " gives no forecast: " + reason);
        }
    }

    /** The settings changed: a reason kept from before may no longer be why. */
    void forgetReasons() {
        failedBecause.clear();
    }

    /**
     * Why the provider failed when it was last asked with the saved settings in this process, starting with its
     * name; empty when it answered since, or did not fail in this process.
     */
    Optional<String> failedBecause(ProviderId id) {
        return Optional.ofNullable(failedBecause.get(id));
    }
}
