import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import { publicRouter } from './routes/public.js';
import { adminRouter } from './routes/admin.js';

const app = express();
const port = Number(process.env.PORT || 8443);
const allowedAdminOrigin = process.env.ADMIN_ORIGIN?.trim() || 'http://localhost:5173';

app.set('trust proxy', 1);
app.use(helmet());
app.use(express.json({ limit: '64kb' }));

// Public anonymous VPN client API
app.use('/api/v1', publicRouter);

// Admin API with explicit origin allowlist (never wildcard CORS on authenticated routes)
app.use(
  '/api/v1/admin',
  cors({
    origin: allowedAdminOrigin,
    methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'],
    allowedHeaders: ['Content-Type', 'Authorization']
  }),
  adminRouter
);

app.listen(port, () => {
  console.log(`Prachurjo VPN provisioning backend listening on port ${port}`);
});
