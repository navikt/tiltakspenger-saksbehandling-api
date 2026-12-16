package no.nav.tiltakspenger.saksbehandling.ytelser

import arrow.core.nonEmptyListOf
import io.kotest.assertions.json.shouldEqualJson
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.april
import no.nav.tiltakspenger.libs.dato.august
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.dato.juli
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.dato.mars
import no.nav.tiltakspenger.libs.dato.oktober
import no.nav.tiltakspenger.libs.dato.september
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.hentYtelserJson
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterSaksopplysningerForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadsbehandlingUnderBehandling
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.SokosUtbetaldataFakeClient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UngSakFakeKlient
import no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.UtbetalingDtoTestEx
import org.json.JSONObject
import org.junit.jupiter.api.Test
import java.time.LocalDate

/**
 * Ytelsene fra sokos-utbetaldata hele veien: fra klienten, gjennom saksopplysningene, ut i behandlingsresponsen og ned i `behandling.saksopplysninger`.
 *
 * Utbetaldata-faken svarer med ytelsene som [UtbetalingDtoTestEx.riktSvar] mapper til, og at den mappingen er riktig, er pinnet i [no.nav.tiltakspenger.saksbehandling.ytelser.infra.http.SokosUtbetaldataHttpClientTest].
 * Her er poenget hva som skjer med ytelsene etter mappingen, slik at ingen endring kan flytte verken responsen eller kolonnen uten at testen merker det.
 *
 * Klassen pinner også perioden vi spør utbetaldata om, som svart boks.
 * Den er ikke saksopplysningsperioden: startdatoen strekkes bakover til første dag i måneden før, fordi forrige måned ikke nødvendigvis er utbetalt enda, og sluttdatoen strekkes fram til siste dag i måneden saksopplysningsperioden slutter i.
 * Startdatoen strekkes likevel aldri kortere bakover enn 31 dager, som er paddingen for andre ytelser.
 * Utbetaldata godtar ikke datoer frem i tid, så sluttdatoen til utbetaldata kappes mot dagens dato.
 * Perioden vi spurte hver kilde om leses av opptaket på fakene, mens `oppslagsperiode` i kolonnen dekker alle datoene minst én kilde ble spurt om.
 */
class YtelserSaksopplysningTest {

    /**
     * Ytelsene i [UtbetalingDtoTestEx.riktSvar] ligger i august og september 2025, så deltakelsen og klokka må velges slik at oppslagsvinduet dekker dem.
     * Et ekte utbetaldata svarer bare innenfor perioden vi spør om, og faken filtrerer ikke; uten dette ville testen lagret et treff tjenesten ikke kunne gitt.
     */
    private val deltakelsesperiode = 1.august(2025) til 30.september(2025)

    /** Dagens dato ligger etter deltakelsen, så sluttdatoen til utbetaldata blir månedsslutt og ikke dagens dato. */
    private val idag = 15.oktober(2025)

    /** Startdatoen er første dag i måneden før deltakelsen, sluttdatoen siste dag i måneden den slutter i. */
    private val forventetOppslagsperiode = 1.juli(2025) til 30.september(2025)

    // language=json
    private val forventedeYtelserJson = """
        [
          {
            "ytelsetype": "Tiltakspenger",
            "kildetekst": "Tiltakspenger",
            "perioder": [
              { "fraOgMed": "2025-08-01", "tilOgMed": "2025-08-14" },
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-14" }
            ]
          },
          {
            "ytelsetype": "Dagpenger",
            "kildetekst": "Dagpenger",
            "perioder": [
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-30" }
            ]
          },
          {
            "ytelsetype": "Ukjent ytelse",
            "kildetekst": "Økonomisk sosialhjelp",
            "perioder": [
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-30" }
            ]
          },
          {
            "ytelsetype": "Ukjent ytelse",
            "kildetekst": null,
            "perioder": [
              { "fraOgMed": "2025-08-18", "tilOgMed": "2025-08-31" }
            ]
          }
        ]
    """.trimIndent()

    /** Kolonnen lagrer vår egen kode og teksten fra kilden, mens responsen viser visningsteksten. */
    // language=json
    private val forventedeYtelserIKolonnenJson = """
        [
          {
            "ytelsetype": "TILTAKSPENGER",
            "kildetekst": "Tiltakspenger",
            "perioder": [
              { "fraOgMed": "2025-08-01", "tilOgMed": "2025-08-14" },
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-14" }
            ]
          },
          {
            "ytelsetype": "DAGPENGER",
            "kildetekst": "Dagpenger",
            "perioder": [
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-30" }
            ]
          },
          {
            "ytelsetype": null,
            "kildetekst": "Økonomisk sosialhjelp",
            "perioder": [
              { "fraOgMed": "2025-09-01", "tilOgMed": "2025-09-30" }
            ]
          },
          {
            "ytelsetype": null,
            "kildetekst": null,
            "perioder": [
              { "fraOgMed": "2025-08-18", "tilOgMed": "2025-08-31" }
            ]
          }
        ]
    """.trimIndent()

