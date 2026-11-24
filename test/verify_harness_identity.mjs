/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
/**
 * Identidad de DeepSeek Harness en el descubrimiento de puerto (P22).
 *
 * Regresion real: Harness 0.2.3-alpha.2 cambio la pagina 401 de
 * "dsh web authentication required" a "Connect to this Host". El puente dejo de
 * confirmar el puerto, se quedo en el puerto por defecto muerto y /healthz dio
 * 503. Estas pruebas fijan los marcadores nuevos y viejos, y el respaldo con
 * cookie firmada para que un cambio de HTML no vuelva a tumbar la deteccion.
 *
 * Todo ocurre contra servidores HTTP efimeros en 127.0.0.1: no toca la red del
 * usuario ni un Harness real.
 *
 *   node test/verify_harness_identity.mjs
 */
import http from "node:http";
import { probeDshIdentity, setIdentityCookieProvider } from "../src/network.mjs";

const checks = [];
const check = (name, ok, detail = "") => {
  checks.push(Boolean(ok));
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? "  ->  " + detail : ""}`);
};

const HOST = "127.0.0.1";
const COOKIE = "dsh-auth-test=v1.firma";

/** Servidor efimero que responde siempre con status/body y exige cookie opcional. */
const serve = (status, body, { requireCookie = "" } = {}) =>
  new Promise((resolve) => {
    const server = http.createServer((request, response) => {
      const cookie = String(request.headers.cookie || "");
      if (requireCookie) {
        const accepted = cookie.includes(requireCookie);
        response.writeHead(accepted ? 200 : 401, { "content-type": "text/html" });
        response.end(accepted ? body.replace("__BODY__", "__DSH_BOOT__") : "<html>login required</html>");
        return;
      }
      response.writeHead(status, { "content-type": "text/html" });
      response.end(body);
    });
    server.listen(0, HOST, () => {
      const port = server.address().port;
      resolve({ port, close: () => new Promise((done) => server.close(done)) });
    });
  });

// --- Marcadores: pagina nueva y pagina vieja --------------------------------
const newPage = await serve(401, "<title>Connect to this Host</title><p>authentication</p>");
const oldPage = await serve(401, "<p>dsh web authentication required</p>");
const tokenPage = await serve(200, '<html><body class="--dsw-bg-base">boot</body></html>');

check(
  "Pagina 401 nueva (\"Connect to this Host\") confirma identidad",
  (await probeDshIdentity(newPage.port, HOST, 300)).identity === "confirmed"
);
check(
  "Pagina 401 vieja (\"dsh web authentication required\") sigue confirmando",
  (await probeDshIdentity(oldPage.port, HOST, 300)).identity === "confirmed"
);
check(
  "Tokens --dsw- de la UI confirman identidad",
  (await probeDshIdentity(tokenPage.port, HOST, 300)).identity === "confirmed"
);

// --- Lo que NO debe confirmar ----------------------------------------------
const emptyPage = await serve(401, "<p>login</p>");
const suspicious200 = await serve(200, "<p>ok</p>");
const closedServer = await serve(401, "<html>login required</html>");
const unknownPort = closedServer.port;
await closedServer.close();

check(
  "Un 401 sin marcador queda como possible (no confirma)",
  (await probeDshIdentity(emptyPage.port, HOST, 300)).identity === "possible"
);
check(
  "Un 200 sin marcador no es DSH",
  (await probeDshIdentity(suspicious200.port, HOST, 300)).identity === "none"
);
check(
  "Un puerto cerrado no es DSH",
  (await probeDshIdentity(unknownPort, HOST, 150)).identity === "none"
);
check(
  "Un host que no es IP no se sondea",
  (await probeDshIdentity(1234, "harness.local", 150)).identity === "none"
);

// --- Respaldo con cookie firmada (Harness real la acepta; un impostor no) ---
const signedOnly = await serve(401, "<html>__BODY__</html>", { requireCookie: COOKIE });
let seenAuthority = "";
setIdentityCookieProvider((authority) => {
  seenAuthority = authority;
  return COOKIE;
});
const signed = await probeDshIdentity(signedOnly.port, HOST, 300);
check("El proveedor recibe la autoridad host:puerto", seenAuthority === `${HOST}:${signedOnly.port}`, seenAuthority);
check("Cookie firmada aceptada: identidad confirmada", signed.identity === "confirmed", `${signed.status}/${signed.via || "anon"}`);

const impostor = await serve(401, "<html>__BODY__</html>", { requireCookie: "otra-cookie" });
const impostorResult = await probeDshIdentity(impostor.port, HOST, 300);
check("Cookie rechazada: no se confirma identidad", impostorResult.identity === "possible", impostorResult.identity);

setIdentityCookieProvider(null);
const withoutProvider = await probeDshIdentity(signedOnly.port, HOST, 300);
check("Sin proveedor no hay respaldo por cookie", withoutProvider.identity === "possible", withoutProvider.identity);

for (const item of [newPage, oldPage, tokenPage, emptyPage, suspicious200, signedOnly, impostor]) await item.close();

const failed = checks.filter((ok) => !ok).length;
console.log(`\nRESULTADO: ${checks.length - failed}/${checks.length}`);
if (failed > 0) process.exitCode = 1;
