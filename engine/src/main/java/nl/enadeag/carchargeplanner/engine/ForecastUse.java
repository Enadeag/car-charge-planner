package nl.enadeag.carchargeplanner.engine;

/** Where a planning round may get its forecast from. */
public enum ForecastUse {

    /** From the stored forecast or a provider, as the forecast service's rules allow. */
    ASK_PROVIDERS,

    /**
     * From a provider at once, as the owner asked to refresh: as {@link #ASK_PROVIDERS}, but a provider is asked also
     * before its minimum refresh interval has passed, and after a failure without its wait; never during its
     * cool-down, which is the provider's word.
     */
    REFRESH,

    /**
     * From the stored forecast only: no provider is asked, so the network is not used, and no API key is read, such as
     * for a round at a moment the device woke for.
     */
    STORED_ONLY
}
