package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.start

import arrow.core.NonEmptySet
import arrow.core.nonEmptySetOf
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Avslagsgrunnlag
import no.nav.tiltakspenger.saksbehandling.behandling.domene.FritekstTilVedtaksbrev
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SkalJournalføreNotat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.saksbehandler
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterSøknadsbehandlingAvslag
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterSøknadsbehandlingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSakOgSøknad
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.opprettSøknadPåSakId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.søknad.domene.BarnetilleggFraSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import java.time.Clock

interface StartSøknadsbehandlingBuilder {

    // oppretter sak (hvis sakId er null), søknad og behandling som er under automatisk behandling
    suspend fun ApplicationTestBuilder.opprettSøknadsbehandlingUnderAutomatiskBehandling(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        tiltaksdeltakelse: TiltaksdeltakelseIntern = tac.tiltaksdeltakelse(),
        barnetillegg: List<BarnetilleggFraSøknad> = emptyList(),
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad) = if (sakId == null) {
            opprettSakOgSøknad(
                tac = tac,
                fnr = fnr,
                tiltaksdeltakelse = tiltaksdeltakelse,
                barnetillegg = barnetillegg,
            )
        } else {
            opprettSøknadPåSakId(
                tac = tac,
                sakId = sakId,
                tiltaksdeltakelse = tiltaksdeltakelse,
                barnetillegg = barnetillegg,
            )
        }
        check(søknad is InnvilgbarSøknad) { "Forventet InnvilgbarSøknad, men var ${søknad::class.simpleName}" }
        val behandling = tac.behandlingContext.startSøknadsbehandlingService.opprettAutomatiskSoknadsbehandling(
            soknad = søknad,
            correlationId = CorrelationId.generate(),
        ).getOrFail()
        return Triple(sak, søknad, behandling)
    }

    // oppretter sak, søknad og automatisk behandling som er klar til beslutning
    suspend fun ApplicationTestBuilder.opprettAutomatiskBehandlingKlarTilBeslutning(
        tac: TestApplicationContext,
        fnr: Fnr = Fnr.random(),
        tiltaksdeltakelse: TiltaksdeltakelseIntern = tac.tiltaksdeltakelse(),
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad) = opprettSakOgSøknad(tac, fnr, tiltaksdeltakelse = tiltaksdeltakelse)
        check(søknad is InnvilgbarSøknad) { "Forventet InnvilgbarSøknad, men var ${søknad::class.simpleName}" }
        val behandling = tac.behandlingContext.startSøknadsbehandlingService.opprettAutomatiskSoknadsbehandling(
            søknad,
            CorrelationId.generate(),
        ).getOrFail()
        tac.behandlingContext.delautomatiskBehandlingService.behandleAutomatisk(
            behandling,
            CorrelationId.generate(),
        )
        return Triple(sak, søknad, behandling)
    }

    /** oppretter sak (hvis sakId er null), søknad og behandling som er klar til manuell behandling */
    suspend fun ApplicationTestBuilder.opprettSøknadsbehandlingKlarTilBehandling(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        tiltaksdeltakelse: TiltaksdeltakelseIntern = tac.tiltaksdeltakelse(),
        manueltBehandlesGrunner: List<ManueltBehandlesGrunn> = emptyList(),
        clock: Clock = fixedClock,
        barnetillegg: List<BarnetilleggFraSøknad> = emptyList(),
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad, behandling) = opprettSøknadsbehandlingUnderAutomatiskBehandling(
            tac = tac,
            sakId = sakId,
            fnr = fnr,
            tiltaksdeltakelse = tiltaksdeltakelse,
            barnetillegg = barnetillegg,
        )

        behandling.tilManuellBehandling(
            manueltBehandlesGrunner = manueltBehandlesGrunner,
            clock = clock,
        )

        val behandlingOppdatert = behandling.tilManuellBehandling(
            manueltBehandlesGrunner = manueltBehandlesGrunner,
            clock = clock,
        ).also {
            tac.behandlingContext.rammebehandlingRepo.lagre(it)
        }

        val oppdaterSak = tac.sakContext.sakRepo.hentForSakId(sak.id)!!

        return Triple(oppdaterSak, søknad, behandlingOppdatert)
    }

    /** oppretter sak  (hvis sakId er null), søknad og behandling som er under manuell behandling*/
    suspend fun ApplicationTestBuilder.opprettSøknadsbehandlingUnderBehandling(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        saksbehandler: Saksbehandler = saksbehandler(),
        tiltaksdeltakelse: TiltaksdeltakelseIntern = tac.tiltaksdeltakelse(),
        clock: Clock = fixedClock,
        barnFraSøknad: List<BarnetilleggFraSøknad> = emptyList(),
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad, behandling) = opprettSøknadsbehandlingKlarTilBehandling(
            tac = tac,
            sakId = sakId,
            fnr = fnr,
            tiltaksdeltakelse = tiltaksdeltakelse,
            clock = clock,
            barnetillegg = barnFraSøknad,
        )

        val (oppdaterSak, behandlingOppdatert) = taRammebehandlinger(
            tac = tac,
            behandlinger = listOf(sak.id to behandling.id),
            saksbehandler = saksbehandler,
        )!!.first.single()

        return Triple(oppdaterSak, søknad, behandlingOppdatert as Søknadsbehandling)
    }

    /** oppretter sak (hvis sakId er null), søknad og behandling som er under manuell behandling med data*/
    suspend fun ApplicationTestBuilder.opprettSøknadsbehandlingUnderBehandlingMedInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        saksbehandler: Saksbehandler = saksbehandler(),
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        begrunnelseVilkårsvurdering: Begrunnelse? = null,
        skalSendeVedtaksbrev: Boolean = true,
        skalJournalføreNotat: SkalJournalføreNotat = SkalJournalføreNotat.INGEN,
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        // Utledes fra innvilgelsesperiodene slik at flyten registrerer samme deltakelse som innvilges; en frisk deltakelse ville fått ny id.
        tiltaksdeltakelse: TiltaksdeltakelseIntern = innvilgelsesperioder.valgteTiltaksdeltagelser.verdier.flatten().distinct().single(),
        barnetillegg: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        clock: Clock = fixedClock,
        prioriteringBegrunnelse: String? = null,
        barnFraSøknad: List<BarnetilleggFraSøknad> = emptyList(),
        // Overstyrer barnetillegg med et barnetillegg som kan referere til søknaden, f.eks. barna i søknaden.
        barnetilleggForSøknad: ((Søknad) -> Barnetillegg)? = null,
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad, behandling) = opprettSøknadsbehandlingUnderBehandling(
            tac = tac,
            sakId = sakId,
            fnr = fnr,
            saksbehandler = saksbehandler,
            tiltaksdeltakelse = tiltaksdeltakelse,
            clock = clock,
            barnFraSøknad = barnFraSøknad,
        )

        val (oppdatertSak, oppdatertBehandling) = oppdaterSøknadsbehandlingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = behandling.id,
            saksbehandler = saksbehandler,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.verdi,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.verdi,
            skalSendeVedtaksbrev = skalSendeVedtaksbrev,
            skalJournalføreNotat = skalJournalføreNotat,
            innvilgelsesperioder = innvilgelsesperioder,
            barnetillegg = barnetilleggForSøknad?.invoke(søknad) ?: barnetillegg,
            prioriteringBegrunnelse = prioriteringBegrunnelse,
        )

        return Triple(oppdatertSak, søknad, oppdatertBehandling as Søknadsbehandling)
    }

    // oppretter sak, søknad og behandling som er under manuell behandling med data
    suspend fun ApplicationTestBuilder.opprettSøknadsbehandlingUnderBehandlingMedAvslag(
        tac: TestApplicationContext,
        fnr: Fnr = Fnr.random(),
        saksbehandler: Saksbehandler = saksbehandler(),
        fritekstTilVedtaksbrev: FritekstTilVedtaksbrev? = null,
        begrunnelseVilkårsvurdering: Begrunnelse? = null,
        avslagsgrunner: NonEmptySet<Avslagsgrunnlag> = nonEmptySetOf(Avslagsgrunnlag.DeltarIkkePåArbeidsmarkedstiltak),
        clock: Clock = fixedClock,
        sakId: SakId? = null,
        tiltaksdeltakelse: TiltaksdeltakelseIntern = tac.tiltaksdeltakelse(),
    ): Triple<Sak, Søknad, Søknadsbehandling> {
        val (sak, søknad, behandling) = opprettSøknadsbehandlingUnderBehandling(
            tac = tac,
            fnr = fnr,
            saksbehandler = saksbehandler,
            clock = clock,
            sakId = sakId,
            tiltaksdeltakelse = tiltaksdeltakelse,
        )

        val (oppdatertSak, oppdatertBehandling) = oppdaterSøknadsbehandlingAvslag(
            tac = tac,
            sakId = sak.id,
            behandlingId = behandling.id,
            saksbehandler = saksbehandler,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev?.verdi,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering?.verdi,
            avslagsgrunner = avslagsgrunner,
        )

        return Triple(oppdatertSak, søknad, oppdatertBehandling as Søknadsbehandling)
    }
}
