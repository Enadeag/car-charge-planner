package nl.enadeag.carchargeplanner.android.form

import androidx.lifecycle.SavedStateHandle
import java.time.Duration
import nl.enadeag.carchargeplanner.engine.config.EngineConfig
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting

/**
 * The planning preferences: the margin in %, the grid energy a window may take in kWh and the shortest window in
 * whole minutes, all typed; and the notification's lead, chosen from the engine's `NotifyLeadChoices`. They are
 * choices, never typical values.
 *
 * @param handle where the fields' texts are kept
 * @param numbers how the screen's language writes numbers
 */
class PlanningForm(handle: SavedStateHandle, numbers: NumberText) :
    FieldsForm<PlanningForm.Field>(FormState(handle, "planning", Field.entries), numbers) {

    /**
     * A field of the form.
     *
     * @property setting the engine's name for the setting whose problems it shows
     */
    enum class Field(val setting: ConfigSetting) {
        /** The share of the forecast surplus to count on, in %, which the engine keeps as a share of 1. */
        MARGIN(ConfigSetting.PLANNING_MARGIN),
        /** The grid energy a charge window may take, in kWh. */
        IMPORT_TOLERANCE(ConfigSetting.IMPORT_TOLERANCE),
        /** The shortest charge window, in whole minutes. */
        MINIMUM_WINDOW(ConfigSetting.MINIMUM_WINDOW),
        /** How long before a window the owner is told, in whole minutes, chosen rather than typed. */
        NOTIFY_LEAD(ConfigSetting.NOTIFY_LEAD),
    }

    private companion object {
        const val IMPORT_DECIMALS = 2
    }

    /**
     * The notification's lead chosen now.
     *
     * @return the lead; null when the kept text is no whole number of minutes from 0 up, as only an older version of
     *     the app can leave
     */
    fun lead(): Duration? = state.text(Field.NOTIFY_LEAD).trim().toLongOrNull()?.takeIf { it >= 0 }
        ?.let { Duration.ofMinutes(it) }

    /**
     * Chooses the notification's lead; choosing the one shown changes nothing.
     *
     * @param lead the lead, in whole minutes, 0 or more
     */
    fun choose(lead: Duration) = chosen(Field.NOTIFY_LEAD, lead.toMinutes().toString())

    override fun load(config: EngineConfig) {
        val planning = config.planning()
        state.fill(Field.MARGIN, numbers.write(planning.margin() * 100, 0))
        state.fill(Field.IMPORT_TOLERANCE, numbers.write(planning.importToleranceKwh(), IMPORT_DECIMALS))
        state.fill(Field.MINIMUM_WINDOW, planning.minWindow().toMinutes().toString())
        state.fill(Field.NOTIFY_LEAD, planning.notifyLead().toMinutes().toString())
    }

    override fun readInto(config: EngineConfig, reader: FieldReader<Field>): EngineConfig? {
        val stored = config.planning()
        val margin = reader.number(Field.MARGIN, stored.margin(), 0, scale = 100.0)
        val tolerance = reader.number(Field.IMPORT_TOLERANCE, stored.importToleranceKwh(), IMPORT_DECIMALS)
        val window = reader.minutes(Field.MINIMUM_WINDOW, stored.minWindow(), ConfigSetting.MINIMUM_WINDOW)
        val lead = reader.minutes(Field.NOTIFY_LEAD, stored.notifyLead(), ConfigSetting.NOTIFY_LEAD)
        val planning = reader.records({ setting -> Field.entries.first { it.setting == setting } }) {
            PlanningPreferences(margin, tolerance, window, lead)
        } ?: return null
        return config.withPlanning(planning)
    }

    private fun chosen(field: Field, text: String) {
        if (state.text(field) != text) {
            state.edit(field, text)
        }
    }
}
