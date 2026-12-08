package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.fixedClockAt
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest
import no.nav.tiltakspenger.saksbehandling.common.withTestApplicationContextAndPostgres
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortBehandletAutomatiskStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.mottaMeldekortRequest
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendMeldekortbehandlingTilBeslutning
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.settMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taMeldekortbehanding
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.tilUtfyltFraBruker
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.underkjennMeldekortbehandling
import org.junit.jupiter.api.Test

/**
 * [MeldekortbehandlingPostgresRepo.oppdaterAkkumulator] når jobben knytter et meldekort fra bruker til en kjede som allerede ligger i en åpen akkumulator.
 * Akkumulatoren er sendt til beslutning og underkjent, slik at beregningen, simuleringen og utbetalingskontrollen er satt.
 * Da øves den grenen av lagringen der feltene beholdes.
 * Prioriteringen øves både med og uten verdi.
 * Grenen der en ny kjede nuller dem ut, dekkes av `BenkAggregatTest`.
 *
 * Isolert fordi jobben henter brukers meldekort på tvers av alle saker.
 * Klokka må stå på en hverdag innenfor økonomisystemets åpningstider, ellers hopper jobben over alle meldekort.
 */
class MeldekortbehandlingAkkumulatorRepoTest {

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til akkumulatoren og beholder beregning, simulering, utbetalingskontroll og prioritering`() {
        knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse = "Haster")
    }

    @Test
    @IsolatedDatabaseTest
    fun `knytter meldekortet til en akkumulator uten prioritering`() {
        knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse = null)
    }

    private fun knytterMeldekortetTilAkkumulatoren(prioriteringBegrunnelse: String?) {
        withTestApplicationContextAndPostgres(
            clock = TikkendeKlokke(fixedClockAt(2.mai(2025).atTime(12, 0))),
            runIsolated = true,
        ) { tac ->
            val repo = tac.meldekortContext.meldekortbehandlingRepo
            val (sak, _, _, opprettet) = iverksettSøknadsbehandlingOgOppdaterMeldekortbehandling(
                tac = tac,
                prioriteringBegrunnelse = prioriteringBegrunnelse,
            )!!
            sendMeldekortbehandlingTilBeslutning(tac, sak.id, opprettet.id)!!
            val beslutter = ObjectMother.beslutter("beslutter")
            taMeldekortbehanding(tac, sak.id, opprettet.id, saksbehandlerEllerBeslutter = beslutter)!!
            underkjennMeldekortbehandling(tac, sak.id, opprettet.id, beslutter = beslutter)!!
            settMeldekortAkkumulator(tac, sak.id, opprettet.id, erAkkumulator = true)!!
            val før = repo.hent(opprettet.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            før.beregning.shouldNotBeNull()
            før.simulering.shouldNotBeNull()
            før.utbetalingskontroll.shouldNotBeNull()
            før.prioritering?.begrunnelse?.verdi shouldBe prioriteringBegrunnelse

            val meldeperiode = sak.meldeperiodeKjeder.first().hentSisteMeldeperiode()
            val (_, brukersMeldekort) = mottaMeldekortRequest(
                tac = tac,
                meldeperiodeId = meldeperiode.id,
                sakId = sak.id,
                dager = meldeperiode.tilUtfyltFraBruker(kanSendeInnHelgForMeldekort = sak.kanSendeInnHelgForMeldekort),
            )
            tac.meldekortContext.automatiskMeldekortbehandlingJobb.behandleBrukersMeldekort(tac.clock)

            val lagretMeldekort = tac.meldekortContext.brukersMeldekortRepo.hentForMeldekortId(brukersMeldekort!!.id)!!
            lagretMeldekort.behandletAutomatiskStatus shouldBe MeldekortBehandletAutomatiskStatus.HAR_ÅPEN_BEHANDLING
            lagretMeldekort.behandlesAutomatisk shouldBe false

            val etter = repo.hent(opprettet.id).shouldBeInstanceOf<MeldekortUnderBehandling>()
            etter.meldeperioder!!.single().brukersMeldekort.single().id shouldBe brukersMeldekort.id
            etter.erAkkumulator shouldBe true
            etter.status shouldBe før.status
            etter.saksbehandler shouldBe før.saksbehandler
            etter.beregning shouldBe før.beregning
            etter.simulering shouldBe før.simulering
            etter.utbetalingskontroll shouldBe før.utbetalingskontroll
            etter.prioritering?.begrunnelse shouldBe før.prioritering?.begrunnelse
            (etter.sistEndret > før.sistEndret) shouldBe true

            // Med en utdatert sistEndret har noen andre endret akkumulatoren i mellomtiden, så ingenting lagres.
            repo.oppdaterAkkumulator(før, forventetSistEndret = før.sistEndret) shouldBe false
            repo.hent(opprettet.id) shouldBe etter
        }
    }
}
