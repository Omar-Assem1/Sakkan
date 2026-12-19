/** Reads the optional backend origin injected by public/api-config.js (empty string for same-origin proxy). */
export function getApiBaseUrl(): string {
  const configured = (globalThis as { __SAKAN_API_BASE_URL__?: string }).__SAKAN_API_BASE_URL__;
  if (typeof configured !== 'string') {
    return '';
  }
  return configured.trim().replace(/\/+$/, '');
}

/** Prefixes backend-relative paths (/api/*, /oauth2/*, /login/oauth2/*) with API_BASE_URL when configured. */
export function resolveApiUrl(path: string | null | undefined): string {
  if (!path) {
    return '';
  }
  const baseUrl = getApiBaseUrl();
  if (
    baseUrl &&
    (path.startsWith('/api/') || path.startsWith('/oauth2/') || path.startsWith('/login/oauth2/'))
  ) {
    return `${baseUrl}${path}`;
  }
  return path;
}
