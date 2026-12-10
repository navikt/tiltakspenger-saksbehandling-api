package no.nav.tiltakspenger.saksbehandling.benk.domene

import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.infra.setup.AUTOMATISK_SAKSBEHANDLER_ID
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.AngreSendTilBeslutning
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.Avbryt
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.Beslutte
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.Gjenoppta
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.HentTilbake
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.LeggTilbakeBeslutter
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.LeggTilbakeSaksbehandler
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.OppdaterSettPåVent
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.OvertaBeslutter
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.OvertaSaksbehandler
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.Saksbehandle
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.SettPåVent
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.TildelBeslutter
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommando.TildelSaksbehandler
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingId
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Matrisen over statuser og roller for kommandoene på en benkrad.
 * Reglene speiler domenets `finnGyldigeKommandoer`-funksjoner, og er i tillegg pinnet mot dem gjennom prodstien i `BenkAggregatTest`.
 */
class BenkGyldigeKommandoerTest {

    private val saksbehandler = ObjectMother.saksbehandler()
    private val beslutter = ObjectMother.beslutter()

    @Test
    fun `leseroller får ingen muterende kommandoer uavhengig av status og tildeling`() {
        listOf(ObjectMother.veileder(), ObjectMother.utvikler()).forEach { leserolle ->
            listOf(
                felles(),
                felles(saksbehandler = leserolle.navIdent),
                felles(beslutter = leserolle.navIdent),
            ).forEach { felles ->
                BenkBehandlingsstatus.entries.forEach { status ->
                    withClue("Roller: ${leserolle.roller}, status: $status") {
                        søknadsbehandling(status, felles).finnGyldigeKommandoer(leserolle) shouldBe emptyList()
                        BenkRevurdering(
                            felles = felles,
                            id = RammebehandlingId.random(),
                            status = status,
                            resultat = BenkRevurderingResultat.STANS,
                            vedtaksperiode = null,
                            prioritering = null,
                        ).finnGyldigeKommandoer(leserolle) shouldBe emptyList()
                        meldekort(status, felles).finnGyldigeKommandoer(leserolle) shouldBe emptyList()
                    }
                }
                BenkTilbakekrevingStatus.entries.forEach { status ->
                    withClue("Roller: ${leserolle.roller}, status: $status") {
                        tilbakekreving(status, felles).finnGyldigeKommandoer(leserolle) shouldBe emptyList()
                    }
                }
            }
        }
    }

    @Test
    fun `avbryting tilbys aldri fra benken`() {
        listOf(saksbehandler, beslutter).forEach { innlogget ->
            listOf(
                felles(),
                felles(saksbehandler = innlogget.navIdent),
                felles(beslutter = innlogget.navIdent),
                felles(saksbehandler = innlogget.navIdent, erSattPåVent = true),
            ).forEach { felles ->
                BenkBehandlingsstatus.entries.forEach { status ->
                    withClue("Roller: ${innlogget.roller}, status: $status") {
                        søknadsbehandling(status, felles).finnGyldigeKommandoer(innlogget) shouldNotContain Avbryt
                        BenkRevurdering(
                            felles = felles,
                            id = RammebehandlingId.random(),
                            status = status,
                            resultat = BenkRevurderingResultat.STANS,
                            vedtaksperiode = null,
                            prioritering = null,
                        ).finnGyldigeKommandoer(innlogget) shouldNotContain Avbryt
                        meldekort(status, felles).finnGyldigeKommandoer(innlogget) shouldNotContain Avbryt
                    }
                }
            }
        }
    }

    private fun felles(
        saksbehandler: String? = null,
        beslutter: String? = null,
        erSattPåVent: Boolean = false,
    ) = BenkBehandlingsfelles(
        sakId = SakId.random(),
        fnr = Fnr.random(),
        saksnummer = Saksnummer("202501011001"),
        startet = LocalDateTime.of(2025, 1, 1, 12, 0),
        sistEndret = LocalDateTime.of(2025, 1, 2, 12, 0),
        saksbehandler = saksbehandler,
        beslutter = beslutter,
        erUnderkjent = false,
        ventestatus = BenkVentestatus(erSattPåVent = erSattPåVent, begrunnelse = null, frist = null, venterTil = null),
    )

