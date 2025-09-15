import express from "express";
import pkg from "pg";
import clientProm from "prom-client";

const { Pool } = pkg;
const app = express();
app.use(express.json());

const PORT = process.env.PORT || 8080;

const pool = new Pool({
  host: process.env.DB_HOST || "localhost",
  user: process.env.DB_USER || "demo",
  password: process.env.DB_PASSWORD || "demo",
  database: process.env.DB_NAME || "demo",
});

async function initDb() {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS products(
      id SERIAL PRIMARY KEY,
      name TEXT NOT NULL,
      price NUMERIC(10,2) NOT NULL DEFAULT 0,
      created_at TIMESTAMP DEFAULT NOW()
    );
  `);
}
initDb().catch(err => {
  console.error("DB init error:", err);
  process.exit(1);
});

/* ---- Prometheus metrics ---- */
clientProm.collectDefaultMetrics(); // process metrics (CPU, RSS, GC, eventloop)

const reqCounter = new clientProm.Counter({
  name: "api_http_requests_total",
  help: "Total HTTP requests",
  labelNames: ["route", "method", "status"]
});

const reqDuration = new clientProm.Histogram({
  name: "api_http_request_duration_seconds",
  help: "HTTP request duration seconds",
  labelNames: ["route", "method", "status"],
  buckets: [0.01,0.025,0.05,0.1,0.25,0.5,1,2,5]
});

app.use((req, res, next) => {
  const start = process.hrtime.bigint();
  res.on("finish", () => {
    const dur = Number(process.hrtime.bigint() - start) / 1e9;
    reqCounter.labels(req.route?.path || req.path, req.method, String(res.statusCode)).inc();
    reqDuration.labels(req.route?.path || req.path, req.method, String(res.statusCode)).observe(dur);
  });
  next();
});

app.get("/metrics", async (req, res) => {
  res.set("Content-Type", clientProm.register.contentType);
  res.end(await clientProm.register.metrics());
});

/* ---- CRUD Products ---- */

// Create
app.post("/api/products", async (req, res) => {
  const { name, price } = req.body || {};
  if (!name) return res.status(400).json({ error: "name is required" });
  const p = Number(price ?? 0);
  const { rows } = await pool.query(
    "INSERT INTO products(name, price) VALUES($1,$2) RETURNING *",
    [name, isNaN(p) ? 0 : p]
  );
  res.status(201).json(rows[0]);
});

// Read all (paged)
app.get("/api/products", async (req, res) => {
  const limit = Math.min(Number(req.query.limit || 50), 500);
  const offset = Number(req.query.offset || 0);
  const { rows } = await pool.query(
    "SELECT * FROM products ORDER BY id DESC LIMIT $1 OFFSET $2",
    [limit, offset]
  );
  res.json(rows);
});

// Read one
app.get("/api/products/:id", async (req, res) => {
  const { rows } = await pool.query("SELECT * FROM products WHERE id=$1", [req.params.id]);
  if (!rows.length) return res.status(404).json({ error: "not found" });
  res.json(rows[0]);
});

// Update
app.put("/api/products/:id", async (req, res) => {
  const { name, price } = req.body || {};
  const p = price !== undefined ? Number(price) : undefined;
  const { rows } = await pool.query(
    "UPDATE products SET name = COALESCE($1, name), price = COALESCE($2, price) WHERE id=$3 RETURNING *",
    [name ?? null, p ?? null, req.params.id]
  );
  if (!rows.length) return res.status(404).json({ error: "not found" });
  res.json(rows[0]);
});

// Delete
app.delete("/api/products/:id", async (req, res) => {
  const { rowCount } = await pool.query("DELETE FROM products WHERE id=$1", [req.params.id]);
  if (!rowCount) return res.status(404).json({ error: "not found" });
  res.status(204).end();
});

app.get("/", (req, res) => res.send("Demo API up"));

app.listen(PORT, () => console.log(`API running on http://0.0.0.0:${PORT}`));