function csrfToken(): string {
  const cookie = document.cookie.split(';')
    .map(value => value.trim())
    .find(value => value.startsWith('XSRF-TOKEN='));
  const token = cookie ? decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) : '';
  if (!token) {
    throw new Error('Your security token is missing. Reload the page and try again.');
  }
  return token;
}

/** Use this instead of fetch for application API requests. */
export async function apiFetch(path: string, options: RequestInit = {}): Promise<Response> {
  const url = new URL(path, window.location.origin);
  const apiPath = /^\/(?:api\/|auth\/|public\/|users\/|games(?:\/|$))/.test(url.pathname);
  if (url.origin !== window.location.origin || !apiPath) {
    throw new Error('API requests must target this application’s API endpoints.');
  }

  options.signal?.throwIfAborted();
  const method = (options.method ?? 'GET').toUpperCase();
  const headers = new Headers(options.headers);
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    // Read the current cookie each time; Spring rotates it on login and logout.
    headers.set('X-XSRF-TOKEN', csrfToken());
  }

  return fetch(url, {
    ...options,
    method,
    headers,
    credentials: 'same-origin',
    mode: 'same-origin',
  });
}
