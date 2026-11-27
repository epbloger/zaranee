import ru.epbloger.zaranee.domain.*
import java.time.LocalDate
fun d(s:String)=LocalDate.parse(s)
fun main() {
    var passed=0
    fun test(name:String, body:()->Unit) { body(); passed++; println("PASS "+name) }
    test("relative late") { val r=Rule(Mode.RELATIVE,d("2026-12-01"),7); check(Schedule.next(r,r.anchor,d("2026-12-04"))==d("2026-12-11")) }
    test("relative early") { val r=Rule(Mode.RELATIVE,d("2026-12-01"),7); check(Schedule.next(r,r.anchor,d("2026-11-29"))==d("2026-12-06")) }
    test("fixed late") { val r=Rule(Mode.FIXED,d("2026-12-01"),7); check(Schedule.next(r,r.anchor,d("2026-12-04"))==d("2026-12-08")) }
    test("fixed early") { val r=Rule(Mode.FIXED,d("2026-12-01"),7); check(Schedule.next(r,r.anchor,d("2026-11-29"))==d("2026-12-08")) }
    test("missed multiple") { val r=Rule(Mode.FIXED,d("2026-12-01"),7); check(Schedule.next(r,r.anchor,d("2026-12-22"))==d("2026-12-29")) }
    test("month 31 clamp and restore") { val r=Rule(Mode.MONTH_DAY,d("2027-01-31")); check(Schedule.next(r,r.anchor,r.anchor)==d("2027-02-28")); check(Schedule.next(r,d("2027-02-28"),d("2027-02-28"))==d("2027-03-31")) }
    test("leap year restore") { val r=Rule(Mode.YEARLY,d("2024-02-29")); check(Schedule.fixedAfter(r,d("2024-02-29"))==d("2025-02-28")); check(Schedule.fixedAfter(r,d("2027-03-01"))==d("2028-02-29")) }
    test("weekday") { val r=Rule(Mode.WEEKDAYS,d("2026-11-28"),weekdays=setOf(1,4)); check(Schedule.first(r)==d("2026-11-30")); check(Schedule.next(r,d("2026-11-30"),d("2026-11-30"))==d("2026-12-03")) }
    test("once") { val r=Rule(Mode.ONCE,d("2026-12-01")); check(Schedule.next(r,r.anchor,r.anchor)==null) }
    test("unscheduled") { val r=Rule(Mode.UNSCHEDULED,d("2026-12-01")); check(Schedule.first(r)==null) }
    test("skip") { val r=Rule(Mode.RELATIVE,d("2026-12-01"),7); check(Schedule.skip(r,r.anchor)==d("2026-12-08")) }
    test("combined date") { check(serviceStatus(d("2026-12-01"),d("2026-12-01"),100,CounterRule(100,1000)).due) }
    test("combined counter") { check(serviceStatus(d("2026-12-01"),d("2026-12-02"),1100,CounterRule(100,1000)).due) }
    test("combined not due") { check(!serviceStatus(d("2026-12-01"),d("2026-12-02"),1099,CounterRule(100,1000)).due) }
    test("free time") { check(selectTasks(5,listOf(Candidate("a",10,100),Candidate("b",3,90),Candidate("c",2,80))).map{it.id}==listOf("b","c")) }
    test("invalid interval") { check(runCatching{Rule(Mode.FIXED,d("2026-12-01"),0)}.isFailure) }
    println(passed.toString()+" tests passed")
}
