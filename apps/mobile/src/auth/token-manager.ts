/**
 * Gestion des jetons sur mobile (ADR 0003 et 0004). Logique pure : le stockage, l'appel à
 * `/auth/refresh`, l'horloge et `fetch` sont injectés, ce qui la rend testable sans téléphone.
 *
 * Garanties :
 * - un seul rafraîchissement à la fois : toutes les requêtes qui reçoivent un 401 (ou qui partent
 *   pendant un rafraîchissement) attendent le même résultat ;
 * - la nouvelle paire est enregistrée dans le stockage sécurisé AVANT que quiconque reprenne
 *   (requête rejouée ou nouvelle requête) ;
 * - refresh refusé par le serveur (famille révoquée, jeton expiré) → jetons effacés et
 *   `onSessionExpired` ; échec réseau → on garde les jetons (la période de grâce de l'ADR 0004
 *   couvre le rejeu suivant) et la requête échoue comme une erreur réseau.
 */

export type TokenPair = {
  accessToken: string;
  refreshToken: string;
  /** ISO 8601 ; sert à rafraîchir avant l'envoi plutôt qu'après un 401 (réseau lent). */
  accessTokenExpiresAt?: string | undefined;
};

export interface TokenStore {
  load(): Promise<TokenPair | null>;
  save(tokens: TokenPair): Promise<void>;
  clear(): Promise<void>;
}

export type RefreshResult =
  { ok: true; tokens: TokenPair } | { ok: false; kind: 'rejected' | 'network' };

export type RefreshOutcome = 'ok' | 'rejected' | 'network';

type Deps = {
  store: TokenStore;
  /** Appel brut à `/auth/refresh` (avec le `deviceId`), sans passer par `authFetch`. */
  refresh: (refreshToken: string) => Promise<RefreshResult>;
  onSessionExpired: () => void;
  fetch?: (request: Request) => Promise<Response>;
  now?: () => number;
  /** Délai par requête (réseau 2G) ; au-delà, la requête échoue comme une erreur réseau. */
  timeoutMs?: number;
  /** Marge avant expiration à partir de laquelle on rafraîchit d'abord. */
  expiryMarginMs?: number;
};

/** Erreur réseau (pas de réponse, délai dépassé) : même type que l'erreur de `fetch`. */
export class NetworkError extends TypeError {
  constructor(message = 'Network request failed') {
    super(message);
    this.name = 'NetworkError';
  }
}

/** Endpoints publics : jamais de jeton, et un 401 (ex. INVALID_CREDENTIALS) n'est pas une session expirée. */
function isPublicPath(url: string): boolean {
  const path = url.replace(/^[a-z]+:\/\/[^/]+/i, '');
  return path.startsWith('/api/v1/auth/') && !path.startsWith('/api/v1/auth/logout');
}

export function createTokenManager(deps: Deps) {
  const {
    store,
    refresh,
    onSessionExpired,
    fetch: baseFetch = (request: Request) => fetch(request),
    now = Date.now,
    timeoutMs = 20_000,
    expiryMarginMs = 10_000,
  } = deps;

  let cache: TokenPair | null | undefined; // undefined : pas encore lu
  let inFlight: Promise<RefreshOutcome> | null = null;

  async function getTokens(): Promise<TokenPair | null> {
    if (cache === undefined) cache = await store.load();
    return cache;
  }

  async function setTokens(tokens: TokenPair): Promise<void> {
    await store.save(tokens);
    cache = tokens;
  }

  async function clear(): Promise<void> {
    cache = null;
    await store.clear();
  }

  function isExpired(tokens: TokenPair): boolean {
    if (!tokens.accessTokenExpiresAt) return false;
    const expiresAt = Date.parse(tokens.accessTokenExpiresAt);
    return Number.isFinite(expiresAt) && expiresAt - expiryMarginMs <= now();
  }

  async function doRefresh(): Promise<RefreshOutcome> {
    const current = await getTokens();
    if (!current) return 'rejected';
    let result: RefreshResult;
    try {
      result = await refresh(current.refreshToken);
    } catch {
      result = { ok: false, kind: 'network' };
    }
    if (result.ok) {
      await setTokens(result.tokens); // enregistré avant de libérer les requêtes en attente
      return 'ok';
    }
    if (result.kind === 'rejected') {
      await clear();
      onSessionExpired();
      return 'rejected';
    }
    return 'network';
  }

  /** Un seul rafraîchissement à la fois ; les appels concurrents partagent la même promesse. */
  function refreshOnce(): Promise<RefreshOutcome> {
    if (!inFlight) {
      inFlight = doRefresh().finally(() => {
        inFlight = null;
      });
    }
    return inFlight;
  }

  async function send(request: Request, accessToken: string | undefined): Promise<Response> {
    const headers = new Headers(request.headers);
    if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`);
    // AbortController manuel : AbortSignal.timeout/any ne sont pas garantis sur React Native.
    const controller = new AbortController();
    const abort = () => controller.abort();
    const timer = setTimeout(abort, timeoutMs);
    request.signal?.addEventListener?.('abort', abort);
    try {
      return await baseFetch(new Request(request, { headers, signal: controller.signal }));
    } catch {
      throw new NetworkError();
    } finally {
      clearTimeout(timer);
      request.signal?.removeEventListener?.('abort', abort);
    }
  }

  /** `fetch` authentifié, à passer à `createApiClient(…, { fetch })`. */
  async function authFetch(request: Request): Promise<Response> {
    if (isPublicPath(request.url)) return send(request, undefined);

    if (inFlight) await inFlight; // aucune requête ne part avec un jeton en cours de remplacement
    let tokens = await getTokens();
    if (tokens && isExpired(tokens)) {
      const outcome = await refreshOnce();
      if (outcome === 'network') throw new NetworkError();
      tokens = await getTokens();
    }

    const replay = request.clone();
    const usedToken = tokens?.accessToken;
    const response = await send(request, usedToken);
    if (response.status !== 401 || !usedToken) return response;

    // Un autre appel a peut-être déjà rafraîchi pendant que celui-ci était en route.
    const latest = await getTokens();
    if (latest && latest.accessToken !== usedToken) return send(replay, latest.accessToken);

    const outcome = await refreshOnce();
    if (outcome === 'network') throw new NetworkError();
    if (outcome === 'rejected') return response;
    return send(replay, (await getTokens())?.accessToken);
  }

  return { authFetch, refreshOnce, getTokens, setTokens, clear };
}

export type TokenManager = ReturnType<typeof createTokenManager>;
