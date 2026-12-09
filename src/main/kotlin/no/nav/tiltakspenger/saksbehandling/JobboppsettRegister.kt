package no.nav.tiltakspenger.saksbehandling

import no.nav.tiltakspenger.libs.jobber.TaskGruppe
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Task
import no.nav.tiltakspenger.saksbehandling.arenavedtak.infra.jobb.taskGruppe
import no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.datadeling.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.journalnotat.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.klage.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.person.identhendelser.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.person.personhendelser.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.statistikk.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.søknad.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.jobb.tasks
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.taskGruppe
import no.nav.tiltakspenger.saksbehandling.utbetaling.infra.jobb.tasks

/**
 * Samler jobbene.
 * Hver jobb definerer selv sine tasks med navn og intervall.
 * Jobbene står i krøllparenteser, så de og contextene deres bygges først når en task kjører, ikke ved oppstart.
 */
class JobboppsettRegister(
    private val applicationContext: ApplicationContext,
) {
    fun jobber(isNais: Boolean): List<Task> {
        val alltid = listOf(
            { applicationContext.søknadContext.delautomatiskSøknadsbehandlingJobb }.tasks(),
            { applicationContext.utbetalingContext.journalførMeldekortvedtakJobb }.tasks(),
            { applicationContext.utbetalingContext.distribuerMeldekortvedtaksbrevJobb }.tasks(),
            { applicationContext.utbetalingContext.sendUtbetalingerJobb }.tasks(),
            { applicationContext.utbetalingContext.oppdaterUtbetalingsstatusJobb }.tasks(),
            { applicationContext.utbetalingContext.behandleUtbetalingskvitteringerJobb }.tasks(),
            { applicationContext.utbetalingContext.opphevUtbetalingssperrerJobb }.tasks(),
            { applicationContext.behandlingContext.journalførRammevedtaksbrevJobb }.tasks(),
            { applicationContext.behandlingContext.distribuerRammevedtaksbrevJobb }.tasks(),
            { applicationContext.journalnotatContext.journalførJournalnotatJobb }.tasks(),
            { applicationContext.klagebehandlingContext.journalførKlagebrevJobb }.tasks(),
            { applicationContext.klagebehandlingContext.distribuerKlagebrevJobb }.tasks(),
            { applicationContext.klagebehandlingContext.oversendKlageTilKlageinstansJobb }.tasks(),
            { applicationContext.klagebehandlingContext.knyttKlageinstansHendelseTilKlagebehandlingJobb }.tasks(),
            { applicationContext.meldekortContext.sendTilMeldekortApiJobb }.tasks(),
            { applicationContext.meldekortContext.automatiskMeldekortbehandlingJobb }.tasks(),
            { applicationContext.behandlingContext.oppdatertTiltaksdeltakelseJobb }.tasks(),
            { applicationContext.behandlingContext.delautomatiskRevurderingJobb }.tasks(),
            { applicationContext.statistikkContext.synkroniserTiltakstypekodeverkJobb }.tasks(),
        )
        val bareINais = listOf(
            { applicationContext.datadelingContext.sendTilDatadelingJobb }.tasks(),
            { applicationContext.søknadContext.sendSøknadsutfallTilSøknadApiJobb }.tasks(),
            { applicationContext.personhendelseContext.personhendelseJobb }.tasks(),
            { applicationContext.identhendelseContext.identhendelseJobb }.tasks(),
            { applicationContext.tilbakekrevingContext.behandleTilbakekrevingHendelserJobb }.tasks(),
        )
        return (alltid + if (isNais) bareINais else emptyList()).flatten()
    }

    fun taskGrupper(isNais: Boolean): List<TaskGruppe> {
        val alltid = listOf(
            { applicationContext.utbetalingContext.oppdaterUtbetalingsoversiktJobb }.taskGruppe(),
        )
        val bareINais = listOf(
            { applicationContext.hentArenaStatistikkJobb }.taskGruppe(),
        )
        return alltid + if (isNais) bareINais else emptyList()
    }
}
