package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.common.random
import no.nav.tiltakspenger.libs.dato.norskDatoFormatter
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.periode.til
import no.nav.tiltakspenger.saksbehandling.barnetillegg.Barnetillegg
import no.nav.tiltakspenger.saksbehandling.behandling.domene.HjemmelForStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Søknadsbehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskOmgjøring.finnOmgjøringsperiodeVedAvkortetSluttdato
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskStans.AutomatiskStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskStans.utledAutomatiskStans
import no.nav.tiltakspenger.saksbehandling.behandling.domene.iverksett.iverksett
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando.Stans.ValgtStansFraOgMed
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.oppdater
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.oppdaterInnvilgelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ta.taBehandling
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.tilBeslutning
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltakDeltakerstatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.AutomatiskOpprettetRevurderingGrunn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.AndreEndringer
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.AvbruttDeltakelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.Avkortet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.AvsluttetSomForventet
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.EndretDeltakelsesmengde
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.EndretSluttdato
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.EndretStartdato
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.EndretStatus
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.Forlengelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.TiltaksdeltakerEndring.IkkeAktuellDeltakelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.Endret
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.EndretMedÅpenUbestemtRevurdering
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.VurdertTiltaksdeltakerEndring.IngenEndring
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.medPeriode
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.tilLibsDeltakelse
import no.nav.tiltakspenger.saksbehandling.vedtak.opprettRammevedtak
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.LocalDate

class SakFinnEndringerMotGjeldendeVedtakTest {
    private val clock = fixedClock
    private val iDag = LocalDate.now(clock)
    private val deltakelse = ObjectMother.tiltaksdeltakelse(
        fom = iDag.minusMonths(2),
        tom = iDag.plusMonths(1),
        dagerPrUke = 2F,
        prosent = 50F,
    )

    @Test
    fun `uendret deltakelse gir ingen endringer`() {
        sakMedInnvilgelse().vurderMotGjeldendeVedtak(deltakelse) shouldBe IngenEndring
    }

    @Test
    fun `deltakelse som ikke er innvilget gir ingen endringer`() {
        sakMedInnvilgelse().finnEndringerForDeltakelse(
            tiltaksdeltakerId = TiltaksdeltakerId.random(),
            oppdatertDeltakelse = deltakelse.copy(deltakelseProsent = 60F).tilLibsDeltakelse(),
            clock = clock,
        ) shouldBe IngenEndring
    }

