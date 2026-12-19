import { HttpInterceptorFn } from '@angular/common/http';
import { getApiBaseUrl, resolveApiUrl } from '../config/api-base-url';

/**
 * Rewrites relative /api/* requests to the configured backend origin in split-host deployments (e.g. Vercel -> Render).
 * Register LAST so authInterceptor and acceptLanguageInterceptor continue matching relative /api/* paths.
 */
export const apiBaseUrlInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.url.startsWith('/api/') && getApiBaseUrl()) {
    return next(req.clone({ url: resolveApiUrl(req.url) }));
  }
  return next(req);
};
