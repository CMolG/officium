// Fills a running Officium Local with a small demo project, so the board has something to show.
//   docker compose run --rm demo-seed
// Runs inside the web image (Node), so Docker is the only prerequisite on every OS.
// OFFICIUM_API_URL: the API (default http://api:8080). Honors OFFICIUM_LOCAL_TOKEN like the API does.
const BASE = process.env.OFFICIUM_API_URL || "http://api:8080";
const token = process.env.OFFICIUM_LOCAL_TOKEN || "";
const headers = { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) };

async function api(method, path, body) {
  const res = await fetch(`${BASE}${path}`, { method, headers, body: body ? JSON.stringify(body) : undefined });
  if (!res.ok) throw new Error(`${method} ${path} answered ${res.status}: ${await res.text()}`);
  return res.json();
}

// `docker compose up -d` returns before the API listens: wait for it, for at most a minute.
for (let attempt = 1; ; attempt++) {
  try {
    await fetch(`${BASE}/officium/v1/projects`, { headers });
    break;
  } catch (error) {
    if (attempt >= 60) throw new Error(`The API at ${BASE} did not answer in 60 s: ${error.cause?.code ?? error.message}`);
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
}

const existing = (await api("GET", "/officium/v1/projects")).find((p) => p.keyPrefix === "SHOP");
if (existing) {
  console.log(`Demo project Storefront (${existing.id}) already exists: nothing to do.`);
  process.exit(0);
}

const project = await api("POST", "/officium/v1/projects", { name: "Storefront", keyPrefix: "SHOP" });
const base = `/officium/v1/projects/${project.id}/cards`;

const create = (card) => api("POST", base, card);
const move = (card, status, extra = {}) =>
  api("POST", `${base}/${card.id}/move`, { expectedVersion: card.version, status, position: 0, ...extra });
const ai = (title, category, priority, status, epic) =>
  create({ title, category, priority, status, executor: "ai", ...(epic ? { epic } : {}) });

const epic = await create({
  title: "Checkout v2", category: "epic", executor: "ai", priority: "high",
  description: "Faster checkout with partial refunds and clear taxes.",
});

await ai("Gift cards at checkout", "feature", "medium", "refine");
await ai("Search filters remember the last choice", "enhancement", "low", "todo");
await ai("Show tax per line in the cart", "feature", "high", "todo", epic.key);
await move(await ai("Refund flow for partial orders", "feature", "high", "todo", epic.key), "doing");
const price = await ai("Price API returns cents, not floats", "bug", "high", "todo");
await move(await move(price, "doing"), "review");
const coupon = await ai("Coupon codes ignore letter case", "bug", "medium", "todo", epic.key);
await move(await move(await move(coupon, "doing"), "review"), "doing", {
  reviewReturn: { reasons: ["tests-missing-or-red"], findings: "No test pins the lowercase code path." },
});
await create({
  title: "Approve the new pricing page copy", category: "feature", priority: "high", status: "todo",
  executor: "human", description: "No form: a yes or no in the comments is enough.",
});

console.log(`Demo project Storefront (${project.id}) is ready: open the board and pick it.`);
