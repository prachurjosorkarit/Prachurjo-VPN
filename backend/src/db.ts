import { Pool } from 'pg';

const connectionString = process.env.DATABASE_URL;
if (!connectionString) {
  throw new Error('DATABASE_URL environment variable is required.');
}

export const pool = new Pool({
  connectionString,
  max: 16,
  idleTimeoutMillis: 30_000,
  connectionTimeoutMillis: 5_000
});
