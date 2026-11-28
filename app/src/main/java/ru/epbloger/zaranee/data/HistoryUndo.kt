package ru.epbloger.zaranee.data

/** The same eligibility check is used in the UI and inside the undo transaction. */
internal fun Task.canUndoCompletion(c:Completion):Boolean =
    id==c.taskId && !deleted && revision==c.revision && due==c.nextDue &&
        checklist==c.checklist && assetId==c.assetId
