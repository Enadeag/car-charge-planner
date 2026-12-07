package nl.enadeag.carchargeplanner.android.form

import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting

/**
 * What a field says is wrong after Next or Save, until the owner edits it: a rule of the engine's records, or what the
 * form itself checks. Each is one text of the screens (#314, #315), which map it in the owner's language.
 */
sealed interface FieldProblem {

    /**
     * The engine refused the value, such as a percentage above 100 or a minimum charge level not below the target.
     *
     * @property rule the rule the value breaks
     */
    data class Refused(val rule: InvalidSetting.Rule) : FieldProblem

    /**
     * The engine refused a number as outside its setting's limit, which the field names.
     *
     * @property limit what the engine allows, in the field's unit
     */
    data class OutOfRange(val limit: Limit) : FieldProblem

    /** The text is not a number: empty, letters, a thousands separator, an exponent, a space or a plus sign. */
    data object NotANumber : FieldProblem

    /** A number with decimals where the field takes a whole number, such as amps or minutes; nothing is rounded. */
    data object NotAWholeNumber : FieldProblem

    /** Exactly three decimals where the field shows fewer, such as "1.000", which reads as a thousands separator. */
    data object ThousandsSeparator : FieldProblem

    /** A whole number below 0 or above 100 where the field takes a level in %, such as the battery level. */
    data object NotFrom0To100 : FieldProblem

    /** A forecast provider's setting that it needs has no value. */
    data object Required : FieldProblem

    /** Not a server address the app may send an API key to: https only, also for a server on this phone. */
    data object ServerAddress : FieldProblem

    /** A value that may hold only the letters A to Z and the digits 0 to 9, such as an API key. */
    data object LettersAndDigits : FieldProblem

    /** A value with a line break or another control character, which must be on one line. */
    data object OneLine : FieldProblem

    /** A drop-down without a choice, such as a new panel array's direction. */
    data object NotChosen : FieldProblem

    /** A distance of an away period that is 0 or above the engine's longest, whole as it may be. */
    data object DistanceOutOfRange : FieldProblem

    /** Set-up's location step without a place chosen; set-up does not go on without one. */
    data object NoPlaceChosen : FieldProblem
}
