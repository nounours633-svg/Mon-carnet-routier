import { createClient } from "npm:@supabase/supabase-js@2";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL") ?? "";
const rawPublishableKeys = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS") ?? "{}";
const rawSecretKeys = Deno.env.get("SUPABASE_SECRET_KEYS") ?? "{}";
let publishableKey = Deno.env.get("SUPABASE_ANON_KEY")
  ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY")
  ?? "";
let serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")
  ?? Deno.env.get("SUPABASE_SECRET_KEY")
  ?? "";
try {
  const keys = JSON.parse(rawPublishableKeys);
  publishableKey = keys.default ?? publishableKey;
} catch {
  // Older projects expose SUPABASE_ANON_KEY or SUPABASE_PUBLISHABLE_KEY directly.
}
try {
  const keys = JSON.parse(rawSecretKeys);
  serviceRoleKey = keys.default ?? serviceRoleKey;
} catch {
  // Older projects expose SUPABASE_SERVICE_ROLE_KEY directly.
}
if (!SUPABASE_URL || !serviceRoleKey || !publishableKey) {
  throw new Error("Missing Supabase function environment variables.");
}

const admin = createClient(SUPABASE_URL, serviceRoleKey, {
  auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
});

const APP_ORIGIN = "https://nounours633-svg.github.io";
const corsHeaders = {
  "Access-Control-Allow-Origin": APP_ORIGIN,
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Max-Age": "86400",
  "Vary": "Origin",
};

function reply(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store, private",
      "Pragma": "no-cache",
    },
  });
}

