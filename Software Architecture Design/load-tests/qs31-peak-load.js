import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Rate, Trend } from 'k6/metrics';

/**
 * QS#31 — Picco alla scadenza trimestrale (ADR-030, #31, #103).
 *
 * Simula:
 *  - fino a 100 Operatori che salvano bozze (incluse chiamate htmx) e inviano la scheda trimestrale;
 *  - OPT che eseguono operazioni sulle richieste in parallelo;
 *  - (opzionale, con RUN_EXPORT=true) Amministratore del Banco che avvia export asincroni CSV/XLSX.
 *
 * Soglie attese (QS#31):
 *  - Invio scheda p95 <= 2000 ms
 *  - Operazioni richieste p95 <= 1000 ms (degrado <= 20% rispetto alla baseline senza export)
 *  - Errori < 1%
 *  - 0 schede perse
 */

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PERIOD = __ENV.PERIOD || currentPeriodCode();
const RUN_EXPORT = (__ENV.RUN_EXPORT || 'true') === 'true';
const OPERATOR_COUNT = parseInt(__ENV.OPERATOR_COUNT || '100', 10);
const PASSWORD = __ENV.DEMO_PASSWORD || 'password';

const reportSubmitDuration = new Trend('report_submit_duration', true);
const draftSaveDuration = new Trend('report_draft_save_duration', true);
const requestOpsDuration = new Trend('request_ops_duration', true);
const exportStartDuration = new Trend('export_start_duration', true);
const lostReports = new Rate('lost_reports');

export const options = {
    scenarios: {
        operators_peak: {
            executor: 'ramping-vus',
            exec: 'operatorFlow',
            startVUs: 0,
            stages: [
                { duration: '15s', target: 50 },
                { duration: '30s', target: 100 },
                { duration: '30s', target: 100 },
                { duration: '15s', target: 0 },
            ],
            gracefulRampDown: '10s',
        },
        opt_requests: {
            executor: 'constant-vus',
            exec: 'optRequestFlow',
            vus: 15,
            duration: '90s',
        },
        ...(RUN_EXPORT
            ? {
                  banco_export: {
                      executor: 'constant-arrival-rate',
                      exec: 'bancoExportFlow',
                      rate: 1,
                      timeUnit: '10s',
                      duration: '90s',
                      preAllocatedVUs: 2,
                      maxVUs: 4,
                  },
              }
            : {}),
    },
    thresholds: {
        http_req_failed: ['rate<0.01'],
        report_submit_duration: ['p(95)<=2000'],
        request_ops_duration: ['p(95)<=1000'],
        lost_reports: ['rate==0'],
    },
};

function currentPeriodCode() {
    const now = new Date();
    const quarter = Math.floor(now.getUTCMonth() / 3) + 1;
    return `${now.getUTCFullYear()}-Q${quarter}`;
}

function extractCsrf(html) {
    const match = html.match(/name="_csrf"\s+value="([^"]+)"/);
    return match ? match[1] : '';
}

function login(email, password) {
    const loginPage = http.get(`${BASE_URL}/login`);
    const csrf = extractCsrf(loginPage.body);
    const res = http.post(
        `${BASE_URL}/login`,
        {
            username: email,
            password: password,
            _csrf: csrf,
        },
        { redirects: 3 }
    );
    check(res, {
        'login succeeded': (r) => r.status === 200 && !r.url.includes('/login?error'),
    });
    return res;
}