    @Test
    fun `ytelsene fra utbetaldata havner i behandlingsresponsen og i saksopplysningskolonnen`() {
        withTestApplicationContextAndPostgres(clock = TikkendeKlokke(fixedClockAt(idag))) { tac ->
            val fnr = Fnr.random()
            // Saksopplysningene hentes når behandlingen opprettes, så faken må være seedet før det.
            tac.leggTilYtelserFraUtbetaldata(
                fnr = fnr,
                ytelser = UtbetalingDtoTestEx.forventedeYtelserFraRiktSvar,
            )

            val (sak, _, behandling) = opprettSøknadsbehandlingUnderBehandling(
                tac = tac,
                fnr = fnr,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = deltakelsesperiode),
                clock = fixedClockAt(idag),
            )

            val (_, oppdatertBehandling, respons) = oppdaterSaksopplysningerForBehandlingId(
                tac = tac,
                sakId = sak.id,
                behandlingId = behandling.id,
            )

            val ytelser = oppdatertBehandling.saksopplysninger.ytelser
            ytelser.value shouldBe UtbetalingDtoTestEx.forventedeYtelserFraRiktSvar
            ytelser.oppslagsperiode shouldBe forventetOppslagsperiode
            tac.utbetaldataOppslag.distinct() shouldBe listOf(
                SokosUtbetaldataFakeClient.Oppslag(identer = nonEmptyListOf(fnr), periode = forventetOppslagsperiode),
            )
            // Perioden vi spurte om må romme svaret vi lagrer, ellers pinner testen noe utbetaldata ikke kunne svart.
            UtbetalingDtoTestEx.forventedeYtelserFraRiktSvar.flatMap { it.perioder }.forAll {
                forventetOppslagsperiode.inneholderHele(it) shouldBe true
            }

            JSONObject(respons)
                .getJSONObject("saksopplysninger")
                .getJSONArray("ytelser")
                .toString() shouldEqualJson forventedeYtelserJson

            // language=json
            tac.sessionFactory.hentYtelserJson(behandling.id) shouldEqualJson """
                {
                  "ytelser": $forventedeYtelserIKolonnenJson,
                  "type": "Treff",
                  "oppslagstidspunkt": "${ytelser.oppslagstidspunkt}",
                  "oppslagsperiode": {
                    "fraOgMed": "2025-07-01",
                    "tilOgMed": "2025-09-30"
                  }
                }
            """.trimIndent()
        }
    }

    /**
     * Deltakelsen slutter allerede på en månedsslutt, så bare startdatoen flyttes.
     */
    @Test
    fun `oppslagsperioden starter første dag i måneden før saksopplysningsperioden`() {
        pinnPeriodejustering(
            idag = 1.mai(2025),
            tiltaksperiode = 10.februar(2023) til 31.mars(2023),
        ) { ytelser, _, _ ->
            ytelser.getString("type") shouldBe "IngenTreff"
            //language=json
            ytelser.getJSONObject("oppslagsperiode").toString() shouldEqualJson """
                { "fraOgMed": "2023-01-01", "tilOgMed": "2023-03-31" }
            """.trimIndent()
        }
    }

    /**
     * Februar 2023 har 28 dager, så første dag i måneden før er bare 28 dager før deltakelsen.
     * Da strekkes startdatoen til 31 dager før, slik at paddingen for andre ytelser er dekket.
     */
    @Test
    fun `oppslagsperioden starter minst 31 dager før saksopplysningsperioden`() {
        pinnPeriodejustering(
            idag = 1.mai(2025),
            tiltaksperiode = 1.mars(2023) til 31.mars(2023),
        ) { ytelser, _, _ ->
            ytelser.getString("type") shouldBe "IngenTreff"
            //language=json
            ytelser.getJSONObject("oppslagsperiode").toString() shouldEqualJson """
                { "fraOgMed": "2023-01-29", "tilOgMed": "2023-03-31" }
            """.trimIndent()
        }
    }

    /**
     * Deltakelsen starter allerede på en månedsstart, så bare sluttdatoen til utbetaldata flyttes til månedsslutt.
     * Dagens dato ligger langt etter deltakelsen, så kappingen mot dagens dato slår ikke inn.
     * Ung-sak spør fortsatt bare til deltakelsens sluttdato, mens kolonnen lagrer perioden som dekker begge kildene.
     */
    @Test
    fun `utbetaldata spør til månedsslutt når dagens dato har passert`() {
        pinnPeriodejustering(
            idag = 1.mai(2025),
            tiltaksperiode = 1.februar(2023) til 20.mars(2023),
        ) { ytelser, utbetaldataOppslag, ungSakOppslag ->
            ytelser.getString("type") shouldBe "IngenTreff"
            utbetaldataOppslag.map { it.periode }.distinct() shouldBe listOf(1.januar(2023) til 31.mars(2023))
            ungSakOppslag.map { it.periode }.distinct() shouldBe listOf(1.januar(2023) til 20.mars(2023))
            //language=json
            ytelser.getJSONObject("oppslagsperiode").toString() shouldEqualJson """
                { "fraOgMed": "2023-01-01", "tilOgMed": "2023-03-31" }
            """.trimIndent()
        }
    }

    /**
     * Deltakelsen løper ut april, men dagens dato er 10. mars.
     * Uten kappingen ville klienten kastet, siden utbetaldata ikke godtar datoer frem i tid.
     * Ung-sak spør likevel frem til sluttdatoen for saksopplysningsperioden, som blir seneste sluttdato i kolonnen.
     */
    @Test
    fun `utbetaldata kappes mot dagens dato når deltakelsen løper videre`() {
        pinnPeriodejustering(
            idag = 10.mars(2025),
            tiltaksperiode = 1.februar(2025) til 20.april(2025),
        ) { ytelser, utbetaldataOppslag, ungSakOppslag ->
            ytelser.getString("type") shouldBe "IngenTreff"
            utbetaldataOppslag.map { it.periode }.distinct() shouldBe listOf(1.januar(2025) til 10.mars(2025))
            ungSakOppslag.map { it.periode }.distinct() shouldBe listOf(1.januar(2025) til 20.april(2025))
            //language=json
            ytelser.getJSONObject("oppslagsperiode").toString() shouldEqualJson """
                { "fraOgMed": "2025-01-01", "tilOgMed": "2025-04-20" }
            """.trimIndent()
        }
    }

    /**
     * Hele deltakelsen ligger så langt fram at utbetaldatas sluttdato (dagens dato) havner før startdatoen.
     * Da har vi ingenting å spørre utbetaldata om, så utbetaldata skal ikke kalles i det hele tatt.
     * Med ung-sak påslått i [no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext] blir resultatet likevel `IngenTreff` over ung-sak-perioden.
     */
    @Test
    fun `utbetaldata kalles ikke når sluttdatoen havner før startdatoen`() {
        pinnPeriodejustering(
            idag = 15.januar(2025),
            tiltaksperiode = 10.mars(2025) til 20.april(2025),
        ) { ytelser, utbetaldataOppslag, ungSakOppslag ->
            ytelser.getString("type") shouldBe "IngenTreff"
            //language=json
            ytelser.getJSONObject("oppslagsperiode").toString() shouldEqualJson """
                { "fraOgMed": "2025-02-01", "tilOgMed": "2025-04-20" }
            """.trimIndent()
            utbetaldataOppslag.shouldBeEmpty()
            ungSakOppslag.map { it.periode }.distinct() shouldBe listOf(1.februar(2025) til 20.april(2025))
        }
    }

    @Test
    fun `i prod henter vi ytelser fra sokos uten å kalle ung-sak`() {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(idag)),
            erProd = true,
        ) { tac ->
            opprettSøknadsbehandlingUnderBehandling(
                tac = tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = deltakelsesperiode),
                clock = fixedClockAt(idag),
            )

            tac.ungSakOppslag.shouldBeEmpty()
            tac.utbetaldataOppslag.shouldNotBeEmpty()
        }
    }

    /**
     * Starter en søknadsbehandling for en deltakelse i [tiltaksperiode] med dagens dato satt til [idag], og gir [sjekk] `ytelser`-objektet fra kolonnen og oppslagene fakene mottok.
     *
     * Ingen ytelser seedes, så treffene er uinteressante her og varianten blir `IngenTreff` — det er oppslagsperioden som pinnes.
     * Byggeren får samme klokke som konteksten, slik at behandlingens egne tidsstempler ikke havner før dagens dato.
     */
    private fun pinnPeriodejustering(
        idag: LocalDate,
        tiltaksperiode: Periode,
        sjekk: (
            ytelser: JSONObject,
            utbetaldataOppslag: List<SokosUtbetaldataFakeClient.Oppslag>,
            ungSakOppslag: List<UngSakFakeKlient.Oppslag>,
        ) -> Unit,
    ) {
        withTestApplicationContextAndPostgres(clock = TikkendeKlokke(fixedClockAt(idag))) { tac ->
            val (_, _, behandling) = opprettSøknadsbehandlingUnderBehandling(
                tac = tac,
                tiltaksdeltakelse = tac.tiltaksdeltakelse(periode = tiltaksperiode),
                clock = fixedClockAt(idag),
            )

            sjekk(
                JSONObject(tac.sessionFactory.hentYtelserJson(behandling.id)),
                tac.utbetaldataOppslag,
                tac.ungSakOppslag,
            )
        }
    }
}