function randomToken(bytes = 32): string {
  const value = new Uint8Array(bytes);
  crypto.getRandomValues(value);
  let binary = "";
  for (const byte of value) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

function bearerToken(req: Request): string | null {
  const header = req.headers.get("Authorization") ?? "";
  const match = header.match(/^Bearer\s+(.+)$/i);
  return match?.[1] ?? null;
}

async function authenticatedUserId(req: Request): Promise<string | null> {
  const jwt = bearerToken(req);
  if (!jwt) return null;
  const auth = createClient(SUPABASE_URL, publishableKey, {
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
  const { data, error } = await auth.auth.getUser(jwt);
  if (error || !data.user) return null;
  return data.user.id;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    const origin = req.headers.get("Origin");
    if (origin && origin !== APP_ORIGIN) return new Response(null, { status: 403 });
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST") return reply({ error: "Method not allowed" }, 405);

  const origin = req.headers.get("Origin");
  if (origin && origin !== APP_ORIGIN) return reply({ error: "Origin not allowed" }, 403);

  try {
    const body = await req.json();
    const action = String(body?.action ?? "");

    if (action === "pair") {
      const userId = await authenticatedUserId(req);
      if (!userId) return reply({ error: "Connexion expirée. Reconnecte-toi à Google." }, 401);

      const code = randomToken(32);
      const codeHash = await sha256(code);
      const expiresAt = new Date(Date.now() + 5 * 60 * 1000).toISOString();
      const { error } = await admin.from("widget_pairing_codes").insert({
        code_hash: codeHash,
        user_id: userId,
        expires_at: expiresAt,
      });
      if (error) throw error;
      return reply({ code, expires_at: expiresAt });
    }

    if (action === "redeem") {
      const code = String(body?.code ?? "");
      if (!/^[A-Za-z0-9_-]{40,50}$/.test(code)) {
        return reply({ error: "Code d'association invalide ou expiré." }, 400);
      }
      const codeHash = await sha256(code);
      const now = new Date().toISOString();
      const { data: pairing, error: redeemError } = await admin
        .from("widget_pairing_codes")
        .update({ redeemed_at: now })
        .eq("code_hash", codeHash)
        .is("redeemed_at", null)
        .gt("expires_at", now)
        .select("user_id")
        .maybeSingle();
      if (redeemError) throw redeemError;
      if (!pairing?.user_id) return reply({ error: "Code déjà utilisé ou expiré. Relance l'association depuis le carnet." }, 401);

      const token = randomToken(32);
      const tokenHash = await sha256(token);
      const expiresAt = new Date(Date.now() + 180 * 24 * 60 * 60 * 1000).toISOString();
      const { error: insertError } = await admin.from("widget_tokens").insert({
        token_hash: tokenHash,
        user_id: pairing.user_id,
        expires_at: expiresAt,
      });
      if (insertError) throw insertError;
      return reply({ token, expires_at: expiresAt });
    }

    if (action === "revoke_all") {
      const userId = await authenticatedUserId(req);
      if (!userId) return reply({ error: "Connexion expirée." }, 401);
      const now = new Date().toISOString();
      const { error } = await admin.from("widget_tokens")
        .update({ revoked_at: now })
        .eq("user_id", userId)
        .is("revoked_at", null);
      if (error) throw error;
      return reply({ revoked: true });
    }

    if (action === "snapshot" || action === "revoke" || action === "save_day") {
      const token = String(body?.token ?? "");
      if (!/^[A-Za-z0-9_-]{40,50}$/.test(token)) return reply({ error: "Widget non associé." }, 401);
      const tokenHash = await sha256(token);
      const now = new Date().toISOString();
      const { data: credential, error } = await admin
        .from("widget_tokens")
        .select("user_id,expires_at")
        .eq("token_hash", tokenHash)
        .is("revoked_at", null)
        .gt("expires_at", now)
        .maybeSingle();
      if (error) throw error;
      if (!credential?.user_id) return reply({ error: "Association expirée. Ouvre Mon Carnet Routier pour reconnecter le widget." }, 401);

      if (action === "revoke") {
        const { error: revokeError } = await admin
          .from("widget_tokens")
          .update({ revoked_at: now })
          .eq("token_hash", tokenHash)
          .is("revoked_at", null);
        if (revokeError) throw revokeError;
        return reply({ revoked: true });
      }

      const date = String(body?.date ?? "");
      if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) return reply({ error: "Date locale invalide." }, 400);
      const { data: carnet, error: carnetError } = await admin
        .from("carnet_utilisateur")
        .select("jours,updated_at")
        .eq("user_id", credential.user_id)
        .maybeSingle();
      if (carnetError) throw carnetError;

      const days = Array.isArray(carnet?.jours) ? carnet.jours : [];
      const day: Record<string, unknown> = days.find((item: Record<string, unknown>) => item?.date === date) ?? {};
      if (action === "save_day") {
        const expectedUpdatedAt = body?.expected_updated_at ?? null;
        const currentUpdatedAt = carnet?.updated_at ?? null;
        if (expectedUpdatedAt !== currentUpdatedAt) {
          return reply({ error: "Le carnet a été modifié ailleurs depuis son ouverture. Actualise le widget et recommence pour éviter d'écraser des données." }, 409);
        }
        const incoming = body?.day;
        if (!incoming || typeof incoming !== "object" || Array.isArray(incoming) || incoming.date !== date) {
          return reply({ error: "Journée invalide." }, 400);
        }
        const allowed = ["startCity","departure","endCity","arrival","drive","work","km","kmDeduct","meals","nights","remarks","operations"];
        const clean: Record<string, unknown> = {};
        for (const key of allowed) if (Object.prototype.hasOwnProperty.call(incoming, key)) clean[key] = incoming[key];
        for (const key of ["drive","work","km","kmDeduct","meals","nights"]) {
          if (clean[key] !== undefined && (!Number.isInteger(Number(clean[key])) || Number(clean[key]) < 0 || Number(clean[key]) > 100000)) {
            return reply({ error: "Valeur numérique invalide : " + key }, 400);
          }
          if (clean[key] !== undefined) clean[key] = Number(clean[key]);
        }
        for (const key of ["startCity","departure","endCity","arrival","remarks"]) {
          if (clean[key] !== undefined && (typeof clean[key] !== "string" || clean[key].length > 500)) {
            return reply({ error: "Texte invalide : " + key }, 400);
          }
        }
        if (clean.operations !== undefined) {
          if (!Array.isArray(clean.operations) || clean.operations.length > 80) return reply({ error: "Liste d'étapes invalide." }, 400);
          const validTypes = new Set(["loading","trip","unloading","pause","waiting","rest"]);
          for (const op of clean.operations as unknown[]) {
            if (!op || typeof op !== "object" || Array.isArray(op)) return reply({ error: "Étape invalide." }, 400);
            const item = op as Record<string, unknown>;
            if (!validTypes.has(String(item.type)) || typeof item.city !== "string" || item.city.length > 200 ||
                typeof item.time !== "string" || item.time.length > 10) return reply({ error: "Étape invalide." }, 400);
          }
        }
        const existingIndex = days.findIndex((item: Record<string, unknown>) => item?.date === date);
        const existing = existingIndex >= 0 ? days[existingIndex] : { date, id: "widget-" + crypto.randomUUID() };
        const merged = { ...existing, ...clean, date };
        if (existingIndex >= 0) days[existingIndex] = merged; else days.push(merged);
        const { error: saveError } = await admin.from("carnet_utilisateur")
          .upsert({ user_id: credential.user_id, jours: days, updated_at: now }, { onConflict: "user_id" });
        if (saveError) throw saveError;
        const { error: usageError } = await admin.from("widget_tokens").update({ last_used_at: now }).eq("token_hash", tokenHash);
        if (usageError) throw usageError;
        return reply({ saved: true, date });
      }

      const drive = Math.max(0, Number(day.drive) || 0);
      const work = Math.max(0, Number(day.work) || 0);
      const km = Math.max(0, (Number(day.km) || 0) - (Number(day.kmDeduct) || 0));

      const { error: usageError } = await admin.from("widget_tokens")
        .update({ last_used_at: now }).eq("token_hash", tokenHash);
      if (usageError) throw usageError;
      return reply({
        date,
        drive_minutes: drive,
        work_minutes: work,
        total_minutes: drive + work,
        km,
        day,
        synced_at: carnet?.updated_at ?? null,
        has_backup: Boolean(carnet),
      });
    }

    return reply({ error: "Action inconnue." }, 400);
  } catch (error) {
    console.error("widget-api error:", error);
    return reply({ error: "Erreur temporaire du service widget." }, 500);
  }
});
