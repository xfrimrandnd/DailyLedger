package com.dailyledger.core

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReportsTest {
    private val bank = AccountRef(AccountKind.BANK, 1)
    private val bank2 = AccountRef(AccountKind.BANK, 2)
    private val card = AccountRef(AccountKind.CREDIT_CARD, 1)
    private fun record(id: Long, date: String, type: TransactionType, p: List<Posting>) =
        Record(id, type, LocalDate.parse(date), p.filter { it.amount > 0 }.sumOf { it.amount }, p)

    private val records = listOf(
        record(1, "2026-01-05", TransactionType.INCOME, Postings.income(bank, 3, 50_000)),
        record(2, "2026-01-31", TransactionType.EXPENSE, Postings.expense(card, 7, 4_000)),
        record(3, "2026-02-01", TransactionType.CARD_PAYMENT, Postings.cardPayment(bank, card, 4_000)),
        record(4, "2026-02-02", TransactionType.TRANSFER, Postings.transfer(bank, bank2, 1_000)),
    )

    @Test fun monthlyTotalsSkipPaymentsAndTransfers() {
        val months = Reports.monthly(records, 2026)
        assertEquals(50_000L to 4_000L, months[0])
        assertEquals(0L to 0L, months[1])
    }

    @Test fun categoriesAndHistory() {
        assertEquals(mapOf(3L to 50_000L), Reports.byCategory(records, AccountKind.INCOME))
        assertEquals(mapOf(7L to 4_000L), Reports.byCategory(records, AccountKind.EXPENSE))
        assertEquals(46_000L, Reports.netWorthByMonth(records, 2026)[0])
        assertEquals(46_000L, Reports.balancesAsOf(records, LocalDate.parse("2026-12-31")).availableMoney)
    }

    @Test fun monthEndDates() {
        assertEquals(LocalDate.parse("2026-02-28"), Dates.dayIn(YearMonth.of(2026, 2), 31))
        assertEquals(LocalDate.parse("2027-01-05"), Dates.nextMonthly(5, LocalDate.parse("2026-12-31")))
    }

    @Test fun csvEscaping() {
        assertEquals("\"a,b\",\"say \"\"hi\"\"\",'=1+1,-5.00\r\n", Csv.write(listOf(listOf("a,b", "say \"hi\"", "=1+1", "-5.00"))))
    }

    @Test fun backupRoundTripAndTampering() {
        val data = "ledger ৳".toByteArray()
        val file = BackupCrypto.encrypt(data, "secret-pass")
        assertArrayEquals(data, BackupCrypto.decrypt(file, "secret-pass"))
        assertThrows(Exception::class.java) { BackupCrypto.decrypt(file, "wrong") }
        file[file.size - 1] = (file[file.size - 1] + 1).toByte()
        assertThrows(Exception::class.java) { BackupCrypto.decrypt(file, "secret-pass") }
    }
}
