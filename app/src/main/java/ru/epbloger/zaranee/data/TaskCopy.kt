package ru.epbloger.zaranee.data

import ru.epbloger.zaranee.domain.DataBounds
import ru.epbloger.zaranee.domain.Mode
import java.time.LocalDate

/** Copy settings without inheriting completion state, identity, or counter history. */
internal fun Task.copyForNewTask(newId:String,today:LocalDate,reading:Long?):Task {
    require(newId!=id && newId.isNotBlank() && newId.length<=128 && !deleted)
    DataBounds.date(today)
    val suffix=" (копия)"
    val baseline=counterStep?.let{step->requireNotNull(reading).also{DataBounds.counter(it,step)}}
    if(closed)require(mode==Mode.ONCE.name&&due==null&&counterStep==null)
    val newAnchor=if(closed||specialSchedule())today.toString() else anchor
    val seed=copy(anchor=newAnchor)
    return copy(id=newId,title=title.take(200-suffix.length)+suffix,
        anchor=newAnchor,
        due=if(closed)today.toString() else if(specialSchedule())seed.firstDate(today) else due,
        originalDue=if(closed)null else originalDue,
        revision=0,occurrence=0,deleted=false,closed=false,paused=false,checkedMask=0,counterBase=baseline)
}