export function operatorFlow() {
    const idx = ((__VU - 1) % OPERATOR_COUNT) + 1;
    const email = __ENV[`OP_EMAIL_${idx}`] || `operatore${idx}@picus.it`;

    login(email, PASSWORD);

    group('create_or_open_draft', () => {
        const listRes = http.get(`${BASE_URL}/schede`);
        const csrf = extractCsrf(listRes.body);
        const startRes = http.post(
            `${BASE_URL}/schede/nuova`,
            { periodo: PERIOD, _csrf: csrf },
            { redirects: 3 }
        );
        const match = startRes.url.match(/\/schede\/([0-9a-f-]+)\//i);
        if (!match) {
            lostReports.add(1);
            return;
        }
        const reportId = match[1];

        // Simula salvataggio htmx bozza (ADR-026)
        const sec4Page = http.get(`${BASE_URL}/schede/${reportId}/sezioni/4`);
        const sec4Csrf = extractCsrf(sec4Page.body);
        const htmxRes = http.post(
            `${BASE_URL}/schede/${reportId}/sezioni/4`,
            {
                households: '5',
                beneficiaries: '12',
                women: '7',
                men: '5',
                under18: '2',
                from18to29: '3',
                from30to64: '5',
                over64: '2',
                withDisabilities: '1',
                thirdCountryNationals: '2',
                foreignersAndMinorities: '2',
                homeless: '0',
                _csrf: sec4Csrf,
            },
            { headers: { 'HX-Request': 'true' } }
        );
        draftSaveDuration.add(htmxRes.timings.duration);

        // Salva le sezioni rimanenti e invia
        const sec1Csrf = extractCsrf(http.get(`${BASE_URL}/schede/${reportId}/sezioni/1`).body);
        http.post(`${BASE_URL}/schede/${reportId}/sezioni/1`, {
            firstName: 'Mario',
            lastName: `Operatore${idx}`,
            birthPlace: 'Napoli',
            birthDate: '1980-01-01',
            fiscalCode: 'RSSMRA80A01F839W',
            _csrf: sec1Csrf,
        });

        const sec2Csrf = extractCsrf(http.get(`${BASE_URL}/schede/${reportId}/sezioni/2`).body);
        http.post(`${BASE_URL}/schede/${reportId}/sezioni/2`, {
            operatorType: 'ASSISTENTE_SOCIALE',
            contractType: 'FULL_TIME_INDETERMINATO',
            level: 'D2',
            _csrf: sec2Csrf,
        });

        const sec3Csrf = extractCsrf(http.get(`${BASE_URL}/schede/${reportId}/sezioni/3`).body);
        http.post(`${BASE_URL}/schede/${reportId}/sezioni/3`, {
            hourlyCost: '20.00',
            hours: '100',
            _csrf: sec3Csrf,
        });

        const sec5Csrf = extractCsrf(http.get(`${BASE_URL}/schede/${reportId}/sezioni/5`).body);
        http.post(`${BASE_URL}/schede/${reportId}/sezioni/5`, {
            householdsToPublicServices: '3',
            householdsToPrivateServices: '1',
            _csrf: sec5Csrf,
        });

        const summaryRes = http.get(`${BASE_URL}/schede/${reportId}/riepilogo`);
        const summaryCsrf = extractCsrf(summaryRes.body);
        const submitRes = http.post(
            `${BASE_URL}/schede/${reportId}/invia`,
            { conferma: 'true', _csrf: summaryCsrf },
            { redirects: 3 }
        );
        reportSubmitDuration.add(submitRes.timings.duration);

        const ok = check(submitRes, {
            'report submitted or already submitted': (r) =>
                r.status === 200 && r.url.includes(`/schede/${reportId}/ricevuta`),
        });
        lostReports.add(ok ? 0 : 1);
    });

    sleep(1);
}

export function optRequestFlow() {
    const email = __ENV.OPT_EMAIL || 'opt1@picus.it';
    login(email, PASSWORD);

    const listRes = http.get(`${BASE_URL}/richieste`);
    requestOpsDuration.add(listRes.timings.duration);
    check(listRes, {
        'requests list ok': (r) => r.status === 200,
    });

    const newPage = http.get(`${BASE_URL}/richieste/nuova`);
    requestOpsDuration.add(newPage.timings.duration);
    check(newPage, {
        'new request page ok': (r) => r.status === 200,
    });

    sleep(0.5);
}

export function bancoExportFlow() {
    const email = __ENV.BANCO_EMAIL || 'admin@banco.it';
    login(email, PASSWORD);

    const pageRes = http.get(`${BASE_URL}/banco/rendicontazione`);
    const csrf = extractCsrf(pageRes.body);

    const format = Math.random() < 0.8 ? 'CSV' : 'XLSX';
    const startRes = http.post(
        `${BASE_URL}/banco/rendicontazione/export`,
        { periodo: PERIOD, formato: format, _csrf: csrf },
        { redirects: 0 }
    );
    exportStartDuration.add(startRes.timings.duration);

    check(startRes, {
        'export accepted or gracefully rejected': (r) => r.status === 302,
    });

    const location = startRes.headers.Location;
    if (location && location.includes('/banco/rendicontazione/export/')) {
        for (let i = 0; i < 10; i++) {
            const statusRes = http.get(`${BASE_URL}${location}`);
            if (statusRes.body && statusRes.body.includes('/download')) {
                const dlRes = http.get(`${BASE_URL}${location}/download`);
                check(dlRes, {
                    'export download ok': (r) => r.status === 200 && r.body.length > 0,
                });
                break;
            }
            sleep(1);
        }
    }
}