    @Test
    fun `endret deltakelsesmengde sammenlignes med gjeldende vedtak`() {
        sakMedInnvilgelse().finnEndringer(deltakelse.copy(deltakelseProsent = 60F, antallDagerPerUke = 3F)) shouldBe
            AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 3F))
    }

    @Test
    fun `fulltid angitt med andre verdier enn i gjeldende vedtak gir ingen endringer`() {
        val fulltid = deltakelse.copy(deltakelseProsent = 100F, antallDagerPerUke = 5F)
        val sak = sakMedInnvilgelse(opprinnelig = fulltid)

        sak.vurderMotGjeldendeVedtak(fulltid.copy(deltakelseProsent = null)) shouldBe IngenEndring
        sak.vurderMotGjeldendeVedtak(fulltid.copy(antallDagerPerUke = null)) shouldBe IngenEndring
        sak.vurderMotGjeldendeVedtak(fulltid.copy(deltakelseProsent = null, antallDagerPerUke = null, deltidsprosentGjennomforing = 100.0)) shouldBe
            IngenEndring
        sak.finnEndringer(fulltid.copy(antallDagerPerUke = 3F)) shouldBe
            AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(100F, 3F))
    }

    @Test
    fun `deltidsprosenten på gjennomføringen sammenlignes med gjeldende vedtak når deltakelsen mangler egen prosent`() {
        val sak = sakMedInnvilgelse()

        sak.vurderMotGjeldendeVedtak(deltakelse.copy(deltakelseProsent = null, deltidsprosentGjennomforing = 50.0)) shouldBe IngenEndring
        sak.finnEndringer(deltakelse.copy(deltakelseProsent = null, deltidsprosentGjennomforing = 60.0)) shouldBe
            AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F))
    }

    @Test
    fun `forlenget deltakelse gir forlengelse`() {
        val nySluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)

        sakMedInnvilgelse().finnEndringer(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBe Forlengelse(nySluttdato)
    }

    @Test
    fun `deltakelse som er stanset i hele perioden gir ingen endringer`() {
        val sak = sakMedInnvilgelse().medStans(stansFraOgMed = deltakelse.periode.fraOgMed!!)

        sak.vurderMotGjeldendeVedtak(deltakelse.copy(deltakelseProsent = 60F)) shouldBe IngenEndring
        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(tilOgMed = iDag.minusDays(1))) shouldBe IngenEndring
    }

    @Test
    fun `avkortet sluttdato er bare relevant dersom den berører de gjenværende innvilgede periodene etter stans`() {
        val sak = sakMedInnvilgelse().medStans(stansFraOgMed = iDag)

        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(1))) shouldBe Avkortet(iDag.minusWeeks(1))
        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(tilOgMed = iDag)) shouldBe IngenEndring
    }

    @Test
    fun `avkortet sluttdato er bare relevant dersom den berører de innvilgede periodene`() {
        val sak = sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.minusMonths(1))

        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(1))) shouldBe IngenEndring
        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(6))) shouldBe Avkortet(iDag.minusWeeks(6))
    }

    @Test
    fun `avkortet sluttdato gir avkortet når deltakelsen har status deltar, også når den er passert`() {
        val sak = sakMedInnvilgelse()
        val nySluttdato = iDag.plusWeeks(1)

        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBe Avkortet(nySluttdato)
        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = iDag)) shouldBe Avkortet(iDag)
        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(1))) shouldBe Avkortet(iDag.minusWeeks(1))
        sak.finnEndringer(
            deltakelse.medPeriode(tilOgMed = nySluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Deltar),
        ) shouldBe Avkortet(nySluttdato)
    }

    @Test
    fun `avkortet sluttdato gir andre endringer sammen med andre relevante endringer eller annen status enn deltar`() {
        val opprinnelig = deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.HarSluttet)
        val sak = sakMedInnvilgelse(opprinnelig = opprinnelig)
        val nySluttdato = iDag.plusWeeks(1)

        sak.finnEndringer(opprinnelig.medPeriode(tilOgMed = nySluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Deltar)) shouldBe
            Avkortet(nySluttdato)
        sak.finnEndringer(opprinnelig.medPeriode(tilOgMed = nySluttdato)) shouldBe
            AndreEndringer(endretSluttdato = EndretSluttdato(nySluttdato))
        sak.finnEndringer(
            opprinnelig.medPeriode(tilOgMed = nySluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Deltar, deltakelseProsent = 60F),
        ) shouldBe AndreEndringer(
            endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F),
            endretSluttdato = EndretSluttdato(nySluttdato),
            endretStatus = EndretStatus(TiltakDeltakerstatus.Deltar),
        )
    }

    @Test
    fun `ny status eller forlengelse etter stans fra i dag gir ingen endringer`() {
        val sak = sakMedInnvilgelse().medStans(stansFraOgMed = iDag)

        sak.vurderMotGjeldendeVedtak(
            deltakelse.medPeriode(tilOgMed = iDag.minusDays(1)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt),
        ) shouldBe IngenEndring
        sak.vurderMotGjeldendeVedtak(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell)) shouldBe IngenEndring
        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(tilOgMed = deltakelse.periode.tilOgMed!!.plusMonths(1))) shouldBe IngenEndring
    }

    @Test
    fun `endret deltakelsesmengde etter stans fra i dag gir ingen endringer`() {
        sakMedInnvilgelse().medStans(stansFraOgMed = iDag)
            .vurderMotGjeldendeVedtak(deltakelse.copy(deltakelseProsent = 60F)) shouldBe IngenEndring
    }

    @Test
    fun `avsluttet status med passert sluttdato gir avsluttet som forventet`() {
        val opprinnelig = deltakelse.medPeriode(tilOgMed = iDag.minusDays(1))
        val sak = sakMedInnvilgelse(opprinnelig = opprinnelig)

        sak.finnEndringer(opprinnelig.copy(deltakelseStatus = TiltakDeltakerstatus.HarSluttet)) shouldBe AvsluttetSomForventet
        sak.finnEndringer(opprinnelig.copy(deltakelseStatus = TiltakDeltakerstatus.Fullført)) shouldBe AvsluttetSomForventet
    }

    @Test
    fun `avsluttet status med sluttdato frem i tid gir endret status`() {
        sakMedInnvilgelse().finnEndringer(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.HarSluttet)) shouldBe
            AndreEndringer(endretStatus = EndretStatus(TiltakDeltakerstatus.HarSluttet))
    }

    @Test
    fun `avbrutt og ikke aktuell status gir egne utfall`() {
        val sak = sakMedInnvilgelse()

        sak.finnEndringer(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)) shouldBe AvbruttDeltakelse
        sak.finnEndringer(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell)) shouldBe IkkeAktuellDeltakelse
    }

    @Test
    fun `senere startdato er bare relevant dersom den berører de innvilgede periodene`() {
        val nyStartdato = deltakelse.periode.fraOgMed!!.plusWeeks(1)

        sakMedInnvilgelse().finnEndringer(deltakelse.medPeriode(fraOgMed = nyStartdato)) shouldBe
            AndreEndringer(endretStartdato = EndretStartdato(nyStartdato))
        sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!!.plusMonths(1) til deltakelse.periode.tilOgMed!!)
            .vurderMotGjeldendeVedtak(deltakelse.medPeriode(fraOgMed = nyStartdato)) shouldBe IngenEndring
    }

    @Test
    fun `tidligere startdato gir endret startdato`() {
        val nyStartdato = deltakelse.periode.fraOgMed!!.minusWeeks(1)

        sakMedInnvilgelse().finnEndringer(deltakelse.medPeriode(fraOgMed = nyStartdato)) shouldBe
            AndreEndringer(endretStartdato = EndretStartdato(nyStartdato))
    }

    @Test
    fun `tidligere startdato samtidig med forlengelse gir andre endringer`() {
        val nyStartdato = deltakelse.periode.fraOgMed!!.minusWeeks(1)
        val nySluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)

        sakMedInnvilgelse().finnEndringer(
            deltakelse.medPeriode(fraOgMed = nyStartdato, tilOgMed = nySluttdato),
        ) shouldBe AndreEndringer(
            endretStartdato = EndretStartdato(nyStartdato),
            endretSluttdato = EndretSluttdato(nySluttdato),
        )
    }

    @Test
    fun `åpen sluttdato gir endret sluttdato`() {
        sakMedInnvilgelse().finnEndringer(deltakelse.medPeriode(tilOgMed = null)) shouldBe
            AndreEndringer(endretSluttdato = EndretSluttdato(null))
    }

    @Test
    fun `forlengelse med endret deltakelsesmengde gir forlengelse med mengde`() {
        val nySluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)

        sakMedInnvilgelse().finnEndringer(deltakelse.medPeriode(tilOgMed = nySluttdato).copy(deltakelseProsent = 60F)) shouldBe
            Forlengelse(nySluttdato, EndretDeltakelsesmengde(60F, 2F))
    }

    @Test
    fun `endret deltakelsesmengde etter at innvilgelsen er utløpt sammenlignes med siste innvilgede periode`() {
        val opprinnelig = deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(1))

        sakMedInnvilgelse(opprinnelig = opprinnelig).finnEndringer(opprinnelig.copy(deltakelseProsent = 60F)) shouldBe
            AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F))
    }

    @Test
    fun `deltakelsesmengden sammenlignes med vedtakene som gjelder fra og med i dag`() {
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag til deltakelse.periode.tilOgMed!!,
            innvilgetDeltakelse = deltakelse.copy(deltakelseProsent = 60F),
        )

        sak.vurderMotGjeldendeVedtak(deltakelse.copy(deltakelseProsent = 60F)) shouldBe IngenEndring
        sak.finnEndringer(deltakelse) shouldBe AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(50F, 2F))
    }

    @Test
    fun `sluttdatoen sammenlignes med vedtaket som innvilger slutten av deltakelsen`() {
        val forlengetSluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag til forlengetSluttdato,
            innvilgetDeltakelse = deltakelse.medPeriode(tilOgMed = forlengetSluttdato),
        )

        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(tilOgMed = forlengetSluttdato)) shouldBe IngenEndring
        sak.finnEndringer(deltakelse.medPeriode(tilOgMed = forlengetSluttdato.plusMonths(1))) shouldBe
            Forlengelse(forlengetSluttdato.plusMonths(1))
        sak.finnEndringer(deltakelse) shouldBe Avkortet(deltakelse.periode.tilOgMed!!)
    }

    @Test
    fun `startdatoen sammenlignes med vedtaket som innvilger starten av deltakelsen`() {
        val tidligereStartdato = deltakelse.periode.fraOgMed!!.minusWeeks(2)
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = tidligereStartdato til iDag.minusMonths(1),
            innvilgetDeltakelse = deltakelse.medPeriode(fraOgMed = tidligereStartdato),
        )

        sak.vurderMotGjeldendeVedtak(deltakelse.medPeriode(fraOgMed = tidligereStartdato)) shouldBe IngenEndring
        sak.finnEndringer(deltakelse) shouldBe
            AndreEndringer(endretStartdato = EndretStartdato(deltakelse.periode.fraOgMed))
    }

    @Test
    fun `endret deltakelsesmengde gir omgjøring av vedtaket`() {
        val sak = sakMedInnvilgelse()

        sak.vurder(deltakelse.copy(deltakelseProsent = 60F)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(sak.rammevedtaksliste.verdi.single().id)
    }

    @Test
    fun `forlengelse etter siste dag med rett gir forlengelse av vedtaket`() {
        val sak = sakMedInnvilgelse()

        sak.vurder(deltakelse.medPeriode(tilOgMed = deltakelse.periode.tilOgMed!!.plusMonths(1)))
            .automatiskRevurdering shouldBe AutomatiskRevurderingAvEndring.Forlengelse(sak.rammevedtaksliste.verdi.single().id)
    }

    @Test
    fun `forlengelse når innvilgelsen sluttet før deltakelsen gir ubestemt revurdering`() {
        val sluttdato = deltakelse.periode.tilOgMed!!
        val sak = sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til sluttdato.minusWeeks(2))
        val nySluttdato = sluttdato.plusMonths(1)

        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBeEksakt
            Endret(Forlengelse(nySluttdato), AutomatiskRevurderingAvEndring.Ubestemt)
    }

    @Test
    fun `avbrudd gir stans eller opphør`() {
        val sak = sakMedInnvilgelse()
        val avbrutt = deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)

        sak.vurder(avbrutt).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.StansEllerOpphør
        sak.vurder(avbrutt.medPeriode(tilOgMed = iDag.minusWeeks(1))).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.StansEllerOpphør
        sak.vurder(avbrutt.medPeriode(tilOgMed = iDag.minusDays(1))) shouldBeEksakt
            Endret(AvbruttDeltakelse, AutomatiskRevurderingAvEndring.StansEllerOpphør)
    }

    @Test
    fun `avbrudd samtidig med endret startdato eller deltakelsesmengde gir andre endringer og omgjøring`() {
        val sak = sakMedInnvilgelse()
        val vedtak = sak.rammevedtaksliste.verdi.single()
        val sluttdato = iDag.minusWeeks(1)
        val senereStartdato = deltakelse.periode.fraOgMed!!.plusWeeks(1)
        val avbrutt = deltakelse.medPeriode(tilOgMed = sluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)

        sak.vurder(avbrutt.copy(deltakelseProsent = 60F)) shouldBeEksakt Endret(
            endring = AndreEndringer(
                endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F),
                endretSluttdato = EndretSluttdato(sluttdato),
                endretStatus = EndretStatus(TiltakDeltakerstatus.Avbrutt),
            ),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(vedtak.id),
        )
        sak.vurder(avbrutt.medPeriode(fraOgMed = senereStartdato)) shouldBeEksakt Endret(
            endring = AndreEndringer(
                endretStartdato = EndretStartdato(senereStartdato),
                endretSluttdato = EndretSluttdato(sluttdato),
                endretStatus = EndretStatus(TiltakDeltakerstatus.Avbrutt),
            ),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(vedtak.id),
        )
        sak.vurder(deltakelse.medPeriode(tilOgMed = sluttdato).copy(deltakelseProsent = 60F)) shouldBeEksakt Endret(
            endring = AndreEndringer(
                endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F),
                endretSluttdato = EndretSluttdato(sluttdato),
            ),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(vedtak.id),
        )
    }

    @Test
    fun `avbrudd med senere sluttdato og endret deltakelsesmengde gir ikke forlengelse`() {
        val sak = sakMedInnvilgelse()
        val nySluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)
        val avbrutt = deltakelse.medPeriode(tilOgMed = nySluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)

        sak.vurder(avbrutt) shouldBeEksakt Endret(AvbruttDeltakelse, AutomatiskRevurderingAvEndring.StansEllerOpphør)
        sak.vurder(avbrutt.copy(deltakelseProsent = 60F)) shouldBeEksakt Endret(
            endring = AndreEndringer(
                endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F),
                endretSluttdato = EndretSluttdato(nySluttdato),
                endretStatus = EndretStatus(TiltakDeltakerstatus.Avbrutt),
            ),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(sak.rammevedtaksliste.verdi.single().id),
        )
    }

    /**
     * Uten avkortet sluttdato gjelder avbruddet fra i dag, i det andre vedtaket, mens den senere startdatoen berører det første.
     */
    @Test
    fun `avbrudd og endret startdato som berører hvert sitt vedtak gir omgjøring uten vedtak`() {
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag til deltakelse.periode.tilOgMed!!,
            innvilgetDeltakelse = deltakelse,
        )
        val senereStartdato = deltakelse.periode.fraOgMed!!.plusWeeks(1)

        sak.vurder(deltakelse.medPeriode(fraOgMed = senereStartdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)) shouldBeEksakt
            Endret(
                endring = AndreEndringer(
                    endretStartdato = EndretStartdato(senereStartdato),
                    endretStatus = EndretStatus(TiltakDeltakerstatus.Avbrutt),
                ),
                automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(null),
            )
    }

    @Test
    fun `avkortet sluttdato gir omgjøring av vedtaket som kan behandles automatisk`() {
        val sak = sakMedInnvilgelse()
        val vedtak = sak.rammevedtaksliste.verdi.single()

        listOf(iDag.minusWeeks(1), iDag, iDag.plusWeeks(1)).forEach { nySluttdato ->
            sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)).let {
                it.endring shouldBe Avkortet(nySluttdato)
                it.automatiskRevurdering shouldBe AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(vedtak.id)
            }
        }
    }

    /**
     * Er ny sluttdato innvilget i et tidligere vedtak enn de avkortede dagene, startes omgjøringen fra det tidligere vedtaket.
     * Vedtaksperioden dekker da også det senere vedtaket, se [finnOmgjøringsperiodeVedAvkortetSluttdato].
     */
    @Test
    fun `avkortet sluttdato i et tidligere vedtak gir omgjøring av det tidligere og det senere vedtaket som kan behandles automatisk`() {
        val andreInnvilgelseFraOgMed = iDag.plusWeeks(1)
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = andreInnvilgelseFraOgMed til deltakelse.periode.tilOgMed!!,
            innvilgetDeltakelse = deltakelse,
        )
        val (førsteVedtak, andreVedtak) = sak.rammevedtaksliste.verdi

        listOf(iDag.minusWeeks(1), iDag, andreInnvilgelseFraOgMed.minusDays(1)).forEach { nySluttdato ->
            sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBeEksakt Endret(
                endring = Avkortet(nySluttdato),
                automatiskRevurdering = AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(førsteVedtak.id),
            )
            sak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, nySluttdato)
                .getOrFail().vedtaksperiode shouldBe deltakelse.periode
        }
        sak.vurder(deltakelse.medPeriode(tilOgMed = andreInnvilgelseFraOgMed)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(andreVedtak.id)
        sak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, andreInnvilgelseFraOgMed)
            .getOrFail().vedtaksperiode shouldBe (andreInnvilgelseFraOgMed til deltakelse.periode.tilOgMed!!)
    }

    /**
     * Et vedtak som innvilger midt i et annet vedtak, gjør at det andre vedtaket gjelder både før og etter.
     * Med ny sluttdato i det midterste vedtaket ville omgjøringen bare omgjort deler av det andre vedtaket.
     * En passert sluttdato vurderes da som et avbrudd, og ellers som en omgjøring uten vedtak siden flere vedtak berøres.
     */
    @Test
    fun `avkortet sluttdato som ville omgjort deler av et vedtak omgjøres ikke automatisk`() {
        val fremtidigSak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag til iDag.plusWeeks(2),
            innvilgetDeltakelse = deltakelse,
        )
        val passertSak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag.minusWeeks(3) til iDag.minusWeeks(1),
            innvilgetDeltakelse = deltakelse,
        )

        fremtidigSak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, iDag.plusWeeks(1)) shouldBe
            ManueltBehandlesGrunn.OMGJORING_OMGJOR_DELER_AV_VEDTAK.left()
        fremtidigSak.vurder(deltakelse.medPeriode(tilOgMed = iDag.plusWeeks(1))) shouldBeEksakt
            Endret(Avkortet(iDag.plusWeeks(1)), AutomatiskRevurderingAvEndring.Omgjøring(null))
        passertSak.vurder(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(2))) shouldBeEksakt
            Endret(Avkortet(iDag.minusWeeks(2)), AutomatiskRevurderingAvEndring.StansEllerOpphør)
    }

    @Test
    fun `avkortet sluttdato som ville omgjort dager uten vedtak omgjøres ikke automatisk`() {
        val sak = sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.plusWeeks(1))
            .medInnvilgelse(innvilgelsesperiode = iDag.plusWeeks(3) til deltakelse.periode.tilOgMed!!, innvilgetDeltakelse = deltakelse)

        sak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, iDag.plusDays(3)) shouldBe
            ManueltBehandlesGrunn.OMGJORING_VEDTAKSPERIODEN_HAR_DAGER_UTEN_VEDTAK.left()
        sak.vurder(deltakelse.medPeriode(tilOgMed = iDag.plusDays(3))) shouldBeEksakt
            Endret(Avkortet(iDag.plusDays(3)), AutomatiskRevurderingAvEndring.Omgjøring(null))
    }

    @Test
    fun `avkortet sluttdato før innvilgelsen starter gir stans når den er passert og ellers omgjøring som følges opp manuelt`() {
        val fremtidigSak = sakMedInnvilgelse(innvilgelsesperiode = iDag.plusWeeks(2) til deltakelse.periode.tilOgMed!!)
        val passertSak = sakMedInnvilgelse(innvilgelsesperiode = iDag.minusWeeks(2) til deltakelse.periode.tilOgMed!!)

        fremtidigSak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, iDag.plusWeeks(1)) shouldBe
            ManueltBehandlesGrunn.OMGJORING_SLUTTDATO_ER_IKKE_INNVILGET.left()
        fremtidigSak.vurder(deltakelse.medPeriode(tilOgMed = iDag.plusWeeks(1))) shouldBeEksakt Endret(
            endring = Avkortet(iDag.plusWeeks(1)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(fremtidigSak.rammevedtaksliste.verdi.single().id),
        )
        passertSak.vurder(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(3))) shouldBeEksakt
            Endret(Avkortet(iDag.minusWeeks(3)), AutomatiskRevurderingAvEndring.StansEllerOpphør)
    }

    @Test
    fun `avkortet sluttdato når en annen deltakelse er innvilget etterpå gir omgjøring av vedtaket som kan behandles automatisk`() {
        val sluttdato = deltakelse.periode.tilOgMed!!
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = sluttdato.plusDays(1), tom = sluttdato.plusMonths(1))
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = annenDeltakelse.lukketPeriode!!,
            innvilgetDeltakelse = annenDeltakelse,
        )

        sak.vurder(deltakelse.medPeriode(tilOgMed = iDag.plusWeeks(1))).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(sak.rammevedtaksliste.verdi.first().id)
    }

    @Test
    fun `avsluttet deltakelse med passert sluttdato gir stans som kan behandles automatisk fra dagen etter sluttdato`() {
        val sluttdato = iDag.minusWeeks(1)

        sakMedInnvilgelse().utledStans(
            deltakelse.medPeriode(tilOgMed = sluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt),
        ) shouldBe AutomatiskStans(
            hjemmel = HjemmelForStans.DeltarIkkePåArbeidsmarkedstiltak,
            stansFraOgMed = ValgtStansFraOgMed.StansFraOgMed(sluttdato.plusDays(1)),
            begrunnelse = Begrunnelse.create(
                "Automatisk behandlet. Tiltaksdeltakelsen er registrert med status Avbrutt og sluttdato ${sluttdato.format(norskDatoFormatter)}. " +
                    "Tiltakspengene stanses fra og med ${sluttdato.plusDays(1).format(norskDatoFormatter)} fordi bruker ikke lenger deltar på arbeidsmarkedstiltak.",
            )!!,
            prioritering = null,
        ).right()
        listOf(TiltakDeltakerstatus.HarSluttet, TiltakDeltakerstatus.Fullført).forEach { status ->
            sakMedInnvilgelse().utledStans(deltakelse.medPeriode(tilOgMed = sluttdato).copy(deltakelseStatus = status))
                .getOrFail().stansFraOgMed shouldBe ValgtStansFraOgMed.StansFraOgMed(sluttdato.plusDays(1))
        }
        sakMedInnvilgelse().utledStans(deltakelse.medPeriode(tilOgMed = iDag).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt))
            .getOrFail().stansFraOgMed shouldBe ValgtStansFraOgMed.StansFraOgMed(iDag.plusDays(1))
    }

    @Test
    fun `stans som kan behandles automatisk fra første dag som gir rett når sluttdato er før innvilgelsen`() {
        val sak = sakMedInnvilgelse(innvilgelsesperiode = iDag.minusWeeks(2) til deltakelse.periode.tilOgMed!!)

        sak.utledStans(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(3)).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt))
            .getOrFail().stansFraOgMed shouldBe ValgtStansFraOgMed.StansFraFørsteDagSomGirRett
    }

    @Test
    fun `stans kan ikke behandles automatisk uten deltakelse, avsluttet status eller passert sluttdato`() {
        val sak = sakMedInnvilgelse()
        val avbrutt = deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)

        sak.utledAutomatiskStans(deltakelse.internDeltakelseId, nåtilstand = null, iDag = iDag) shouldBe
            nonEmptyListOf(ManueltBehandlesGrunn.STANS_FANT_IKKE_TILTAKSDELTAKELSE).left()
        sak.utledStans(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(1))) shouldBe
            nonEmptyListOf(ManueltBehandlesGrunn.STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET).left()
        sak.utledStans(avbrutt.medPeriode(tilOgMed = null)) shouldBe
            nonEmptyListOf(ManueltBehandlesGrunn.STANS_DELTAKELSEN_MANGLER_SLUTTDATO).left()
        sak.utledStans(avbrutt) shouldBe nonEmptyListOf(ManueltBehandlesGrunn.STANS_SLUTTDATO_ER_IKKE_PASSERT).left()
        sak.utledStans(avbrutt.medPeriode(tilOgMed = iDag.plusDays(1))) shouldBe
            nonEmptyListOf(ManueltBehandlesGrunn.STANS_SLUTTDATO_ER_IKKE_PASSERT).left()
    }

    @Test
    fun `stans kan ikke behandles automatisk uten rett etter sluttdato eller når andre deltakelser er innvilget etterpå`() {
        val sluttdato = iDag.minusWeeks(1)
        val avbrutt = deltakelse.medPeriode(tilOgMed = sluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = iDag, tom = iDag.plusMonths(1))

        sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til sluttdato).utledStans(avbrutt) shouldBe
            nonEmptyListOf(ManueltBehandlesGrunn.STANS_INGEN_INNVILGEDE_DAGER_ETTER_SLUTTDATO).left()
        sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.minusDays(1))
            .medInnvilgelse(innvilgelsesperiode = annenDeltakelse.lukketPeriode!!, innvilgetDeltakelse = annenDeltakelse)
            .utledStans(avbrutt) shouldBe nonEmptyListOf(ManueltBehandlesGrunn.STANS_ANDRE_DELTAKELSER_INNVILGET_ETTER_SLUTTDATO).left()
    }

    /**
     * Grunnene som kan vurderes uavhengig av hverandre, samles.
     * Sjekker som bygger på en sluttdato som mangler eller ikke er passert, hoppes over.
     */
    @Test
    fun `stans samler alle grunnene til manuell behandling`() {
        val sluttdato = iDag.minusWeeks(1)
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = iDag, tom = iDag.plusMonths(1))

        sakMedInnvilgelse().utledStans(deltakelse.medPeriode(tilOgMed = null)) shouldBe nonEmptyListOf(
            ManueltBehandlesGrunn.STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET,
            ManueltBehandlesGrunn.STANS_DELTAKELSEN_MANGLER_SLUTTDATO,
        ).left()
        sakMedInnvilgelse().utledStans(deltakelse) shouldBe nonEmptyListOf(
            ManueltBehandlesGrunn.STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET,
            ManueltBehandlesGrunn.STANS_SLUTTDATO_ER_IKKE_PASSERT,
        ).left()
        sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til sluttdato)
            .utledStans(deltakelse.medPeriode(tilOgMed = sluttdato)) shouldBe nonEmptyListOf(
            ManueltBehandlesGrunn.STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET,
            ManueltBehandlesGrunn.STANS_INGEN_INNVILGEDE_DAGER_ETTER_SLUTTDATO,
        ).left()
        sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.minusDays(1))
            .medInnvilgelse(innvilgelsesperiode = annenDeltakelse.lukketPeriode!!, innvilgetDeltakelse = annenDeltakelse)
            .utledStans(deltakelse.medPeriode(tilOgMed = sluttdato)) shouldBe nonEmptyListOf(
            ManueltBehandlesGrunn.STANS_DELTAKELSEN_ER_IKKE_AVSLUTTET,
            ManueltBehandlesGrunn.STANS_ANDRE_DELTAKELSER_INNVILGET_ETTER_SLUTTDATO,
        ).left()
    }

    @Test
    fun `avbrudd og avkortet sluttdato tilbake i tid i en innvilgelse som er passert`() {
        val sak = sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.minusMonths(1))
        val nySluttdato = iDag.minusWeeks(6)

        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)) shouldBeEksakt
            Endret(AvbruttDeltakelse, AutomatiskRevurderingAvEndring.StansEllerOpphør)
        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBeEksakt Endret(
            endring = Avkortet(nySluttdato),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(sak.rammevedtaksliste.verdi.single().id),
        )
    }

    /**
     * Uten en sluttdato som avkorter innvilgelsen gjelder avbruddet fra i dag, og da er det ingen innvilgede dager å stanse eller opphøre.
     */
    @Test
    fun `avbrudd uten avkortet sluttdato i en innvilgelse som er passert gir ubestemt revurdering`() {
        val sak = sakMedInnvilgelse(innvilgelsesperiode = deltakelse.periode.fraOgMed!! til iDag.minusMonths(1))

        sak.vurder(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)) shouldBeEksakt
            Endret(AvbruttDeltakelse, AutomatiskRevurderingAvEndring.Ubestemt)
    }

    @Test
    fun `ikke aktuell gir ubestemt revurdering`() {
        sakMedInnvilgelse().vurder(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell)) shouldBeEksakt
            Endret(IkkeAktuellDeltakelse, AutomatiskRevurderingAvEndring.Ubestemt)
    }

    @Test
    fun `ren statusendring gir omgjøring uten vedtak og avsluttet som forventet følges ikke opp`() {
        val opprinnelig = deltakelse.medPeriode(tilOgMed = iDag.minusDays(1))

        sakMedInnvilgelse().vurder(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.HarSluttet)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(null)
        sakMedInnvilgelse(opprinnelig = opprinnelig)
            .vurder(opprinnelig.copy(deltakelseStatus = TiltakDeltakerstatus.Fullført))
            .automatiskRevurdering.shouldBeNull()
    }

    @Test
    fun `relevant endring med åpen ubestemt revurdering legges til som grunn i den`() {
        val sak = sakMedInnvilgelse()
        val ubestemtRevurdering = sak.nyUbestemtRevurdering(grunnFor = deltakelse.internDeltakelseId)
        val forlenget = deltakelse.medPeriode(tilOgMed = deltakelse.periode.tilOgMed!!.plusMonths(1))
        val medUbestemtRevurdering = sak.leggTilRevurdering(ubestemtRevurdering)

        (
            medUbestemtRevurdering.vurderMotGjeldendeVedtak(forlenget) ==
                EndretMedÅpenUbestemtRevurdering(Forlengelse(forlenget.periode.tilOgMed!!), ubestemtRevurdering)
            ) shouldBe true
        medUbestemtRevurdering.vurderMotGjeldendeVedtak(deltakelse) shouldBe IngenEndring
    }

    @Test
    fun `med åpen ubestemt revurdering gir samme endring som sist tillagte grunn for deltakelsen ingen endringer`() {
        val sak = sakMedInnvilgelse()
        val ikkeAktuell = deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.IkkeAktuell)
        val grunnForDeltakelsen = sak.nyUbestemtRevurdering(grunnFor = deltakelse.internDeltakelseId)
        val grunnForAnnenDeltakelse = sak.nyUbestemtRevurdering(grunnFor = TiltaksdeltakerId.random())

        sak.leggTilRevurdering(grunnForDeltakelsen).vurderMotGjeldendeVedtak(ikkeAktuell) shouldBe IngenEndring
        (
            sak.leggTilRevurdering(grunnForAnnenDeltakelse).vurderMotGjeldendeVedtak(ikkeAktuell) ==
                EndretMedÅpenUbestemtRevurdering(IkkeAktuellDeltakelse, grunnForAnnenDeltakelse)
            ) shouldBe true
    }

    @Test
    fun `med åpen ubestemt revurdering legges ikke deltakelse avsluttet som forventet til som grunn`() {
        val opprinnelig = deltakelse.medPeriode(tilOgMed = iDag.minusDays(1))
        val sak = sakMedInnvilgelse(opprinnelig = opprinnelig)
        val medUbestemtRevurdering = sak.leggTilRevurdering(sak.nyUbestemtRevurdering(grunnFor = deltakelse.internDeltakelseId))

        medUbestemtRevurdering.vurder(opprinnelig.copy(deltakelseStatus = TiltakDeltakerstatus.Fullført)).endring shouldBe AvsluttetSomForventet
    }

    @Test
    fun `oppretter ikke revurdering når saken har en åpen behandling`() {
        val sak = sakMedInnvilgelse()
        val åpenRevurdering = ObjectMother.nyOpprettetRevurderingInnvilgelse(
            sakId = sak.id,
            saksnummer = sak.saksnummer,
            fnr = sak.fnr,
            clock = Clock.offset(clock, Duration.ofSeconds(30)),
        )

        sak.leggTilRevurdering(åpenRevurdering).vurder(deltakelse.copy(deltakelseProsent = 60F)) shouldBeEksakt
            Endret(
                endring = AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F)),
                automatiskRevurdering = null,
            )
    }

    @Test
    fun `omgjøring gis for vedtaket endringen berører når deltakelsen er innvilget i flere vedtak, og uten vedtak når flere berøres`() {
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = iDag til deltakelse.periode.tilOgMed!!,
            innvilgetDeltakelse = deltakelse,
        )
        val (førsteVedtak, andreVedtak) = sak.rammevedtaksliste.verdi
        val senereStartdato = deltakelse.periode.fraOgMed!!.plusWeeks(1)

        sak.vurder(deltakelse.copy(deltakelseProsent = 60F)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(andreVedtak.id)
        sak.vurder(deltakelse.medPeriode(tilOgMed = iDag.plusWeeks(1))).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(andreVedtak.id)
        sak.vurder(deltakelse.medPeriode(fraOgMed = senereStartdato)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(førsteVedtak.id)
        sak.vurder(deltakelse.medPeriode(fraOgMed = senereStartdato).copy(deltakelseProsent = 60F)).let {
            it.endring shouldBe AndreEndringer(
                endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F),
                endretStartdato = EndretStartdato(senereStartdato),
            )
            it.automatiskRevurdering shouldBe AutomatiskRevurderingAvEndring.Omgjøring(null)
        }
    }

    @Test
    fun `avbrudd når en annen deltakelse er innvilget etterpå gir omgjøring i stedet for stans`() {
        val sluttdato = deltakelse.periode.tilOgMed!!
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = sluttdato.plusDays(1), tom = sluttdato.plusMonths(1))
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = annenDeltakelse.lukketPeriode!!,
            innvilgetDeltakelse = annenDeltakelse,
        )
        val førsteVedtak = sak.rammevedtaksliste.verdi.first()

        sak.vurder(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(førsteVedtak.id)
    }

    @Test
    fun `forlengelse inn i eller forbi perioden til en annen deltakelse gir ubestemt revurdering`() {
        val sluttdato = deltakelse.periode.tilOgMed!!
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = sluttdato.plusDays(1), tom = sluttdato.plusMonths(1))
        val sak = sakMedInnvilgelse().medInnvilgelse(
            innvilgelsesperiode = annenDeltakelse.lukketPeriode!!,
            innvilgetDeltakelse = annenDeltakelse,
        )
        val nySluttdato = sluttdato.plusWeeks(2)

        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBeEksakt
            Endret(Forlengelse(nySluttdato), AutomatiskRevurderingAvEndring.Ubestemt)
        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato).copy(deltakelseProsent = 60F)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Ubestemt
        // Vedtaket kan ikke forlenges, siden dagen etter er innvilget for den andre deltakelsen.
        sak.vurder(deltakelse.medPeriode(tilOgMed = sluttdato.plusMonths(2))).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Ubestemt
    }

    @Test
    fun `forlengelse inn i stansen av en annen deltakelse gir forlengelse`() {
        val stansFraOgMed = iDag.minusMonths(1)
        val annenDeltakelse = ObjectMother.tiltaksdeltakelse(fom = iDag.minusWeeks(3), tom = iDag.minusWeeks(1))
        val sak = sakMedInnvilgelse()
            .medStans(stansFraOgMed = stansFraOgMed)
            .medInnvilgelse(innvilgelsesperiode = annenDeltakelse.lukketPeriode!!, innvilgetDeltakelse = annenDeltakelse)
        val vedtakForAnnenDeltakelse = sak.rammevedtaksliste.verdi.last()
        val nySluttdato = iDag.plusMonths(2)

        sak.finnEndringerForDeltakelse(annenDeltakelse.internDeltakelseId, annenDeltakelse.medPeriode(tilOgMed = nySluttdato).tilLibsDeltakelse(), clock)
            .shouldBeInstanceOf<Endret>() shouldBeEksakt
            Endret(Forlengelse(nySluttdato), AutomatiskRevurderingAvEndring.Forlengelse(vedtakForAnnenDeltakelse.id))
    }

    @Test
    fun `åpen manuell behandling som allerede kjenner nå-tilstanden gir ingen endringer`() {
        val nåtilstand = deltakelse.medPeriode(tilOgMed = deltakelse.periode.tilOgMed!!.plusMonths(1))
        val sak = sakMedInnvilgelse()
        val åpenRevurdering = ObjectMother.nyOpprettetRevurderingInnvilgelse(
            sakId = sak.id,
            saksnummer = sak.saksnummer,
            fnr = sak.fnr,
            clock = Clock.offset(clock, Duration.ofSeconds(30)),
            saksopplysningsperiode = nåtilstand.lukketPeriode!!,
            hentSaksopplysninger = { oppslagsperiode ->
                ObjectMother.saksopplysninger(tiltaksdeltakelse = listOf(nåtilstand), oppslagsperiode = oppslagsperiode, clock = clock)
            },
        )

        sak.finnEndringer(nåtilstand) shouldBe Forlengelse(nåtilstand.periode.tilOgMed!!)
        sak.leggTilRevurdering(åpenRevurdering).vurderMotGjeldendeVedtak(nåtilstand) shouldBe IngenEndring
        sak.leggTilRevurdering(åpenRevurdering).vurder(nåtilstand.copy(deltakelseProsent = 60F)) shouldBeEksakt
            Endret(
                endring = Forlengelse(nåtilstand.periode.tilOgMed!!, EndretDeltakelsesmengde(60F, 2F)),
                automatiskRevurdering = null,
            )
    }

    @Test
    fun `uten vedtak sammenlignes nå-tilstanden med den åpne manuelle behandlingen`() {
        val sak = sakMedÅpenSøknadsbehandling()
        val nySluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)

        sak.vurderMotGjeldendeVedtak(deltakelse) shouldBe IngenEndring
        sak.vurder(deltakelse.medPeriode(tilOgMed = nySluttdato)) shouldBeEksakt
            Endret(endring = Forlengelse(nySluttdato), automatiskRevurdering = null)
        sak.finnEndringer(deltakelse.medPeriode(fraOgMed = deltakelse.periode.fraOgMed!!.plusDays(1)).copy(antallDagerPerUke = 3F)) shouldBe
            AndreEndringer(
                endretDeltakelsesmengde = EndretDeltakelsesmengde(50F, 3F),
                endretStartdato = EndretStartdato(deltakelse.periode.fraOgMed!!.plusDays(1)),
            )
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt - uendret deltakelse gir ingen endringer`() {
        sakInnvilgetStansetOgInnvilgetPåNytt().vurderMotGjeldendeVedtak(deltakelse) shouldBe IngenEndring
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt - deltakelsesmengden sammenlignes med den nye innvilgelsen`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt()
        val nyInnvilgelse = sak.rammevedtaksliste.verdi.last()

        sak.vurder(deltakelse.copy(deltakelseProsent = 60F)) shouldBeEksakt Endret(
            endring = AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(60F, 2F)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(nyInnvilgelse.id),
        )
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt - senere startdato omgjør bare vedtakene startdatoen berører`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt()
        val (førsteInnvilgelse) = sak.rammevedtaksliste.verdi
        val startdatoIStansen = iDag.minusWeeks(3)
        val startdatoIDenNyeInnvilgelsen = iDag.minusWeeks(1)

        sak.vurder(deltakelse.medPeriode(fraOgMed = startdatoIStansen)) shouldBeEksakt Endret(
            endring = AndreEndringer(endretStartdato = EndretStartdato(startdatoIStansen)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(førsteInnvilgelse.id),
        )
        sak.vurder(deltakelse.medPeriode(fraOgMed = startdatoIDenNyeInnvilgelsen)) shouldBeEksakt Endret(
            endring = AndreEndringer(endretStartdato = EndretStartdato(startdatoIDenNyeInnvilgelsen)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(null),
        )
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt - endret sluttdato vurderes mot den nye innvilgelsen`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt()
        val nyInnvilgelse = sak.rammevedtaksliste.verdi.last()
        val forlengetSluttdato = deltakelse.periode.tilOgMed!!.plusMonths(1)
        val avkortetSluttdato = iDag.plusWeeks(1)

        sak.vurder(deltakelse.medPeriode(tilOgMed = forlengetSluttdato)) shouldBeEksakt
            Endret(Forlengelse(forlengetSluttdato), AutomatiskRevurderingAvEndring.Forlengelse(nyInnvilgelse.id))
        sak.vurder(deltakelse.medPeriode(tilOgMed = avkortetSluttdato)) shouldBeEksakt Endret(
            endring = Avkortet(avkortetSluttdato),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(nyInnvilgelse.id),
        )
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt - sluttdato avkortet inn i stansen gir stans fra den nye innvilgelsen`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt()
        val sluttdatoIStansen = iDag.minusWeeks(3)

        sak.vurder(deltakelse.medPeriode(tilOgMed = sluttdatoIStansen)) shouldBeEksakt
            Endret(Avkortet(sluttdatoIStansen), AutomatiskRevurderingAvEndring.StansEllerOpphør)
        sak.utledStans(deltakelse.medPeriode(tilOgMed = sluttdatoIStansen).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt))
            .getOrFail().stansFraOgMed shouldBe ValgtStansFraOgMed.StansFraOgMed(iDag.minusWeeks(2))
    }

    /**
     * Ny sluttdato er innvilget i den første innvilgelsen, før stansen.
     * Omgjøringen dekker da den første innvilgelsen, stansen og den nye innvilgelsen, og stansen forblir opphørt.
     */
    @Test
    fun `innvilget, stanset og innvilget på nytt - sluttdato avkortet inn i den første innvilgelsen omgjør alle vedtakene`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt()
        val (førsteInnvilgelse) = sak.rammevedtaksliste.verdi
        val sluttdatoIFørsteInnvilgelse = iDag.minusWeeks(6)

        sak.vurder(deltakelse.medPeriode(tilOgMed = sluttdatoIFørsteInnvilgelse)) shouldBeEksakt Endret(
            endring = Avkortet(sluttdatoIFørsteInnvilgelse),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(førsteInnvilgelse.id),
        )
        sak.rammevedtaksliste.finnOmgjøringsperiodeVedAvkortetSluttdato(deltakelse.internDeltakelseId, sluttdatoIFørsteInnvilgelse)
            .getOrFail().vedtaksperiode.let {
                it shouldBe deltakelse.periode
                sak.rammevedtaksliste.finnVedtakSomOmgjøres(it).rammevedtakIDer shouldContainExactlyInAnyOrder sak.rammevedtaksliste.verdi.map { vedtak -> vedtak.id }
            }
    }

    @Test
    fun `innvilget, stanset og innvilget på nytt med ny tilstand - hver del sammenlignes med sitt gjeldende vedtak`() {
        val nyTilstand = deltakelse.copy(deltakelseProsent = 60F, antallDagerPerUke = 3F)
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt(nyTilstand = nyTilstand)
        val (førsteInnvilgelse) = sak.rammevedtaksliste.verdi
        val nyInnvilgelse = sak.rammevedtaksliste.verdi.last()
        val senereStartdato = deltakelse.periode.fraOgMed!!.plusWeeks(1)

        sak.vurderMotGjeldendeVedtak(nyTilstand) shouldBe IngenEndring
        sak.vurder(deltakelse) shouldBeEksakt Endret(
            endring = AndreEndringer(endretDeltakelsesmengde = EndretDeltakelsesmengde(50F, 2F)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(nyInnvilgelse.id),
        )
        sak.vurder(nyTilstand.medPeriode(fraOgMed = senereStartdato)) shouldBeEksakt Endret(
            endring = AndreEndringer(endretStartdato = EndretStartdato(senereStartdato)),
            automatiskRevurdering = AutomatiskRevurderingAvEndring.Omgjøring(førsteInnvilgelse.id),
        )
    }

    @Test
    fun `stanset i dag og innvilget på nytt frem i tid - endringer vurderes mot den kommende innvilgelsen`() {
        val sak = sakInnvilgetStansetOgInnvilgetPåNytt(
            stansFraOgMed = iDag.minusWeeks(1),
            nyInnvilgelseFraOgMed = iDag.plusWeeks(1),
        )
        val nyInnvilgelse = sak.rammevedtaksliste.verdi.last()

        sak.vurderMotGjeldendeVedtak(deltakelse) shouldBe IngenEndring
        sak.vurder(deltakelse.copy(deltakelseProsent = 60F)).automatiskRevurdering shouldBe
            AutomatiskRevurderingAvEndring.Omgjøring(nyInnvilgelse.id)
        sak.vurder(deltakelse.copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt)) shouldBeEksakt
            Endret(AvbruttDeltakelse, AutomatiskRevurderingAvEndring.StansEllerOpphør)
        sak.vurder(deltakelse.medPeriode(tilOgMed = iDag)) shouldBeEksakt
            Endret(Avkortet(iDag), AutomatiskRevurderingAvEndring.StansEllerOpphør)
        sak.vurder(deltakelse.medPeriode(tilOgMed = iDag.minusWeeks(2))) shouldBeEksakt Endret(
            Avkortet(iDag.minusWeeks(2)),
            AutomatiskRevurderingAvEndring.OmgjøringAvAvkortetSluttdato(sak.rammevedtaksliste.verdi.first().id),
        )
        sak.utledStans(deltakelse.medPeriode(tilOgMed = iDag).copy(deltakelseStatus = TiltakDeltakerstatus.Avbrutt))
            .getOrFail().stansFraOgMed shouldBe ValgtStansFraOgMed.StansFraOgMed(iDag.plusWeeks(1))
    }

    private fun Sak.vurderMotGjeldendeVedtak(nåtilstand: TiltaksdeltakelseIntern): VurdertTiltaksdeltakerEndring =
        finnEndringerForDeltakelse(deltakelse.internDeltakelseId, nåtilstand.tilLibsDeltakelse(), clock)

    private fun Sak.vurder(nåtilstand: TiltaksdeltakelseIntern): Endret =
        vurderMotGjeldendeVedtak(nåtilstand).shouldBeInstanceOf<Endret>()

    private fun Sak.finnEndringer(nåtilstand: TiltaksdeltakelseIntern): TiltaksdeltakerEndring = vurder(nåtilstand).endring

    private fun Sak.utledStans(nåtilstand: TiltaksdeltakelseIntern): Either<NonEmptyList<ManueltBehandlesGrunn>, AutomatiskStans> =
        utledAutomatiskStans(deltakelse.internDeltakelseId, nåtilstand, iDag)

    /** En ubestemt revurdering opprettet for at deltakelsen ble ikke aktuell, med saksopplysningene fra før endringen. */
    private fun Sak.nyUbestemtRevurdering(grunnFor: TiltaksdeltakerId): Revurdering {
        val opprettet = nå(Clock.offset(clock, Duration.ofSeconds(30)))
        return Revurdering.opprettUbestemt(
            sakId = id,
            saksnummer = saksnummer,
            fnr = fnr,
            saksopplysninger = ObjectMother.saksopplysninger(
                tiltaksdeltakelse = listOf(deltakelse),
                oppslagsperiode = deltakelse.lukketPeriode!!,
                clock = clock,
            ),
            opprettet = opprettet,
            automatiskOpprettetGrunn = AutomatiskOpprettetRevurderingGrunn(IkkeAktuellDeltakelse, grunnFor, lagtTil = opprettet),
        )
    }

    private fun sakMedInnvilgelse(
        opprinnelig: TiltaksdeltakelseIntern = deltakelse,
        innvilgelsesperiode: Periode = opprinnelig.lukketPeriode!!,
    ): Sak {
        val sakId = SakId.random()
        val fnr = Fnr.random()
        val saksnummer = ObjectMother.nesteSaksnummer()
        val saksbehandler = ObjectMother.saksbehandler()
        val beslutter = ObjectMother.beslutter()
        val søknad = ObjectMother.nyInnvilgbarSøknad(
            sakId = sakId,
            fnr = fnr,
            saksnummer = saksnummer,
            periode = opprinnelig.lukketPeriode!!,
            søknadstiltak = ObjectMother.søknadstiltak(
                id = opprinnelig.eksternDeltakelseId,
                tiltaksdeltakerId = opprinnelig.internDeltakelseId,
                deltakelseFom = opprinnelig.periode.fraOgMed!!,
                deltakelseTom = opprinnelig.periode.tilOgMed!!,
            ),
            clock = clock,
        )
        val sak = ObjectMother.nySak(sakId = sakId, fnr = fnr, saksnummer = saksnummer, søknader = listOf(søknad), clock = clock)
        val iverksatt = ObjectMother.nyOpprettetSøknadsbehandling(
            sakId = sakId,
            fnr = fnr,
            saksnummer = saksnummer,
            saksbehandler = saksbehandler,
            søknad = søknad,
            hentSaksopplysninger = { _, _, _, _, _, _ ->
                ObjectMother.saksopplysninger(
                    tiltaksdeltakelse = listOf(opprinnelig),
                    oppslagsperiode = opprinnelig.lukketPeriode!!,
                    clock = clock,
                )
            },
            sak = sak,
            clock = clock,
        ).oppdater(
            ObjectMother.oppdaterSøknadsbehandlingInnvilgelseKommando(
                sakId = sakId,
                saksbehandler = saksbehandler,
                innvilgelsesperioder = listOf(
                    ObjectMother.innvilgelsesperiodeKommando(
                        innvilgelsesperiode = innvilgelsesperiode,
                        tiltaksdeltakelse = opprinnelig,
                    ),
                ),
                barnetillegg = Barnetillegg.utenBarnetillegg(),
            ),
            clock = clock,
            utbetaling = null,
            omgjørRammevedtak = OmgjørRammevedtak.empty,
        ).getOrFail()
            .tilBeslutning(saksbehandler = saksbehandler, clock = clock)
            .taBehandling(beslutter, clock).getOrFail().first
            .iverksett(
                utøvendeBeslutter = beslutter,
                godkjenning = ObjectMother.godkjentAttestering(beslutter, clock),
                correlationId = CorrelationId.generate(),
                clock = clock,
            ).getOrFail().first

        return sak.leggTilSøknadsbehandling(iverksatt as Søknadsbehandling)
            .opprettRammevedtak(iverksatt, clock)
            .getOrFail().first
    }

    private fun sakMedÅpenSøknadsbehandling(): Sak {
        val sakId = SakId.random()
        val fnr = Fnr.random()
        val saksnummer = ObjectMother.nesteSaksnummer()
        val søknad = ObjectMother.nyInnvilgbarSøknad(
            sakId = sakId,
            fnr = fnr,
            saksnummer = saksnummer,
            periode = deltakelse.lukketPeriode!!,
            søknadstiltak = ObjectMother.søknadstiltak(
                id = deltakelse.eksternDeltakelseId,
                tiltaksdeltakerId = deltakelse.internDeltakelseId,
                deltakelseFom = deltakelse.periode.fraOgMed!!,
                deltakelseTom = deltakelse.periode.tilOgMed!!,
            ),
            clock = clock,
        )
        val sak = ObjectMother.nySak(sakId = sakId, fnr = fnr, saksnummer = saksnummer, søknader = listOf(søknad), clock = clock)
        val behandling = ObjectMother.nyOpprettetSøknadsbehandling(
            sakId = sakId,
            fnr = fnr,
            saksnummer = saksnummer,
            saksbehandler = ObjectMother.saksbehandler(),
            søknad = søknad,
            hentSaksopplysninger = { _, _, _, _, _, _ ->
                ObjectMother.saksopplysninger(
                    tiltaksdeltakelse = listOf(deltakelse),
                    oppslagsperiode = deltakelse.lukketPeriode!!,
                    clock = clock,
                )
            },
            sak = sak,
            clock = clock,
        )
        return sak.leggTilSøknadsbehandling(behandling)
    }

    /**
     * Deltakelsen innvilges i hele perioden, stanses fra [stansFraOgMed] og innvilges på nytt fra [nyInnvilgelseFraOgMed] med [nyTilstand].
     * Gir tre gjeldende vedtak: den første innvilgelsen, stansen og den nye innvilgelsen.
     */
    private fun sakInnvilgetStansetOgInnvilgetPåNytt(
        stansFraOgMed: LocalDate = iDag.minusMonths(1),
        nyInnvilgelseFraOgMed: LocalDate = iDag.minusWeeks(2),
        nyTilstand: TiltaksdeltakelseIntern = deltakelse,
    ): Sak = sakMedInnvilgelse()
        .medStans(stansFraOgMed = stansFraOgMed)
        .medInnvilgelse(innvilgelsesperiode = nyInnvilgelseFraOgMed til deltakelse.periode.tilOgMed!!, innvilgetDeltakelse = nyTilstand)

    private fun Sak.medStans(stansFraOgMed: LocalDate): Sak {
        val stansClock = Clock.offset(clock, Duration.ofSeconds(10))
        val sisteDagSomGirRett = rammevedtaksliste.sisteDagSomGirRett!!
        val stansperiode = stansFraOgMed til sisteDagSomGirRett
        val stans = ObjectMother.nyVedtattRevurderingStans(
            clock = stansClock,
            sakId = id,
            saksnummer = saksnummer,
            fnr = fnr,
            vedtaksperiode = stansperiode,
            saksopplysninger = ObjectMother.saksopplysninger(
                tiltaksdeltakelse = listOf(deltakelse),
                oppslagsperiode = deltakelse.lukketPeriode!!,
                clock = stansClock,
            ),
            stansFraOgMed = stansFraOgMed,
            førsteDagSomGirRett = rammevedtaksliste.førsteDagSomGirRett!!,
            sisteDagSomGirRett = sisteDagSomGirRett,
            omgjørRammevedtak = rammevedtaksliste.finnVedtakSomOmgjøres(stansperiode),
        )
        return leggTilRevurdering(stans).opprettRammevedtak(stans, stansClock).getOrFail().first
    }

    /** Innvilger deltakelsen på nytt i en revurdering, med tilstanden [innvilgetDeltakelse] og omgjøring av vedtakene i [innvilgelsesperiode]. */
    private fun Sak.medInnvilgelse(innvilgelsesperiode: Periode, innvilgetDeltakelse: TiltaksdeltakelseIntern): Sak {
        val innvilgelseClock = Clock.offset(clock, Duration.ofSeconds(20))
        val behandlingId = RammebehandlingId.random()
        val saksbehandler = ObjectMother.saksbehandler()
        val beslutter = ObjectMother.beslutter()
        val iverksatt = ObjectMother.nyOpprettetRevurderingInnvilgelse(
            clock = innvilgelseClock,
            id = behandlingId,
            sakId = id,
            saksnummer = saksnummer,
            fnr = fnr,
            saksbehandler = saksbehandler,
            saksopplysningsperiode = innvilgetDeltakelse.lukketPeriode!!,
            hentSaksopplysninger = { oppslagsperiode ->
                ObjectMother.saksopplysninger(
                    tiltaksdeltakelse = listOf(innvilgetDeltakelse),
                    oppslagsperiode = oppslagsperiode,
                    clock = innvilgelseClock,
                )
            },
        ).oppdaterInnvilgelse(
            kommando = ObjectMother.oppdaterRevurderingInnvilgelseKommando(
                sakId = id,
                behandlingId = behandlingId,
                saksbehandler = saksbehandler,
                innvilgelsesperioder = listOf(
                    ObjectMother.innvilgelsesperiodeKommando(
                        innvilgelsesperiode = innvilgelsesperiode,
                        tiltaksdeltakelse = innvilgetDeltakelse,
                    ),
                ),
                barnetillegg = Barnetillegg.utenBarnetillegg(),
            ),
            utbetaling = null,
            omgjørRammevedtak = rammevedtaksliste.finnVedtakSomOmgjøres(innvilgelsesperiode),
            clock = innvilgelseClock,
        ).getOrFail()
            .tilBeslutning(saksbehandler = saksbehandler, clock = innvilgelseClock)
            .taBehandling(beslutter, innvilgelseClock).getOrFail().first
            .iverksett(
                utøvendeBeslutter = beslutter,
                godkjenning = ObjectMother.godkjentAttestering(beslutter, innvilgelseClock),
                correlationId = CorrelationId.generate(),
                clock = innvilgelseClock,
            ).getOrFail().first as Revurdering

        return leggTilRevurdering(iverksatt).opprettRammevedtak(iverksatt, innvilgelseClock).getOrFail().first
    }

    /**
     * Kotest sin shouldBe kan gi falsk grønt når et nestet felt er et data object i det ene og en data class i det andre.
     * Sammenligner derfor med equals.
     */
    private infix fun Endret.shouldBeEksakt(forventet: Endret) {
        (this == forventet) shouldBe true
    }
}
