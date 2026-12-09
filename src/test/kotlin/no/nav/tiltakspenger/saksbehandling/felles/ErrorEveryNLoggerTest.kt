package no.nav.tiltakspenger.saksbehandling.felles

import io.github.oshai.kotlinlogging.Level
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.saksbehandling.common.Loggfanger
import org.junit.jupiter.api.Test

class ErrorEveryNLoggerTest {

    @Test
    fun `Skal logge selve meldingen på default-nivå uten throwable`() {
        val loggfanger = Loggfanger("ErrorEveryNLoggerTest")

        ErrorEveryNLogger(loggfanger, 3).log { "melding uten throwable" }

        val linje = loggfanger.logglinjer.single()
        linje.nivå shouldBe Level.WARN
        linje.melding shouldBe "melding uten throwable"
        linje.feil shouldBe null
    }

    @Test
    fun `Skal logge selve meldingen og årsaken på default-nivå med throwable`() {
        val loggfanger = Loggfanger("ErrorEveryNLoggerTest")
        val feil = RuntimeException("boom")

        ErrorEveryNLogger(loggfanger, 3).log(feil) { "melding med throwable" }

        val linje = loggfanger.logglinjer.single()
        linje.nivå shouldBe Level.WARN
        linje.melding shouldBe "melding med throwable"
        linje.feil shouldBe feil
    }

    @Test
    fun `Skal logge hvert tredje kall som error`() {
        val loggfanger = Loggfanger("ErrorEveryNLoggerTest")

        val errorEveryNLogger = ErrorEveryNLogger(loggfanger, 3)

        repeat(2) {
            errorEveryNLogger.log { "logger noe" }
        }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 0
        loggfanger.linjerPå(Level.WARN).size shouldBe 2

        errorEveryNLogger.log { "oh noes" }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 1
        loggfanger.linjerPå(Level.WARN).size shouldBe 2

        repeat(10) {
            errorEveryNLogger.log { "logger mer" }
        }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 4
        loggfanger.linjerPå(Level.WARN).size shouldBe 9
    }

    @Test
    fun `Skal resette teller`() {
        val loggfanger = Loggfanger("ErrorEveryNLoggerTest")

        val errorEveryNLogger = ErrorEveryNLogger(loggfanger, 3)

        repeat(2) {
            errorEveryNLogger.log { "logger noe" }
        }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 0
        loggfanger.linjerPå(Level.WARN).size shouldBe 2

        errorEveryNLogger.reset()

        errorEveryNLogger.log { "oh noes" }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 0
        loggfanger.linjerPå(Level.WARN).size shouldBe 3

        repeat(10) {
            errorEveryNLogger.log { "logger mer" }
        }

        loggfanger.linjerPå(Level.ERROR).size shouldBe 3
        loggfanger.linjerPå(Level.WARN).size shouldBe 10
    }
}
