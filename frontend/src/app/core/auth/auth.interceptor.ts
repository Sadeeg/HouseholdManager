import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { OAuthService } from 'angular-oauth2-oidc';
import { Observable, from, of, throwError } from 'rxjs';
import { catchError, map, mergeMap } from 'rxjs/operators';

/**
 * Hängt das Bearer-Token an API-Requests (Nextcloud/OIDC).
 *
 * <p>Nur für eigene API-Pfade — der Token geht nicht an fremde Hosts.
 *
 * <p>Der Access-Token ist **kurzlebig** (15 Minuten). Ohne Erneuerung ging
 * die Anfrage nach Ablauf **ohne** Authorization-Kopfzeile an das Backend, und
 * das antwortete 401: die Oberfläche meldete einen Fehler, obwohl die Daten
 * vorhanden waren. Deshalb wird ein abgelaufener Token vor der Anfrage über
 * den Refresh-Token erneuert — und ein 401 einmal mit einem neuen Token
 * wiederholt.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const oauthService = inject(OAuthService);
  const isApiRequest = request.url.startsWith('/api');

  if (!isApiRequest) {
    return next(request);
  }

  return ensureToken(oauthService).pipe(
    mergeMap(() => next(authorized(request, oauthService))),
    catchError((error: unknown) => {
      // Das Backend lehnt den Token ab (z. B. weil er zwischenzeitlich
      // verfällt): einmal erneuern und die Anfrage wiederholen.
      if (error instanceof HttpErrorResponse && error.status === 401) {
        return from(oauthService.refreshToken()).pipe(
          mergeMap(() => next(authorized(request, oauthService))),
        );
      }
      return throwError(() => error);
    }),
  );
};

/**
 * Der Access-Token ist gültig — oder er wird erneuert.
 *
 * <p>Ohne Token (noch nicht angemeldet) und ohne Refresh-Token geht die
 * Anfrage unverändert raus: das Backend antwortet 401, die Oberfläche zeigt
 * die Anmeldung.
 */
function ensureToken(oauthService: OAuthService): Observable<void> {
  if (oauthService.hasValidAccessToken()) {
    return of(undefined);
  }
  if (!oauthService.getRefreshToken()) {
    return of(undefined);
  }
  return from(oauthService.refreshToken()).pipe(map(() => undefined));
}

/** Die Anfrage mit dem Bearer-Token — ohne Token bleibt sie unverändert. */
function authorized(
  request: Parameters<HttpInterceptorFn>[0],
  oauthService: OAuthService,
): Parameters<HttpInterceptorFn>[0] {
  const token = oauthService.getAccessToken();
  if (!token) {
    return request;
  }
  return request.clone({
    setHeaders: { Authorization: `Bearer ${token}` },
  });
}
