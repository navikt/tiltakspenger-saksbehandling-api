-- Automatiske forlengelser settes ikke lenger på vent når de starter frem i tid, men behandles med en gang.
-- Bare forlengelsene satte venter_til på revurderinger under automatisk behandling.
-- Migreringen fjerner tidspunktet de venter til, slik at det heller ikke vises på benken.
-- Jobben for automatiske revurderinger gjenopptar dem deretter fra vent og behandler dem.
-- Da lagres gjenopptakelsen som ventestatushendelse og saksstatistikk, og saksopplysningene hentes på nytt.
UPDATE behandling
SET venter_til = NULL
WHERE behandlingstype = 'REVURDERING'
  AND status = 'UNDER_AUTOMATISK_BEHANDLING'
  AND venter_til IS NOT NULL;
