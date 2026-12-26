import { createClient } from "npm:@supabase/supabase-js@2";
import { JWT } from "npm:google-auth-library@9";

const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
const reply = (body: unknown, status = 200) => Response.json(body, { status });

Deno.serve(async (req) => {
  const { p_token } = await req.json().catch(() => ({}));
  const { data: account } = await db.rpc("aman_who", { p_token });
  if (!account) return reply({ message: "سجّل الأول" }, 401);
  const { data, error } = await db.rpc("claim_alert_v2", { p_account: account });
  if (error) return reply({ message: error.message }, 400);

  const sa = JSON.parse(Deno.env.get("FCM_SERVICE_ACCOUNT")!);
  const jwt = new JWT({ email: sa.client_email, key: sa.private_key, scopes: ["https://www.googleapis.com/auth/firebase.messaging"] });
  const { token: access } = await jwt.getAccessToken();
  const results = await Promise.all((data.tokens as string[]).map((token) =>
    fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
      method: "POST",
      headers: { Authorization: `Bearer ${access}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: {
        token,
        notification: { title: "⚠️ تنبيه من أمان", body: `خلوا بالكم: ${data.name || "حد من العيلة"} في مكالمة دلوقتي ومشتبه إنها AI أو صوت مستنسخ` },
        android: { priority: "high", notification: { channel_id: "family_alerts" } },
      } }),
    })));
  const sent = results.filter((r) => r.ok).length;
  return sent ? reply({ sent }) : reply({ message: "التنبيه ما وصلش لحد" }, 502);
});
