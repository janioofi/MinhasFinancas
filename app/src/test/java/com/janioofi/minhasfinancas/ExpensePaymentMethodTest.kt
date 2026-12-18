package com.janioofi.minhasfinancas

import com.janioofi.minhasfinancas.data.ExpensePaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpensePaymentMethodTest {
    @Test
    fun exposesEverySupportedPaymentMethodExactlyOnce() {
        assertEquals(
            listOf(
                ExpensePaymentMethod.PIX,
                ExpensePaymentMethod.DEBIT,
                ExpensePaymentMethod.CREDIT,
                ExpensePaymentMethod.CREDIT_INSTALLMENTS,
                ExpensePaymentMethod.CASH,
                ExpensePaymentMethod.BOLETO
            ),
            ExpensePaymentMethod.options
        )
        assertEquals(ExpensePaymentMethod.options.size, ExpensePaymentMethod.options.toSet().size)
    }

    @Test
    fun hasPortugueseLabelsForEveryPaymentMethodAndUnknownValues() {
        assertEquals("Pix", ExpensePaymentMethod.label(ExpensePaymentMethod.PIX))
        assertEquals("Débito", ExpensePaymentMethod.label(ExpensePaymentMethod.DEBIT))
        assertEquals("Crédito", ExpensePaymentMethod.label(ExpensePaymentMethod.CREDIT))
        assertEquals("Crédito parcelado", ExpensePaymentMethod.label(ExpensePaymentMethod.CREDIT_INSTALLMENTS))
        assertEquals("Dinheiro", ExpensePaymentMethod.label(ExpensePaymentMethod.CASH))
        assertEquals("Boleto", ExpensePaymentMethod.label(ExpensePaymentMethod.BOLETO))
        assertEquals("Não informado", ExpensePaymentMethod.label(ExpensePaymentMethod.UNKNOWN))
        assertEquals("Não informado", ExpensePaymentMethod.label("UNRECOGNIZED"))
        assertTrue(ExpensePaymentMethod.UNKNOWN !in ExpensePaymentMethod.options)
    }
}
