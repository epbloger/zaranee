package ru.epbloger.zaranee.domain

/** Validation shared by the compact asset editor and its expanded fields. */
object AssetDraft {
    fun titleValid(title: String): Boolean = title.isNotBlank() && title.length <= 200

    fun detailsValid(model: String, serial: String, notes: String, cost: String, bought: String?, warranty: String?): Boolean =
        model.length <= 200 && serial.length <= 200 && notes.length <= 2000 &&
            (cost.isBlank() || Money.parse(cost) != null) &&
            runCatching {
                DataBounds.optional(bought)
                DataBounds.optional(warranty)
                bought == null || warranty == null || bought <= warranty
            }.getOrDefault(false)

    fun counterValid(unit: String, reading: String): Boolean =
        unit.length <= 40 && if (unit.isBlank()) reading.isBlank()
        else reading.toLongOrNull()?.let { it >= 0 } == true
}