    private fun søknadsbehandling(
        status: BenkBehandlingsstatus,
        felles: BenkBehandlingsfelles,
    ) = BenkSøknadsbehandling(
        felles = felles,
        id = RammebehandlingId.random(),
        status = status,
        søknadstype = BenkSøknadstype.DIGITAL,
        kravtidspunkt = felles.startet,
        resultat = BenkSøknadsbehandlingResultat.IKKE_VALGT,
        vedtaksperiode = null,
        prioritering = null,
    )

    private fun meldekort(
        status: BenkBehandlingsstatus,
        felles: BenkBehandlingsfelles,
        type: BenkMeldekortType = BenkMeldekortType.MELDEKORTBEHANDLING,
    ) = BenkMeldekort(
        felles = felles,
        id = MeldekortId.random(),
        status = status,
        type = type,
        antallFørsteInnsendinger = 1,
        antallKorrigeringer = 0,
        meldeperioder = listOf(Periode(LocalDate.of(2025, 1, 6), LocalDate.of(2025, 1, 19))),
        prioritering = null,
    )

    private fun tilbakekreving(
        status: BenkTilbakekrevingStatus,
        felles: BenkBehandlingsfelles,
    ) = BenkTilbakekreving(
        felles = felles,
        id = TilbakekrevingId.random(),
        status = status,
        beløp = BigDecimal(5000),
        kilde = BenkTilbakekrevingKilde.MELDEKORT,
        kravgrunnlagPeriode = Periode(LocalDate.of(2025, 1, 6), LocalDate.of(2025, 1, 19)),
        url = "https://tilbakekreving.example.com",
    )

    @Nested
    inner class Rammebehandlinger {

        @Test
        fun `klar til behandling kan tildeles`() {
            søknadsbehandling(BenkBehandlingsstatus.KLAR_TIL_BEHANDLING, felles())
                .finnGyldigeKommandoer(saksbehandler) shouldBe listOf(TildelSaksbehandler)
        }

        @Test
        fun `klar til behandling kan ikke tildeles en ren beslutter`() {
            søknadsbehandling(BenkBehandlingsstatus.KLAR_TIL_BEHANDLING, felles())
                .finnGyldigeKommandoer(beslutter) shouldBe emptyList()
        }

        @Test
        fun `under behandling kan legges tilbake og settes på vent av saksbehandleren på saken`() {
            søknadsbehandling(
                BenkBehandlingsstatus.UNDER_BEHANDLING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(Saksbehandle, LeggTilbakeSaksbehandler, SettPåVent)
        }

        @Test
        fun `under behandling kan overtas av en annen saksbehandler`() {
            søknadsbehandling(
                BenkBehandlingsstatus.UNDER_BEHANDLING,
                felles(saksbehandler = "Z999999"),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(OvertaSaksbehandler)
        }

        @Test
        fun `klar til beslutning kan tildeles en beslutter`() {
            søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter)
        }

        @Test
        fun `klar til beslutning kan ikke tildeles saksbehandleren på saken, men kan angres av hen`() {
            søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(AngreSendTilBeslutning)
        }

        @Test
        fun `under beslutning kan legges tilbake og settes på vent av beslutteren på saken`() {
            søknadsbehandling(
                BenkBehandlingsstatus.UNDER_BESLUTNING,
                felles(saksbehandler = "Z999999", beslutter = beslutter.navIdent),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(Beslutte, LeggTilbakeBeslutter, SettPåVent)
        }

        @Test
        fun `under beslutning kan overtas av en annen beslutter`() {
            søknadsbehandling(
                BenkBehandlingsstatus.UNDER_BESLUTNING,
                felles(saksbehandler = "Z999999", beslutter = "B999999"),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(OvertaBeslutter)
        }

        @Test
        fun `satt på vent kan gjenopptas, men ikke settes på vent igjen`() {
            søknadsbehandling(
                BenkBehandlingsstatus.UNDER_BEHANDLING,
                felles(saksbehandler = saksbehandler.navIdent, erSattPåVent = true),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(LeggTilbakeSaksbehandler, Gjenoppta)
        }

        @Test
        fun `klar til behandling på vent kan oppdateres og gjenopptas av en saksbehandler`() {
            søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BEHANDLING,
                felles(erSattPåVent = true),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(TildelSaksbehandler, OppdaterSettPåVent, Gjenoppta)
        }

        @Test
        fun `klar til beslutning på vent kan oppdateres og gjenopptas av en beslutter`() {
            søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent, erSattPåVent = true),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter, OppdaterSettPåVent, Gjenoppta)
        }

        @Test
        fun `klar til beslutning på vent kan ikke oppdateres av saksbehandleren på saken`() {
            søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent, erSattPåVent = true),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe emptyList()
        }

        @Test
        fun `under automatisk behandling kan settes på vent`() {
            søknadsbehandling(BenkBehandlingsstatus.UNDER_AUTOMATISK_BEHANDLING, felles())
                .finnGyldigeKommandoer(saksbehandler) shouldBe listOf(SettPåVent)
        }

        @Test
        fun `automatisk behandlet søknadsbehandling klar til beslutning kan hentes tilbake av en saksbehandler`() {
            val rad = søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = AUTOMATISK_SAKSBEHANDLER_ID),
            )

            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(HentTilbake)
        }

