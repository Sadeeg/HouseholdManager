import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { OAuthService } from 'angular-oauth2-oidc';

import { authInterceptor } from './auth.interceptor';

/**
 * Der Auth-Interceptor erneuert einen abgelaufenen Access-Token, bevor er
 * die Anfrage abschickt — sonst ginge sie ohne Authorization-Kopfzeile raus
 * und das Backend antwortete 401 (Issue #43).
 */
describe('authInterceptor', () => {
  let httpMock: HttpTestingController;
  let oauth: {
    hasValidAccessToken: () => boolean;
    getAccessToken: () => string | null;
    getRefreshToken: () => string | null;
    refreshToken: () => Promise<unknown>;
  };
  let refreshed: number;

  beforeEach(() => {
    refreshed = 0;
    oauth = {
      hasValidAccessToken: () => true,
      getAccessToken: () => 'gueltig',
      getRefreshToken: () => null,
      refreshToken: () => {
        refreshed += 1;
        return Promise.resolve({ access_token: 'neu' });
      },
    };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: OAuthService, useValue: oauth },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  function send(): void {
    TestBed.inject(HttpClient).get('/api/households').subscribe({ error: () => undefined });
  }

  it('attaches the token when it is valid', () => {
    send();

    const request = httpMock.expectOne('/api/households');
    expect(request.request.headers.get('Authorization')).toBe('Bearer gueltig');
    expect(refreshed).toBe(0);
    request.flush([]);
  });

  it('refreshes an expired token before sending and uses the new one', async () => {
    oauth.hasValidAccessToken = () => false;
    oauth.getAccessToken = () => 'neu';
    oauth.getRefreshToken = () => 'refresh-token';

    send();
    await Promise.resolve();

    expect(refreshed).toBe(1);
    const request = httpMock.expectOne('/api/households');
    expect(request.request.headers.get('Authorization')).toBe('Bearer neu');
    request.flush([]);
  });

  it('sends the request without a token when nobody is logged in', () => {
    oauth.hasValidAccessToken = () => false;
    oauth.getAccessToken = () => null;
    oauth.getRefreshToken = () => null;

    send();

    const request = httpMock.expectOne('/api/households');
    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(refreshed).toBe(0);
    request.flush([]);
  });

  it('refreshes once and repeats the request when the backend answers 401', async () => {
    oauth.hasValidAccessToken = () => false;
    oauth.getAccessToken = () => 'neu';
    oauth.getRefreshToken = () => 'refresh-token';

    send();
    await Promise.resolve();

    const first = httpMock.expectOne('/api/households');
    first.flush('kein Zugriff', { status: 401, statusText: 'Unauthorized' });
    await Promise.resolve();

    expect(refreshed).toBe(2);
    const second = httpMock.expectOne('/api/households');
    expect(second.request.headers.get('Authorization')).toBe('Bearer neu');
    second.flush([]);
  });

  it('does not touch requests to other hosts', () => {
    TestBed.inject(HttpClient).get('https://example.org/rezepte').subscribe({ error: () => undefined });

    const request = httpMock.expectOne('https://example.org/rezepte');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
  });
});
