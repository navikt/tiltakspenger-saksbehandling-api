package no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett

import arrow.core.Tuple5
import io.ktor.server.testing.ApplicationTestBuilder
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForOpphør
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.route.RammebehandlingDTOJson
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.beslutter
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.innvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother.saksbehandler
import no.nav.tiltakspenger.saksbehandling.routes.JobberEtterIverksettelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingOmgjøring
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.iverksettSøknadsbehandlingOgStartRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterOmgjøringInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterOmgjøringOpphør
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.oppdaterRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.sendRevurderingTilBeslutningForBehandlingId
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingInnvilgelse
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingOmgjøring
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.startRevurderingStans
import no.nav.tiltakspenger.saksbehandling.routes.RouteBehandlingBuilder.taRammebehandlinger
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknad
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.vedtak.Rammevedtak
import java.time.LocalDate

interface IverksettRevurderingBuilder {
    /**
     * Oppretter kun ny sak hvis sakId er null.
     * Oppretter alltid ny søknad med søknadsbehandling.
     *
     * @param fnr ignoreres hvis sakId er satt
     * */
    suspend fun ApplicationTestBuilder.iverksettSøknadsbehandlingOgRevurderingInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        søknadsbehandlingInnvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        revurderingInnvilgelsesperioder: Innvilgelsesperioder = søknadsbehandlingInnvilgelsesperioder,
        // Utledes fra periodene slik at revurderingen gjelder samme deltakelse som innvilgelsen; en frisk deltakelse ville fått ny id.
        oppdatertTiltaksdeltakelse: TiltaksdeltakelseIntern = revurderingInnvilgelsesperioder.valgteTiltaksdeltagelser.verdier.flatten().distinct().single(),
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        barnetilleggRevurdering: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Tuple5<Sak, Søknad, Rammevedtak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, søknad, søknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingInnvilgelse(
            tac = tac,
            søknadsbehandlingInnvilgelsesperioder = søknadsbehandlingInnvilgelsesperioder,
            oppdatertTiltaksdeltakelse = oppdatertTiltaksdeltakelse,
            saksbehandler = saksbehandler,
            beslutter = beslutter,
            fnr = fnr,
            sakId = sakId,
        )

        oppdaterRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            saksbehandler = saksbehandler,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            innvilgelsesperioder = revurderingInnvilgelsesperioder,
            barnetillegg = barnetilleggRevurdering,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtakRevurdering, _, jsonResponse) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
        )!!

        return Tuple5(
            oppdatertSak,
            søknad,
            søknadsbehandling,
            rammevedtakRevurdering,
            jsonResponse,
        )
    }

    /**
     * Oppretter kun ny sak hvis sakId er null.
     * Oppretter alltid ny søknad med søknadsbehandling.
     *
     * @param fnr ignoreres hvis sakId er satt
     * */
    suspend fun ApplicationTestBuilder.iverksettSøknadsbehandlingOgRevurderingStans(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        stansFraOgMed: LocalDate = innvilgelsesperioder.totalPeriode.fraOgMed,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Tuple5<Sak, Søknad, Rammevedtak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, søknad, søknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingStans(
            tac = tac,
            saksbehandler = saksbehandler,
            beslutter = beslutter,
            fnr = fnr,
            sakId = sakId,
            innvilgelsesperioder = innvilgelsesperioder,
        )

        oppdaterRevurderingStans(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            saksbehandler = saksbehandler,
            begrunnelseVilkårsvurdering = null,
            fritekstTilVedtaksbrev = null,
            valgteHjemler = setOf(HjemmelForStans.Alder),
            stansFraOgMed = stansFraOgMed,
            harValgtStansFraFørsteDagSomGirRett = false,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtakRevurdering, _, jsonResponse) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
        )!!

        return Tuple5(
            oppdatertSak,
            søknad,
            søknadsbehandling,
            rammevedtakRevurdering,
            jsonResponse,
        )
    }

    /**
     * Oppretter kun ny sak hvis sakId er null.
     * Oppretter alltid ny søknad med søknadsbehandling.
     *
     * @param fnr ignoreres hvis sakId er satt
     * */
    suspend fun ApplicationTestBuilder.iverksettSøknadsbehandlingOgOmgjøringInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId? = null,
        fnr: Fnr = Fnr.random(),
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        søknadsbehandlingInnvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        omgjøringInnvilgelsesperioder: Innvilgelsesperioder = søknadsbehandlingInnvilgelsesperioder,
        omgjøringVedtaksperiode: Periode? = null,
        barnetilleggRevurdering: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Tuple5<Sak, Søknad, Rammevedtak, Rammevedtak, RammebehandlingDTOJson>? {
        val (sak, søknad, søknadsbehandling, revurdering) = iverksettSøknadsbehandlingOgStartRevurderingOmgjøring(
            tac = tac,
            søknadsbehandlingInnvilgelsesperioder = søknadsbehandlingInnvilgelsesperioder,
            saksbehandler = saksbehandler,
            beslutter = beslutter,
            fnr = fnr,
            sakId = sakId,
        )!!

        oppdaterOmgjøringInnvilgelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            innvilgelsesperioder = omgjøringInnvilgelsesperioder,
            barnetillegg = barnetilleggRevurdering,
            saksbehandler = saksbehandler,
            vedtaksperiode = omgjøringVedtaksperiode ?: søknadsbehandling.periode,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtakRevurdering, _, jsonResponse) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
        )!!

        return Tuple5(
            oppdatertSak,
            søknad,
            søknadsbehandling,
            rammevedtakRevurdering,
            jsonResponse,
        )
    }

    /**
     * Oppretter en revurdering til omgjøring med innvilgelse og iverksetter den.
     * Merk: Denne oppretter ikke sak, søknad eller søknadsbehandlingen.
     */
    suspend fun ApplicationTestBuilder.iverksettOmgjøringInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId,
        rammevedtakIdSomOmgjøres: VedtakId,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        barnetilleggRevurdering: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        vedtaksperiode: Periode = tac.behandlingContext.rammevedtakRepo.hentForVedtakId(
            rammevedtakIdSomOmgjøres,
        )!!.gjeldendeTotalPeriode!!,
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
        jobber: JobberEtterIverksettelse = JobberEtterIverksettelse(),
    ): Triple<Sak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, revurdering, _) = startRevurderingOmgjøring(
            tac = tac,
            sakId = sakId,
            rammevedtakIdSomOmgjøres = rammevedtakIdSomOmgjøres,
            saksbehandler = saksbehandler,
        )!!

        oppdaterOmgjøringInnvilgelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            innvilgelsesperioder = innvilgelsesperioder,
            barnetillegg = barnetilleggRevurdering,
            saksbehandler = saksbehandler,
            vedtaksperiode = vedtaksperiode,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtak, _, jsonResponseForIverksettRevurdering) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
            jobber = jobber,
        )!!

        return Triple(
            oppdatertSak,
            rammevedtak,
            jsonResponseForIverksettRevurdering,
        )
    }

    suspend fun ApplicationTestBuilder.iverksettOmgjøringInnvilgelseForBehandlingId(
        tac: TestApplicationContext,
        sakId: SakId,
        rammevedtakIdSomOmgjøres: VedtakId,
        behandlingId: RammebehandlingId,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        barnetilleggRevurdering: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        vedtaksperiode: Periode = tac.behandlingContext.rammevedtakRepo.hentForVedtakId(
            rammevedtakIdSomOmgjøres,
        )!!.gjeldendeTotalPeriode!!,
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Triple<Sak, Rammevedtak, RammebehandlingDTOJson> {
        oppdaterOmgjøringInnvilgelse(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            innvilgelsesperioder = innvilgelsesperioder,
            barnetillegg = barnetilleggRevurdering,
            saksbehandler = saksbehandler,
            vedtaksperiode = vedtaksperiode,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            saksbehandler = saksbehandler,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sakId to behandlingId), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtak, _, jsonResponseForIverksettRevurdering) = iverksettForBehandlingId(
            tac = tac,
            sakId = sakId,
            behandlingId = behandlingId,
            beslutter = beslutter,
        )!!

        return Triple(
            oppdatertSak,
            rammevedtak,
            jsonResponseForIverksettRevurdering,
        )
    }

    /**
     * Oppretter en revurdering til omgjøring og iverksetter den.
     * Merk: Denne oppretter ikke sak, søknad eller søknadsbehandlingen.
     */
    suspend fun ApplicationTestBuilder.iverksettOmgjøringOpphør(
        tac: TestApplicationContext,
        sakId: SakId,
        rammevedtakIdSomOmgjøres: VedtakId,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        vedtaksperiode: Periode? = null,
        valgteHjemler: Set<HjemmelForOpphør> = setOf(HjemmelForOpphør.DeltarIkkePåArbeidsmarkedstiltak),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Triple<Sak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, revurdering, _) = startRevurderingOmgjøring(
            tac = tac,
            sakId = sakId,
            rammevedtakIdSomOmgjøres = rammevedtakIdSomOmgjøres,
            saksbehandler = saksbehandler,
        )!!

        oppdaterOmgjøringOpphør(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            saksbehandler = saksbehandler,
            vedtaksperiode = vedtaksperiode ?: revurdering.vedtaksperiode!!,
            valgteHjemler = valgteHjemler,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtak, _, jsonResponseForIverksettRevurdering) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
        )!!

        return Triple(
            oppdatertSak,
            rammevedtak,
            jsonResponseForIverksettRevurdering,
        )
    }

    /**
     * Oppretter en revurdering til stans og iverksetter den.
     * Merk: Denne oppretter ikke sak, søknad eller søknadsbehandlingen.
     */
    suspend fun ApplicationTestBuilder.iverksettRevurderingStans(
        tac: TestApplicationContext,
        sakId: SakId,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
        stansFraOgMed: LocalDate? = null,
        harValgtStansFraFørsteDagSomGirRett: Boolean = stansFraOgMed == null,
        valgteHjemler: Set<HjemmelForStans> = setOf(HjemmelForStans.DeltarIkkePåArbeidsmarkedstiltak),
        jobber: JobberEtterIverksettelse = JobberEtterIverksettelse(),
    ): Triple<Sak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, revurdering, _) = startRevurderingStans(
            tac = tac,
            sakId = sakId,
            saksbehandler = saksbehandler,
        )!!

        oppdaterRevurderingStans(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            saksbehandler = saksbehandler,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            stansFraOgMed = stansFraOgMed,
            harValgtStansFraFørsteDagSomGirRett = harValgtStansFraFørsteDagSomGirRett,
            valgteHjemler = valgteHjemler,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            saksbehandler = saksbehandler,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtak, _, jsonResponseForIverksettRevurdering) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
            jobber = jobber,
        )!!

        return Triple(
            oppdatertSak,
            rammevedtak,
            jsonResponseForIverksettRevurdering,
        )
    }

    /**
     * Oppretter en revurdering til omgjøring og iverksetter den.
     * Merk: Denne oppretter ikke sak, søknad eller søknadsbehandlingen.
     */
    suspend fun ApplicationTestBuilder.iverksettRevurderingInnvilgelse(
        tac: TestApplicationContext,
        sakId: SakId,
        saksbehandler: Saksbehandler = saksbehandler(),
        beslutter: Saksbehandler = beslutter(),
        innvilgelsesperioder: Innvilgelsesperioder = innvilgelsesperioder(),
        barnetilleggRevurdering: Barnetillegg = Barnetillegg.utenBarnetillegg(),
        fritekstTilVedtaksbrev: String? = "brevtekst revurdering",
        begrunnelseVilkårsvurdering: String? = "begrunnelse revurdering",
    ): Triple<Sak, Rammevedtak, RammebehandlingDTOJson> {
        val (sak, revurdering, _) = startRevurderingInnvilgelse(
            tac = tac,
            sakId = sakId,
            saksbehandler = saksbehandler,
        )

        oppdaterRevurderingInnvilgelse(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            fritekstTilVedtaksbrev = fritekstTilVedtaksbrev,
            begrunnelseVilkårsvurdering = begrunnelseVilkårsvurdering,
            innvilgelsesperioder = innvilgelsesperioder,
            barnetillegg = barnetilleggRevurdering,
            saksbehandler = saksbehandler,
        )

        sendRevurderingTilBeslutningForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
        )

        taRammebehandlinger(tac, behandlinger = listOf(sak.id to revurdering.id), saksbehandler = beslutter())

        val (oppdatertSak, rammevedtak, _, jsonResponseForIverksettRevurdering) = iverksettForBehandlingId(
            tac = tac,
            sakId = sak.id,
            behandlingId = revurdering.id,
            beslutter = beslutter,
        )!!

        return Triple(
            oppdatertSak,
            rammevedtak,
            jsonResponseForIverksettRevurdering,
        )
    }
}