        @Test
        fun `automatisk behandlet søknadsbehandling klar til beslutning kan ikke hentes tilbake av en ren beslutter`() {
            val rad = søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = AUTOMATISK_SAKSBEHANDLER_ID),
            )

            rad.finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter)
        }

        @Test
        fun `automatisk behandlet søknadsbehandling klar til beslutning på vent kan ikke hentes tilbake`() {
            val rad = søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = AUTOMATISK_SAKSBEHANDLER_ID, beslutter = beslutter.navIdent, erSattPåVent = true),
            )

            rad.finnGyldigeKommandoer(saksbehandler) shouldBe emptyList()
        }

        @Test
        fun `automatisk behandlet revurdering klar til beslutning kan hentes tilbake av en saksbehandler`() {
            val rad = BenkRevurdering(
                felles = felles(saksbehandler = AUTOMATISK_SAKSBEHANDLER_ID),
                id = RammebehandlingId.random(),
                status = BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                resultat = BenkRevurderingResultat.STANS,
                vedtaksperiode = null,
                prioritering = null,
            )

            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(HentTilbake)
        }

        @Test
        fun `manuelt behandlet søknadsbehandling klar til beslutning kan ikke hentes tilbake av en annen saksbehandler`() {
            val rad = søknadsbehandling(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = "Z999999"),
            )

            rad.finnGyldigeKommandoer(saksbehandler) shouldBe emptyList()
        }
    }

    @Nested
    inner class Meldekort {

        @Test
        fun `ubehandlet meldekort har ingen kommandoer`() {
            meldekort(
                status = BenkBehandlingsstatus.KLAR_TIL_BEHANDLING,
                felles = felles(),
                type = BenkMeldekortType.UBEHANDLET_MELDEKORT,
            ).finnGyldigeKommandoer(saksbehandler) shouldBe emptyList()
        }

        @Test
        fun `klar til behandling kan tildeles, men ikke avbrytes`() {
            meldekort(BenkBehandlingsstatus.KLAR_TIL_BEHANDLING, felles())
                .finnGyldigeKommandoer(saksbehandler) shouldBe listOf(TildelSaksbehandler)
        }

        @Test
        fun `under behandling kan legges tilbake og settes på vent av saksbehandleren på saken`() {
            meldekort(
                BenkBehandlingsstatus.UNDER_BEHANDLING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(Saksbehandle, LeggTilbakeSaksbehandler, SettPåVent)
        }

        @Test
        fun `klar til beslutning kan angres av saksbehandleren på saken`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(AngreSendTilBeslutning)
        }

        @Test
        fun `klar til beslutning kan tildeles en beslutter`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter)
        }

        @Test
        fun `satt på vent under behandling kan bare gjenopptas av saksbehandleren på saken`() {
            val rad = meldekort(
                BenkBehandlingsstatus.UNDER_BEHANDLING,
                felles(saksbehandler = "Z999999", erSattPåVent = true),
            )
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(OvertaSaksbehandler)
        }

        @Test
        fun `klar til behandling på vent kan oppdateres og gjenopptas av en saksbehandler`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BEHANDLING,
                felles(erSattPåVent = true),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(TildelSaksbehandler, OppdaterSettPåVent, Gjenoppta)
        }

        @Test
        fun `klar til behandling på vent kan ikke oppdateres av en beslutter`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BEHANDLING,
                felles(erSattPåVent = true),
            ).finnGyldigeKommandoer(beslutter) shouldBe emptyList()
        }

        @Test
        fun `klar til beslutning på vent kan oppdateres og gjenopptas av en beslutter`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent, erSattPåVent = true),
            ).finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter, OppdaterSettPåVent, Gjenoppta)
        }

        @Test
        fun `klar til beslutning på vent kan ikke oppdateres av saksbehandleren på saken`() {
            meldekort(
                BenkBehandlingsstatus.KLAR_TIL_BESLUTNING,
                felles(saksbehandler = saksbehandler.navIdent, erSattPåVent = true),
            ).finnGyldigeKommandoer(saksbehandler) shouldBe listOf(AngreSendTilBeslutning)
        }
    }

    @Nested
    inner class Tilbakekrevinger {

        private val saksbehandler = ObjectMother.tilbakekrevingSaksbehandler()
        private val beslutter = ObjectMother.tilbakekrevingBeslutter()

        @Test
        fun `saksbehandler og beslutter uten tilbakekrevingsrollen får ingen kommandoer`() {
            val utenRolle = listOf(ObjectMother.saksbehandler(), ObjectMother.beslutter())
            listOf(
                felles(),
                felles(saksbehandler = ObjectMother.saksbehandler().navIdent),
                felles(saksbehandler = "Z999999", beslutter = ObjectMother.beslutter().navIdent),
            ).forEach { felles ->
                BenkTilbakekrevingStatus.entries.forEach { status ->
                    utenRolle.forEach { bruker ->
                        withClue("Roller: ${bruker.roller}, status: $status") {
                            tilbakekreving(status, felles).finnGyldigeKommandoer(bruker) shouldBe emptyList()
                        }
                    }
                }
            }
        }

        @Test
        fun `til behandling kan tildeles en saksbehandler`() {
            tilbakekreving(BenkTilbakekrevingStatus.TIL_BEHANDLING, felles())
                .finnGyldigeKommandoer(saksbehandler) shouldBe listOf(TildelSaksbehandler)
        }

        @Test
        fun `under behandling kan legges tilbake av saksbehandleren på saken og overtas av andre`() {
            val rad = tilbakekreving(
                BenkTilbakekrevingStatus.UNDER_BEHANDLING,
                felles(saksbehandler = saksbehandler.navIdent),
            )
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe listOf(LeggTilbakeSaksbehandler)
            rad.finnGyldigeKommandoer(ObjectMother.tilbakekrevingSaksbehandler(navIdent = "Z999999")) shouldBe
                listOf(OvertaSaksbehandler)
        }

        @Test
        fun `til godkjenning kan tildeles en beslutter, men ikke saksbehandleren på saken`() {
            val rad = tilbakekreving(
                BenkTilbakekrevingStatus.TIL_GODKJENNING,
                felles(saksbehandler = saksbehandler.navIdent),
            )
            rad.finnGyldigeKommandoer(beslutter) shouldBe listOf(TildelBeslutter)
            rad.finnGyldigeKommandoer(saksbehandler) shouldBe emptyList<SaksbehandlerBehandlingKommando>()
        }

        @Test
        fun `under godkjenning kan legges tilbake av beslutteren på saken og overtas av andre besluttere`() {
            val rad = tilbakekreving(
                BenkTilbakekrevingStatus.UNDER_GODKJENNING,
                felles(saksbehandler = "Z999999", beslutter = beslutter.navIdent),
            )
            rad.finnGyldigeKommandoer(beslutter) shouldBe listOf(LeggTilbakeBeslutter)
            rad.finnGyldigeKommandoer(ObjectMother.tilbakekrevingBeslutter(navIdent = "B999999")) shouldBe listOf(OvertaBeslutter)
        }

        @Test
        fun `opprettet har ingen kommandoer`() {
            tilbakekreving(BenkTilbakekrevingStatus.OPPRETTET, felles())
                .finnGyldigeKommandoer(saksbehandler) shouldBe emptyList()
        }
    }
}
