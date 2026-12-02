import { AuthConfig } from 'angular-oauth2-oidc';

import { OIDC_CONFIG } from './oidc.config';
import { appConfig } from '../../app.config';

/**
 * Der Token-Endpunkt läuft über den **eigenen Origin** (`/oidc/token`):
 * der Identity Provider antwortet auf den Token-Aufruf nicht mit
 * CORS-Kopfzeilen, der Browser blockiert die Erneuerung des Access-Tokens
 * sonst ("blocked by CORS policy") und die Sitzung endet nach 15 Minuten
 * mit 401. nginx reicht den Aufruf an den Provider weiter.
 */
describe('OIDC_CONFIG', () => {
  it('nutzt den eigenen Origin für den Token-Endpunkt', () => {
    expect(OIDC_CONFIG.tokenEndpoint).toBe(`${window.location.origin}/oidc/token`);
    expect(OIDC_CONFIG.tokenEndpoint.startsWith(OIDC_CONFIG.issuer)).toBe(false);
  });

  it('reicht den eigenen Token-Endpunkt an die OIDC-Bibliothek', () => {
    const authConfig = appConfig.providers
      .flatMap((provider) => (Array.isArray(provider) ? provider : [provider]))
      .find(
        (provider) =>
          typeof provider === 'object' &&
          provider !== null &&
          'useValue' in provider &&
          (provider as { useValue: unknown }).useValue !== undefined &&
          (provider as { provide: unknown }).provide === AuthConfig,
      ) as { useValue: { tokenEndpoint?: string } } | undefined;

    expect(authConfig?.useValue.tokenEndpoint).toBe(OIDC_CONFIG.tokenEndpoint);
  });
});
