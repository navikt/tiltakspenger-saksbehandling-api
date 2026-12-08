package no.nav.tiltakspenger.saksbehandling.routes

import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.angre.AngreRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.avbryt.AvbrytRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.behandlePåNytt.BehandleSøknadPåNyttBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.brev.ForhåndsvisRammevedtaksbrevTestbuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.gjenoppta.GjenopptaRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.gjenåpne.GjenåpneSøknadsbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.hentTilbake.HentTilbakeRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett.IverksettRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett.IverksettRevurderingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.iverksett.IverksettSøknadsbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.konverter.KonverterRevurderingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.leggTilbake.LeggTilbakeRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.oppdater.OppdaterRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.oppdaterForBeslutter.OppdaterRammebehandlingForBeslutterBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.oppdaterSaksopplysninger.OppdaterRammebehandlingSaksopplysningerBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.settPåVent.SettRammebehandlingPåVentBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.start.StartRevurderingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.start.StartSøknadsbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.taOgOverta.OvertaRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.taOgOverta.TaRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.tilbeslutter.SendRevurderingTilBeslutningBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.tilbeslutter.SendSøknadsbehandlingTilBeslutningBuilder
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.underkjenn.UnderkjennRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.avbryt.AvbrytKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.avbryt.AvbrytKlagebehandlingMedMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.ferdigstill.FerdigstillKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.forhåndsvis.ForhåndsvisBrevKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.forvaltningsmelding.ForvaltningsmeldingKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.gjenoppta.GjenopptaKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.gjenoppta.GjenopptaKlagebehandlingMedMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.gjenoppta.GjenopptaKlagebehandlingMedRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.innstillingsbrev.VisInnstillingsbrevKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.iverksett.IverksettKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.iverksett.IverksettKlagebehandlingMedMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.leggTilbake.LeggKlagebehandlingMedMeldekortbehandlingTilbakeBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.leggTilbake.LeggKlagebehandlingMedRammebehandlingTilbakeBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.leggTilbake.LeggKlagebehandlingTilbakeBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.mottattFraKa.MottattFraKaKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.oppdater.OppdaterKlagebehandlingBrevtekstBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.oppdater.OppdaterKlagebehandlingFormkravBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.opprettBehandling.OpprettBehandlingForKlageBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.oppretthold.OpprettholdKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.overta.OvertaKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.overta.OvertaKlagebehandlingMedMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.overta.OvertaKlagebehandlingMedRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.settPåVent.SettKlagebehandlingMedMeldekortbehandlingPåVentBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.settPåVent.SettKlagebehandlingMedRammebehandlingPåVentBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.settPåVent.SettKlagebehandlingPåVentBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.start.OpprettKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.ta.TaKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.ta.TaKlagebehandlingMedMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.ta.TaKlagebehandlingMedRammebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.klage.infra.route.vurder.VurderKlagebehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.akkumulator.SettMeldekortAkkumulatorBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.angre.AngreMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.avbryt.AvbrytMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.brev.ForhåndsvisVedtaksbrevForMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.gjenoppta.GjenopptaMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.iverksett.IverksettMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.leggTilbake.LeggTilbakeMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.motta.MottaMeldekortBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.oppdater.OppdaterMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.oppdaterForBeslutter.OppdaterMeldekortbehandlingForBeslutterBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.opprett.OpprettMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.overta.OvertaMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.sendTilBeslutning.SendMeldekortbehandlingTilBeslutningBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.settPåVent.SettMeldekortbehandlingPåVentBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.ta.TaMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.route.underkjenn.UnderkjennMeldekortbehandlingBuilder
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.HentOppdragstilstandRouteBuilder
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.HentSakRouteBuilder
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.MigrerTilOppdragsversjon3RouteBuilder
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.OpprettSakRouteBuilder
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.ToggleKanSendeHelgForMeldekortSakRouteBuilder
import no.nav.tiltakspenger.saksbehandling.søknad.infra.route.MottaSøknadRouteBuilder
import no.nav.tiltakspenger.saksbehandling.søknad.infra.route.StartBehandlingAvManueltRegistrertSøknadRouteBuilder
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.route.TilbakekrevingBehandlingBuilder

