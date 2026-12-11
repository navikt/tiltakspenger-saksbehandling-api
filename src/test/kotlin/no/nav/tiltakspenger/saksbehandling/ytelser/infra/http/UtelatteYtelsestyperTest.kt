package no.nav.tiltakspenger.saksbehandling.ytelser.infra.http

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.saksbehandling.ytelser.domene.Ytelsetype
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.sokosUtbetaldata.response.henteteYtelsestyperSokosUtbetaldata
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.sokosUtbetaldata.response.sokosTilYtelsetype
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.sokosUtbetaldata.response.utelatteYtelsestyper
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.henteteYtelsestyperUngSak
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.ungSak.response.ungSakTilYtelsetype
import org.junit.jupiter.api.Test

class UtelatteYtelsestyperTest {
    private val typerSomHentes = henteteYtelsestyperSokosUtbetaldata

    @Test
    fun `alle typene kommer fra sokos-utbetaldata eller ung-sak, så en ny type ikke glemmes`() {
        val fraSokos = henteteYtelsestyperSokosUtbetaldata.map { it.sokosTilYtelsetype() }.toSet()
        val fraUngSak = henteteYtelsestyperUngSak.map { it.ungSakTilYtelsetype() }.toSet()

        fraSokos + fraUngSak shouldBe Ytelsetype.entries.toSet()
    }

    @Test
    fun `begge stavemåtene av Statens pensjonskasse gir SPK`() {
        "Statens pensjonskasse".sokosTilYtelsetype() shouldBe Ytelsetype.SPK
        "Statens pensjonkasse".sokosTilYtelsetype() shouldBe Ytelsetype.SPK
    }

    // Fellestesten består selv om vi fjerner koblingen i Sokos, fordi ung-sak også dekker ungdomsprogramytelsen.
    @Test
    fun `Ungdomsprogram ytelse fra sokos-utbetaldata gir UNGDOMSPROGRAMYTELSE`() {
        "Ungdomsprogram ytelse".sokosTilYtelsetype() shouldBe Ytelsetype.UNGDOMSPROGRAMYTELSE
    }

    @Test
    fun `en type hentes eller er utelatt, aldri begge`() {
        typerSomHentes.filter { it in utelatteYtelsestyper }.shouldBeEmpty()
    }

    @Test
    fun `typer som fratar rett hentes`() {
        typerSomHentes shouldContainAll listOf("Omsorgspenger", "Opplæringspenger", "Svangerskapspenger")
        utelatteYtelsestyper shouldNotContainAnyOf listOf("Omsorgspenger", "Opplæringspenger", "Svangerskapspenger")
    }

    @Test
    fun `barnepensjon og utdanningsstønad påvirker ikke tiltakspenger`() {
        typerSomHentes shouldNotContainAnyOf listOf("Barnepensjon", "Utdanningsstønad")
        utelatteYtelsestyper shouldContainAll listOf("Barnepensjon", "Utdanningsstønad")
    }
}
