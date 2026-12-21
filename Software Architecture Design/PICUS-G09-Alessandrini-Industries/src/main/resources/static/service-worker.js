/* PICUS service worker (PWA installabile, ADR sul tema scuro invariato).
 *
 * Strategia prudente per un'app autenticata e dinamica:
 * - navigazioni: network-first, fallback alla pagina offline statica;
 * - asset statici pubblici (solo /css/, /images/, /webjars/): cache-first con
 *   aggiornamento in background (stale-while-revalidate);
 * - tutto il resto (API, POST, pagine autenticate e foto profilo): solo rete,
 *   mai in cache. La foto profilo vive allo stesso URL per ogni utente: se
 *   finisse in cache, al cambio account si vedrebbe l'immagine del precedente.
 * Bump CACHE_NAME a ogni release che cambia gli asset statici.
 */
const CACHE_NAME = 'picus-static-v11';
const OFFLINE_URL = '/offline.html';
const PRECACHE_URLS = [
    OFFLINE_URL,
    '/css/stylesheet.css',
    '/images/picus-logo.png',
    '/images/picus-logo-dark.png',
    '/images/icon-192.png',
    '/images/icon-512.png',
    '/images/icon-maskable-512.png',
    '/images/apple-touch-icon.png'
];

self.addEventListener('install', event => {
    event.waitUntil(
        caches.open(CACHE_NAME)
            .then(cache => cache.addAll(PRECACHE_URLS))
            .then(() => self.skipWaiting())
    );
});

self.addEventListener('activate', event => {
    event.waitUntil(
        caches.keys()
            .then(names => Promise.all(
                names.filter(name => name !== CACHE_NAME).map(name => caches.delete(name))
            ))
            .then(() => self.clients.claim())
    );
});

function isStaticAsset(request, url) {
    if (request.method !== 'GET') return false;
    // Per-utente/dinamici: mai in cache, anche se sono immagini.
    if (url.pathname.startsWith('/profilo/') ||
        /^\/utenti\/[^/]+\/foto$/.test(url.pathname)) {
        return false;
    }
    // Solo asset pubblici per percorso (niente scorciatoia per destination:
    // catturava anche la foto profilo, servita come <img>).
    return url.pathname.startsWith('/css/') ||
        url.pathname.startsWith('/images/') ||
        url.pathname.startsWith('/webjars/');
}

self.addEventListener('fetch', event => {
    const { request } = event;
    if (request.method !== 'GET') return;

    const url = new URL(request.url);
    if (url.origin !== self.location.origin) return;

    if (request.mode === 'navigate') {
        event.respondWith(
            fetch(request).catch(() => caches.match(OFFLINE_URL))
        );
        return;
    }

    if (isStaticAsset(request, url)) {
        event.respondWith(
            caches.open(CACHE_NAME).then(cache =>
                cache.match(request, { ignoreSearch: true }).then(cached => {
                    const network = fetch(request).then(response => {
                        const cacheControl = response ? (response.headers.get('Cache-Control') || '') : '';
                        if (response && response.status === 200 && !cacheControl.includes('no-store')) {
                            cache.put(request, response.clone());
                        }
                        return response;
                    }).catch(() => cached);
                    return cached || network;
                })
            )
        );
    }
    // Tutto il resto: rete soltanto, nessuna intercettazione.
});
