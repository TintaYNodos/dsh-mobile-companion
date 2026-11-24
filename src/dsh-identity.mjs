/*
 * Copyright (c) 2026 Tinta y Nodos / Ismael Muñoz Reyes. All rights reserved.
 * SPDX-License-Identifier: BUSL-1.1
 * See LICENSE file in repository root for full terms.
 */
/**
 * Identidad de DeepSeek Harness para el descubrimiento de puerto (P22).
 *
 * Un puerto "que responde" no es Harness. Se exige un marcador real de la UI o,
 * como respaldo, la cookie de sesion firmada con el secreto de
 * `.credentials.yaml`: un Harness real la acepta y devuelve `__DSH_BOOT__`; una
 * pagina ajena no puede falsificarla.
 *
 * Harness 0.2.3-alpha.2 cambio la pagina 401 de "dsh web authentication
 * required" a "Connect to this Host". Los marcadores viejos se conservan por
 * compatibilidad y se aceptan los prefijos de token `--dsw-` de la UI.
 */
import http from "node:http";
import net from "node:net";
import { config } from "./config.mjs";

const DSH_MARKERS = ["dsh web authentication required", "connect to this host", "__dsh_boot__", "--dsw-"];
const DSH_STATUSES = [200, 401, 403];

// Se registra desde bridge.mjs para no crear un ciclo de imports (crypto.mjs ya
// importa network.mjs y aqui se necesita createSessionCookie).
let identityCookieFor = null;

/** @param {null | ((authority: string) => string)} provider */
export function setIdentityCookieProvider(provider) {
  identityCookieFor = typeof provider === "function" ? provider : null;
}

const identityOf = (status, body) => {
  const hay = body.toLowerCase();
  return DSH_MARKERS.some((marker) => hay.includes(marker))
    ? { status, identity: "confirmed" }
    : { status, identity: status === 200 ? "none" : "possible" };
};

/** Una sonda GET / con o sin cookie. Resuelve {status, identity} sin puerto. */
function probeOnce(port, host, timeoutMs, cookie) {
  return new Promise((resolve) => {
    let settled = false;
    const finish = (result) => { if (!settled) { settled = true; resolve(result); } };
    const headers = cookie ? { cookie } : {};
    const request = http.request(
      { hostname: host, port, method: "GET", path: "/", timeout: timeoutMs, agent: false, headers },
      (response) => {
        const status = response.statusCode || 0;
        if (!DSH_STATUSES.includes(status)) { response.resume(); return finish({ status, identity: "none" }); }
        let body = "";
        response.setEncoding("utf8");
        response.on("data", (chunk) => {
          body += chunk;
          const result = identityOf(status, body);
          if (result.identity === "confirmed") { request.destroy(); finish(result); }
          else if (body.length > 65536) { request.destroy(); finish({ status, identity: "none" }); }
        });
        response.on("end", () => finish(identityOf(status, body)));
      }
    );
    request.on("timeout", () => { request.destroy(); finish({ status: 0, identity: "none" }); });
    request.on("error", () => finish({ status: 0, identity: "none" }));
    request.end();
  });
}

/** P22: { port, status, identity } con identity confirmed|possible|none. Si algo
 * responde pero no confirma, se reintenta con la cookie firmada. */
export async function probeDshIdentity(port, host = config.targetHost, timeoutMs = 500) {
  if (!net.isIP(host)) return { port, status: 0, identity: "none" };

  const anonymous = await probeOnce(port, host, timeoutMs, null);
  if (anonymous.identity === "confirmed") return { port, ...anonymous };

  if (identityCookieFor && (anonymous.status === 200 || anonymous.status === 401 || anonymous.status === 403)) {
    let cookie = "";
    try {
      cookie = identityCookieFor(`${host}:${port}`);
    } catch {
      cookie = "";
    }
    if (cookie) {
      const signed = await probeOnce(port, host, timeoutMs, cookie);
      if (signed.identity === "confirmed") return { port, status: signed.status, identity: "confirmed", via: "cookie" };
    }
  }

  return { port, ...anonymous };
}

/** true solo con identidad DSH confirmada. */
export const probePort = (port, host = config.targetHost, timeoutMs = 500) =>
  probeDshIdentity(port, host, timeoutMs).then((result) => result.identity === "confirmed");
