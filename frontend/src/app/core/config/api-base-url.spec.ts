import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, describe, expect, it } from 'vitest';
import { getApiBaseUrl, resolveApiUrl } from './api-base-url';
import { apiBaseUrlInterceptor } from '../interceptors/api-base-url.interceptor';
import { ApiUrlPipe } from '../../shared/pipes/api-url.pipe';

const globalConfig = globalThis as { __SAKAN_API_BASE_URL__?: string };

describe('api-base-url helpers', () => {
  afterEach(() => {
    globalConfig.__SAKAN_API_BASE_URL__ = '';
    TestBed.resetTestingModule();
  });

  it('returns empty string and keeps relative URLs when unset', () => {
    globalConfig.__SAKAN_API_BASE_URL__ = '';
    expect(getApiBaseUrl()).toBe('');
    expect(resolveApiUrl('/api/properties')).toBe('/api/properties');
    expect(resolveApiUrl('/oauth2/authorization/google')).toBe('/oauth2/authorization/google');
  });

  it('strips trailing slashes and prefixes backend-relative paths', () => {
    globalConfig.__SAKAN_API_BASE_URL__ = ' https://sakan-api.onrender.com/// ';
    expect(getApiBaseUrl()).toBe('https://sakan-api.onrender.com');
    expect(resolveApiUrl('/api/property-images/abc-thumb.jpg')).toBe(
      'https://sakan-api.onrender.com/api/property-images/abc-thumb.jpg',
    );
    expect(resolveApiUrl('/oauth2/authorization/google')).toBe(
      'https://sakan-api.onrender.com/oauth2/authorization/google',
    );
    expect(resolveApiUrl('/login/oauth2/code/google')).toBe(
      'https://sakan-api.onrender.com/login/oauth2/code/google',
    );
  });

  it('leaves non-backend paths untouched and handles empty inputs', () => {
    globalConfig.__SAKAN_API_BASE_URL__ = 'https://sakan-api.onrender.com';
    expect(resolveApiUrl(null)).toBe('');
    expect(resolveApiUrl(undefined)).toBe('');
    expect(resolveApiUrl('')).toBe('');
    expect(resolveApiUrl('/i18n/en.json')).toBe('/i18n/en.json');
    expect(resolveApiUrl('blob:https://example.com/123')).toBe('blob:https://example.com/123');
    expect(resolveApiUrl('https://cdn.example.com/img.jpg')).toBe('https://cdn.example.com/img.jpg');
  });

  it('resolves image URLs through ApiUrlPipe', () => {
    globalConfig.__SAKAN_API_BASE_URL__ = 'https://sakan-api.onrender.com';
    const pipe = new ApiUrlPipe();
    expect(pipe.transform('/api/property-images/1-full.jpg')).toBe(
      'https://sakan-api.onrender.com/api/property-images/1-full.jpg',
    );
    expect(pipe.transform(null)).toBe('');
  });

  it('rewrites /api/* requests in apiBaseUrlInterceptor without touching static assets', () => {
    globalConfig.__SAKAN_API_BASE_URL__ = 'https://sakan-api.onrender.com';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([apiBaseUrlInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    const http = TestBed.inject(HttpClient);
    const httpMock = TestBed.inject(HttpTestingController);

    http.get('/api/properties').subscribe();
    http.get('/i18n/en.json').subscribe();

    httpMock.expectOne('https://sakan-api.onrender.com/api/properties').flush({});
    httpMock.expectOne('/i18n/en.json').flush({});
    httpMock.verify();
  });
});
