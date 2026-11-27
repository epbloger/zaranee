package ru.epbloger.zaranee.domain
import org.junit.Assert.*
import org.junit.Test
class MoneyTest{
    @Test fun parsesExactKopecks(){assertEquals(25050L,Money.parse("250,50"));assertEquals(1L,Money.parse("0.01"));assertEquals(100L,Money.parse("1"));assertNull(Money.parse("1.001"));assertNull(Money.parse("-5"));assertNull(Money.parse("1e3"))}
}
