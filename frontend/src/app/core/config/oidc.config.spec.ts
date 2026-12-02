import { OIDC_CONFIG } from './oidc.config';

/**
 * Der Token-Endpunkt läuft über den **eigenen Origin** (`/oidc/token`):
 * der Identity Provider antwortet auf den Token-Aufruf nicht mit
 * CORS-Kopfzeilen, der Browser blockiert die Erneuerung des Access-Tokens
 * sonst ("blocked by CORS policy") und die Sitzung endet nach 15 Minuten
 * mit 401. nginx reicht den Aufruf an den Provider weiter.
 *
 * <p>Die Verdrahtung mit der OIDC-Bibliothek prüft `app.config.spec.ts` —
 * `core/` darf die Root-Ebene nicht importieren.
 */
describe('OIDC_CONFIG', () => {
  it('nutzt den eigenen Origin für den Token-Endpunkt', () => {
    expect(OIDC_CONFIG.tokenEndpoint).toBe(`${window.location.origin}/oidc/token`);
    expect(OIDC_CONFIG.tokenEndpoint.startsWith(OIDC_CONFIG.issuer)).toBe(false);
  });
});
