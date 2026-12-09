package no.nav.tiltakspenger.arkitektur

import com.lemonappdev.konsist.api.Konsist
import no.nav.tiltakspenger.libs.konsist.EnSetningPerLinje
import no.nav.tiltakspenger.libs.konsist.IngenAndreHttpKlienter
import no.nav.tiltakspenger.libs.konsist.IngenBackticksUtenMellomrom
import no.nav.tiltakspenger.libs.konsist.IngenClockDefault
import no.nav.tiltakspenger.libs.konsist.IngenClockSystem
import no.nav.tiltakspenger.libs.konsist.IngenGlobalMocking
import no.nav.tiltakspenger.libs.konsist.IngenHardkodedeFnr
import no.nav.tiltakspenger.libs.konsist.IngenImportKunForKDoc
import no.nav.tiltakspenger.libs.konsist.IngenInternalModifier
import no.nav.tiltakspenger.libs.konsist.IngenJUnit4
import no.nav.tiltakspenger.libs.konsist.IngenJUnitLivssyklus
import no.nav.tiltakspenger.libs.konsist.IngenJackson2
import no.nav.tiltakspenger.libs.konsist.IngenJupiterAsserts
import no.nav.tiltakspenger.libs.konsist.IngenLocalDateTimeNow
import no.nav.tiltakspenger.libs.konsist.IngenLokaleJacksonMappere
import no.nav.tiltakspenger.libs.konsist.IngenMuterbareTestfelter
import no.nav.tiltakspenger.libs.konsist.IngenNowUtenClock
import no.nav.tiltakspenger.libs.konsist.IsolertDatabasetestKonvensjon
import no.nav.tiltakspenger.libs.konsist.JsonbSkriving
import no.nav.tiltakspenger.libs.konsist.LoggmaskertDeklarererToString
import no.nav.tiltakspenger.libs.konsist.RouteBuilderKontrakt
import no.nav.tiltakspenger.libs.konsist.Testparallellitet
import no.nav.tiltakspenger.libs.konsist.TilstandsfulleTyperBareIKlasser
import org.junit.jupiter.api.Test
import java.nio.file.Path

/**
 * Kjører de delte arkitekturreglene fra tiltakspenger-libs (`konsist-regler`) på dette repoet.
 *
 * Bevisst ikke aktivert ennå (målt 2026-07-17, se navikt/tiltakspenger#30):
 * `InfraImport` har 75 brudd og `BoundaryKlasser` 12 — lagdelingsgjeld som krever arkitekturbeslutninger, ikke mekanisk fiks.
 * `DomeneImportWhitelist` venter på de to over (75 distinkte importprefikser i domenet i dag).
 */
class FellesArkitekturKonsistTest {
    @Test
    fun `produksjonskode bruker Jackson 3, ikke Jackson 2`() {
        IngenJackson2.assert(Konsist.scopeFromProduction())
    }

