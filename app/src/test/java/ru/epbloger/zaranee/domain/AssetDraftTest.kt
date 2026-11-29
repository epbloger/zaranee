package ru.epbloger.zaranee.domain

import org.junit.Assert.*
import org.junit.Test

class AssetDraftTest {
    @Test fun optionalFieldsRespectBoundaries() {
        assertFalse(AssetDraft.titleValid(" "))
        assertTrue(AssetDraft.titleValid("a".repeat(200)))
        assertFalse(AssetDraft.titleValid("a".repeat(201)))
        assertTrue(AssetDraft.detailsValid("","","","",null,null))
        assertTrue(AssetDraft.detailsValid("a".repeat(200),"a".repeat(200),"a".repeat(2000),"9999999999,99","1900-01-01","9999-12-31"))
        assertFalse(AssetDraft.detailsValid("","","","10000000000",null,null))
        assertFalse(AssetDraft.detailsValid("","","","","2024-03-01","2024-02-29"))
        assertFalse(AssetDraft.detailsValid("","","","","2023-02-29",null))
        assertTrue(AssetDraft.counterValid("",""))
        assertFalse(AssetDraft.counterValid("","0"))
        assertFalse(AssetDraft.counterValid("км",""))
        assertTrue(AssetDraft.counterValid("км","0"))
        assertTrue(AssetDraft.counterValid("км",Long.MAX_VALUE.toString()))
        assertFalse(AssetDraft.counterValid("км","9223372036854775808"))
        assertFalse(AssetDraft.counterValid("км","-1"))
    }
}