object RouteBehandlingBuilder :
    OpprettSakRouteBuilder,
    HentSakRouteBuilder,
    HentOppdragstilstandRouteBuilder,
    ToggleKanSendeHelgForMeldekortSakRouteBuilder,
    MigrerTilOppdragsversjon3RouteBuilder,
    MottaSøknadRouteBuilder,
    StartBehandlingAvManueltRegistrertSøknadRouteBuilder,
    StartSøknadsbehandlingBuilder,
    OpprettKlagebehandlingBuilder,
    OvertaKlagebehandlingBuilder,
    OvertaKlagebehandlingMedRammebehandlingBuilder,
    OvertaKlagebehandlingMedMeldekortbehandlingBuilder,
    SettKlagebehandlingPåVentBuilder,
    SettKlagebehandlingMedRammebehandlingPåVentBuilder,
    SettKlagebehandlingMedMeldekortbehandlingPåVentBuilder,
    LeggKlagebehandlingTilbakeBuilder,
    LeggKlagebehandlingMedRammebehandlingTilbakeBuilder,
    LeggKlagebehandlingMedMeldekortbehandlingTilbakeBuilder,
    TaKlagebehandlingBuilder,
    TaKlagebehandlingMedRammebehandlingBuilder,
    TaKlagebehandlingMedMeldekortbehandlingBuilder,
    GjenopptaKlagebehandlingBuilder,
    GjenopptaKlagebehandlingMedMeldekortbehandlingBuilder,
    GjenopptaKlagebehandlingMedRammebehandlingBuilder,
    OppdaterKlagebehandlingFormkravBuilder,
    VurderKlagebehandlingBuilder,
    OpprettBehandlingForKlageBuilder,
    OppdaterKlagebehandlingBrevtekstBuilder,
    AvbrytKlagebehandlingBuilder,
    AvbrytKlagebehandlingMedMeldekortbehandlingBuilder,
    IverksettKlagebehandlingBuilder,
    IverksettKlagebehandlingMedMeldekortbehandlingBuilder,
    OpprettholdKlagebehandlingBuilder,
    ForhåndsvisBrevKlagebehandlingBuilder,
    ForvaltningsmeldingKlagebehandlingBuilder,
    TaRammebehandlingBuilder,
    AngreRammebehandlingBuilder,
    HentTilbakeRammebehandlingBuilder,
    KonverterRevurderingBuilder,
    SendSøknadsbehandlingTilBeslutningBuilder,
    SendRevurderingTilBeslutningBuilder,
    UnderkjennRammebehandlingBuilder,
    OppdaterRammebehandlingForBeslutterBuilder,
    OppdaterMeldekortbehandlingForBeslutterBuilder,
    IverksettRammebehandlingBuilder,
    IverksettSøknadsbehandlingBuilder,
    IverksettRevurderingBuilder,
    StartRevurderingBuilder,
    OppdaterRammebehandlingSaksopplysningerBuilder,
    OvertaRammebehandlingBuilder,
    TaMeldekortbehandlingBuilder,
    BehandleSøknadPåNyttBuilder,
    ForhåndsvisRammevedtaksbrevTestbuilder,
    OppdaterRammebehandlingBuilder,
    LeggTilbakeRammebehandlingBuilder,
    AvbrytRammebehandlingBuilder,
    SettRammebehandlingPåVentBuilder,
    GjenopptaRammebehandlingBuilder,
    GjenåpneSøknadsbehandlingBuilder,
    OpprettMeldekortbehandlingBuilder,
    AvbrytMeldekortbehandlingBuilder,
    AngreMeldekortbehandlingBuilder,
    LeggTilbakeMeldekortbehandlingBuilder,
    SendMeldekortbehandlingTilBeslutningBuilder,
    OppdaterMeldekortbehandlingBuilder,
    OvertaMeldekortbehandlingBuilder,
    IverksettMeldekortbehandlingBuilder,
    UnderkjennMeldekortbehandlingBuilder,
    SettMeldekortbehandlingPåVentBuilder,
    SettMeldekortAkkumulatorBuilder,
    GjenopptaMeldekortbehandlingBuilder,
    ForhåndsvisVedtaksbrevForMeldekortbehandlingBuilder,
    FerdigstillKlagebehandlingBuilder,
    VisInnstillingsbrevKlagebehandlingBuilder,
    TilbakekrevingBehandlingBuilder,
    MottattFraKaKlagebehandlingBuilder,
    MottaMeldekortBuilder