    /** Synlighetsregelen gjelder både rotmodulen og utviklingsmodulen. */
    @Test
    fun `ingen internal-modifikator`() {
        IngenInternalModifier.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `testkode bruker JUnit 5, ikke JUnit 4`() {
        IngenJUnit4.assert(Konsist.scopeFromTest())
    }

    @Test
    fun `testkode bruker Kotest assertions, ikke Jupiter Assertions`() {
        IngenJupiterAsserts.assert(Konsist.scopeFromTest())
    }

    @Test
    fun `ingen lokale Jackson-mappere — bruk objectMapper fra libs-json`() {
        IngenLokaleJacksonMappere.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `henter aldri nåtid uten Clock`() {
        IngenNowUtenClock.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `bruk nå fra libs-common, ikke LocalDateTime-now`() {
        IngenLocalDateTimeNow.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `Clock-parametre har ikke default-verdi i produksjonskode`() {
        IngenClockDefault.assert(Konsist.scopeFromProduction())
    }

    /**
     * Produksjonskoden er fri for andre HTTP-klienter etter httpklient-migreringen, så regelen trenger ingen unntak her.
     */
    @Test
    fun `ingen andre http-klienter enn libs httpklient i produksjonskode`() {
        IngenAndreHttpKlienter.assertIngenKlienterIProduksjonskode(Konsist.scopeFromProduction())
    }

    /**
     * Testkoden får bruke `testApplication`-klienten, som kjører i minnet uten sokkel, men ikke lage ekte nettverksklienter.
     * Eksterne kall testes med produksjonsklienten over `FakeHttpTransport`, ikke med en klientmotor eller et fremmed klientbibliotek.
     */
    @Test
    fun `ingen ekte http-klienter i testkode`() {
        IngenAndreHttpKlienter.assertIngenKlienterITestkode(Konsist.scopeFromTest())
    }

    /** Fanger en klientavhengighet som er deklarert i byggfila, også før noen har tatt den i bruk. */
    @Test
    fun `ingen andre http-klienter deklarert i byggfila`() {
        IngenAndreHttpKlienter.assertIngenKlientavhengigheter(repoRot())
    }

    @Test
    fun `kdoc og kommentarer har maks en setning per linje`() {
        EnSetningPerLinje.assertFlereSetningerIKommentarer(Konsist.scopeFromProject())
    }

    @Test
    fun `kdoc og kommentarer brekker ikke en setning over flere linjer`() {
        EnSetningPerLinje.assertBrukneSetningerIKommentarer(Konsist.scopeFromProject())
    }

    @Test
    fun `markdown-filer har maks en setning per linje`() {
        EnSetningPerLinje.assertFlereSetningerIMarkdown(repoRot())
    }

    @Test
    fun `markdown-filer brekker ikke en setning over flere linjer`() {
        EnSetningPerLinje.assertBrukneSetningerIMarkdown(repoRot())
    }

    @Test
    fun `ingen importer som bare brukes i KDoc eller kommentarer`() {
        IngenImportKunForKDoc.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `ingen ellevesifrede tall er hardkodet`() {
        IngenHardkodedeFnr.assert(repoRot())
    }

    @Test
    fun `loggmaskerte data classes deklarerer sin egen toString`() {
        LoggmaskertDeklarererToString.assert(Konsist.scopeFromProduction())
    }

    @Test
    fun `systemklokka hentes kun i komposisjonsrota`() {
        IngenClockSystem.assert(
            Konsist.scopeFromProject(),
            unntatteFilstier = setOf("App.kt", "LokalMain.kt"),
        )
    }

    @Test
    fun `ingen JUnit-livssyklus i tester`() {
        IngenJUnitLivssyklus.assert(Konsist.scopeFromTest())
    }

    @Test
    fun `jsonb-parametre skrives som bar cast`() {
        JsonbSkriving.assertBarCast(Konsist.scopeFromProduction())
    }

    @Test
    fun `ingen bruk av PGobject`() {
        JsonbSkriving.assertIngenPGobject(Konsist.scopeFromProduction())
    }

    @Test
    fun `skanningen finner jsonb-parametre i databaselaget`() {
        JsonbSkriving.assertFinnerJsonbParametre(Konsist.scopeFromProduction(), minstAntallFiler = 10)
    }

    @Test
    fun `ingen backticks uten mellomrom`() {
        IngenBackticksUtenMellomrom.assert(Konsist.scopeFromProject())
    }

    @Test
    fun `testparallellitet er slått på og i sync`() {
        Testparallellitet.assert(
            repoRot(),
            ekstraInnstillinger = mapOf("junit.jupiter.testinstance.lifecycle.default" to "per_class"),
        )
    }

    @Test
    fun `isolert databasetest har annotasjon`() {
        IsolertDatabasetestKonvensjon.assertRunIsolatedHarAnnotasjon(Konsist.scopeFromTest())
    }

    @Test
    fun `route-buildere bruker ForventetRespons`() {
        RouteBuilderKontrakt.assertForventetParametre(Konsist.scopeFromTest())
    }

    @Test
    fun `route-buildere har ingen ReturnerRespons-funksjoner`() {
        RouteBuilderKontrakt.assertIngenReturnerResponsFunksjoner(Konsist.scopeFromTest())
    }

    @Test
    fun `route-buildere har ingen assertions`() {
        RouteBuilderKontrakt.assertIngenAssertionsIBuildere(Konsist.scopeFromTest())
    }

    @Test
    fun `tilstandsfulle typer bare i klasser`() {
        TilstandsfulleTyperBareIKlasser.assert(Konsist.scopeFromProduction())
    }

    @Test
    fun `ingen muterbare testfelter`() {
        IngenMuterbareTestfelter.assert(Konsist.scopeFromTest())
    }

    @Test
    fun `wiremock kun for wire-format`() {
        no.nav.tiltakspenger.libs.konsist.WireMockKunForWireFormat.assert(
            Konsist.scopeFromTest(),
            tillatteFiler = setOf(
                // FellesPersonklient.create i tiltakspenger-libs eksponerer ikke HttpTransport.
                "PersonHttpklientTest.kt",
            ),
        )
    }

    @Test
    fun `ingen global mocking`() {
        IngenGlobalMocking.assert(Konsist.scopeFromTest())
    }

    /** Testene ligger i rotmodulen, så arbeidskatalogen er repo-rota. */
    private fun repoRot(): Path = Path.of(System.getProperty("user.dir"))
}
