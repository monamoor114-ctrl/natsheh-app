// Cloudflare Worker: يرسل إشعار تيليغرام عند وصول طلب جديد
// الأسرار (Secrets): BOT_TOKEN ، CHAT_IDS (أرقام المشرفين مفصولة بفاصلة)
const PROJECT = "natsheh-shop";
const CORS = {
  "access-control-allow-origin": "https://monamoor114-ctrl.github.io",
  "access-control-allow-methods": "POST, OPTIONS",
  "access-control-allow-headers": "content-type",
};
const v = (f, k) => f?.[k]?.stringValue ?? f?.[k]?.integerValue ?? f?.[k]?.doubleValue ?? "";

export default {
  async fetch(req, env) {
    if (req.method === "OPTIONS") return new Response(null, { headers: CORS });
    if (req.method !== "POST") return new Response("ok", { headers: CORS });
    try {
      const { id, t } = await req.json();
      if (!id || !t || !/^[A-Za-z0-9]{10,40}$/.test(id)) return new Response("bad", { status: 400, headers: CORS });
      // نقرأ الطلب بصلاحيات الزبون نفسه، فيثبت إنه طلبه فعلاً
      const r = await fetch(
        `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/orders/${id}`,
        { headers: { authorization: "Bearer " + t } }
      );
      if (!r.ok) return new Response("denied", { status: 403, headers: CORS });
      const d = (await r.json()).fields || {};
      if (v(d, "status") !== "new") return new Response("skip", { headers: CORS });
      const created = Date.parse(d.createdAt?.timestampValue || 0);
      if (!created || Date.now() - created > 5 * 60 * 1000) return new Response("old", { headers: CORS });
      const items = (d.items?.arrayValue?.values || []).map(x => {
        const f = x.mapValue.fields;
        return `• ${v(f, "name")} × ${v(f, "qty")} ${v(f, "unit")}`.trim();
      }).join("\n");
      const text =
        `🛒 طلب جديد #${id.slice(-5).toUpperCase()}\n` +
        `👤 ${v(d, "name")}\n📞 ${v(d, "phone")}\n📍 ${v(d, "address")}\n` +
        (v(d, "note") ? `📝 ${v(d, "note")}\n` : "") +
        `\n${items}\n\n💰 المجموع: ${Number(v(d, "total")).toFixed(2)} د.أ`;
      const ids = String(env.CHAT_IDS || "").split(",").map(s => s.trim()).filter(Boolean);
      await Promise.all(ids.map(chat_id =>
        fetch(`https://api.telegram.org/bot${env.BOT_TOKEN}/sendMessage`, {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({ chat_id, text }),
        })
      ));
      return new Response("sent", { headers: CORS });
    } catch (e) {
      return new Response("err", { status: 500, headers: CORS });
    }
  },
};
