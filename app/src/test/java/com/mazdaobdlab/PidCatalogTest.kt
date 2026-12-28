package com.mazdaobdlab

import org.junit.Assert.*
import org.junit.Test

class PidCatalogTest {
    @Test fun observedCatalogCoverage() {
        val ids = "01 02 04 05 0B 0C 0D 0F 11 1C 1F 21 23 2F 30 31 33 3C 41 42 43 45 46 49 4A 4C 4D 4E 51 5C 5D 5E 61 62 63 65 66 67 68 69 6B 6C 6D 6F 70 71 73 77 78 7A 7F 83 87 8B 8C 8E 92 9D 9E A1 A2 A4".split(" ").map { it.toInt(16) }.toSet()
        assertEquals(ids, PidCatalog.entries.keys)
        assertEquals(9, PidCatalog.categories(ids).size)
        assertEquals(ids.sorted(), PidCatalog.filter(ids, PidCatalog.ALL))
        assertEquals(11, PidCatalog.filter(ids, "DPF, EGR ed emissioni").size)
    }
    @Test fun unknownPidRemainsVisible() {
        assertEquals(listOf(255), PidCatalog.filter(setOf(4,255), PidCatalog.UNKNOWN))
        assertEquals(listOf(4,255), PidCatalog.filter(setOf(4,255), PidCatalog.ALL))
    }
}
