package com.vera_watt

import com.vera_watt.model.Invoice
import com.vera_watt.model.InvoiceStatus
import com.vera_watt.ui.screens.extrairCronoFatura
import com.vera_watt.ui.screens.ordenarAgruparFaturasPorMes
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun ordenaFaturasPorMesCronologicamente() {
        val invNov = Invoice(1, "Novembro 2026", 12.0, 8.9, 2.0, InvoiceStatus.PAID, "20/11/2026")
        val invOut = Invoice(2, "Outubro 2026", 10.0, 8.9, 2.0, InvoiceStatus.PAID, "20/10/2026")
        val invDez1 = Invoice(3, "Semana 03/12 a 09/12/2026", 5.0, 8.9, 1.5, InvoiceStatus.PENDING, "24/12/2026")
        val invDez2 = Invoice(4, "Semana 10/12 a 16/12/2026", 6.0, 8.9, 1.5, InvoiceStatus.PENDING, "24/12/2026")

        val desc = ordenarAgruparFaturasPorMes(listOf(invOut, invDez1, invNov, invDez2), maisRecentes = true)
        assertEquals(listOf(202612, 202611, 202610), desc.keys.toList())
        assertEquals(listOf(4, 3), desc[202612]?.map { it.first.id })

        val asc = ordenarAgruparFaturasPorMes(listOf(invOut, invDez1, invNov, invDez2), maisRecentes = false)
        assertEquals(listOf(202610, 202611, 202612), asc.keys.toList())
        assertEquals(listOf(3, 4), asc[202612]?.map { it.first.id })
    }

    @Test
    fun interpretaMesDasFaturasSemanaisETextuais() {
        val sem = extrairCronoFatura(Invoice(10, "Semana 26/11 a 02/12/2026", 5.0, 8.9, 1.0, InvoiceStatus.PENDING))
        assertEquals("Dezembro 2026", sem.monthLabel)
        assertEquals(20261202, sem.sortKey)
    }
}
