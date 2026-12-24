// Creates or updates the tables in the database at DATABASE_URL.
import { drizzle } from "drizzle-orm/node-postgres";
import { migrate } from "drizzle-orm/node-postgres/migrator";
import pg from "pg";

// A preview of an unfinished branch usually shares the live database, so it must not change its tables.
if (process.env.VERCEL && process.env.VERCEL_ENV !== "production") {
  console.log("Not a production build: the database is left as it is.");
  process.exit(0);
}
// Changing tables needs a direct connection, which Neon calls "unpooled".
const connectionString = process.env.DATABASE_URL_UNPOOLED || process.env.DATABASE_URL;
if (!connectionString) {
  console.error("DATABASE_URL is not set, so there is no database to update.");
  process.exit(1);
}
const client = new pg.Client({ connectionString });
await client.connect();
await client.query("select pg_advisory_lock(720311)"); // two builds at once take turns
await migrate(drizzle(client), { migrationsFolder: "./drizzle" });
await client.end();
console.log("Database is up to date.");
