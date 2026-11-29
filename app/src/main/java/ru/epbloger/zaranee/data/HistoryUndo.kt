package ru.epbloger.zaranee.data

/** The same eligibility check is used in the UI and inside the undo transaction. */
internal fun Task.canUndoCompletion(c:Completion):Boolean =
    id==c.taskId && !deleted && revision==c.revision && due==c.nextDue &&
        (c.scheduledMinute==null||c.scheduled==java.time.LocalDate.now().toString()) &&
        (c.goalAmount==null||goalTarget!=null&&c.goalLabel==goalLabel&&c.goalPeriodUnit==unit&&c.scheduled==goalPeriod(java.time.LocalDate.now()).end.toString()) &&
        checklist==c.checklist && assetId==c.assetId

/** A generated follow-up can only be removed before the user modifies it. */
internal fun Task.isPristineFollowUp():Boolean =
    revision==0L && occurrence==0L && !deleted && !closed && !paused

internal fun Task.canUndoWithFollowUp(c:Completion,follow:Task?):Boolean =
    canUndoCompletion(c) && (c.createdFollowUpId==null ||
        (follow?.id==c.createdFollowUpId && follow?.isPristineFollowUp()==true))
